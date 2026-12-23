import { computed, ref } from 'vue'
import { defineStore } from 'pinia'

import { ApiError } from '@/api/http'
import {
  fetchMe as fetchMeRequest,
  login as loginRequest,
  logout as logoutRequest,
  type AdminRole,
  type MeResponse,
} from '@/api/auth'

export type LogoutOutcome = 'logged-out' | 'already-invalid'
export type SessionLockReason = 'idle' | 'expired'

const INACTIVITY_MS = 10 * 60 * 1000
const MAX_TIMEOUT_MS = 2_147_483_647

function parseExpiresAt(value: string | null): number {
  if (!value) return 0
  const timestamp = Date.parse(value)
  return Number.isFinite(timestamp) ? timestamp : 0
}

function toApiError(error: unknown): ApiError {
  if (error instanceof ApiError) return error
  return new ApiError({
    status: 0,
    code: 'UNKNOWN',
    message: error instanceof Error && error.message ? error.message : 'Unexpected error',
  })
}

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string | null>(null)
  const expiresAt = ref<string | null>(null)
  const username = ref('')
  const role = ref<AdminRole | null>(null)
  const verified = ref(false)
  const verifiedAt = ref<string | null>(null)
  const signedInAt = ref<string | null>(null)
  const sessionError = ref<ApiError | null>(null)
  const lockReason = ref<SessionLockReason | null>(null)
  let expiryTimer: number | null = null
  let idleAt = 0
  let lockedUsername = ''
  let revocation = Promise.resolve()

  const hasSession = computed(() => token.value !== null)
  const hasVerifiedSession = computed(() => verified.value && token.value !== null)

  function isExpired(): boolean {
    if (!token.value) return false
    return parseExpiresAt(expiresAt.value) <= Date.now()
  }

  function clearExpiryTimer(): void {
    if (expiryTimer !== null) {
      window.clearTimeout(expiryTimer)
      expiryTimer = null
    }
  }

  function clearSession(): void {
    clearExpiryTimer()
    idleAt = 0
    token.value = null
    expiresAt.value = null
    username.value = ''
    role.value = null
    verified.value = false
    verifiedAt.value = null
    signedInAt.value = null
    sessionError.value = null
  }

  function lockSession(reason: SessionLockReason): void {
    const activeToken = token.value
    if (!activeToken) return
    if (verified.value) {
      lockedUsername = username.value
      lockReason.value = reason
    }
    clearSession()
    if (reason === 'idle') {
      // Wipe the local credential immediately. Let revocation finish before issuing a new token.
      revocation = logoutRequest(activeToken, { notifyUnauthorized: false }).catch(() => undefined)
    }
  }

  function checkDeadline(): void {
    if (!token.value) return
    if (isExpired()) lockSession('expired')
    else if (idleAt && idleAt <= Date.now()) lockSession('idle')
  }

  function recordActivity(event: Event): void {
    if (!event.isTrusted) return
    checkDeadline()
    if (hasVerifiedSession.value && document.visibilityState === 'visible') {
      idleAt = Date.now() + INACTIVITY_MS
    }
  }

  function scheduleExpiryTimer(): void {
    clearExpiryTimer()
    checkDeadline()
    if (!token.value) return
    const remaining = Math.min(parseExpiresAt(expiresAt.value), idleAt) - Date.now()
    expiryTimer = window.setTimeout(
      scheduleExpiryTimer,
      Math.min(remaining, MAX_TIMEOUT_MS),
    )
  }

  async function loadMe(options: { notifyUnauthorized?: boolean } = {}): Promise<MeResponse> {
    const activeToken = token.value
    if (!activeToken) {
      throw new ApiError({ status: 401, code: 'UNAUTHORIZED', message: 'No active session' })
    }
    checkDeadline()
    if (token.value !== activeToken) {
      throw new ApiError({ status: 401, code: 'UNAUTHORIZED', message: 'Session expired' })
    }

    try {
      const me = await fetchMeRequest(activeToken, {
        notifyUnauthorized: options.notifyUnauthorized ?? true,
      })
      if (token.value !== activeToken) {
        throw new ApiError({ status: 401, code: 'UNAUTHORIZED', message: 'Session expired' })
      }
      username.value = me.username
      role.value = me.role
      verified.value = true
      verifiedAt.value = new Date().toISOString()
      sessionError.value = null
      return me
    } catch (error) {
      const apiError = toApiError(error)
      if (token.value === activeToken) {
        if (apiError.status === 401) lockSession('expired')
        else sessionError.value = apiError
      }
      throw error instanceof ApiError ? error : apiError
    }
  }

  async function login(usernameInput: string, password: string): Promise<void> {
    await revocation
    const result = await loginRequest({ username: usernameInput.trim(), password })
    const me = await fetchMeRequest(result.accessToken, { notifyUnauthorized: false })
    if (lockReason.value && me.username !== lockedUsername) {
      throw new ApiError({ status: 401, code: 'INVALID_CREDENTIALS', message: 'Invalid credentials' })
    }
    if (parseExpiresAt(result.expiresAt) <= Date.now()) {
      throw new ApiError({
        status: 0,
        code: 'INVALID_RESPONSE',
        message: 'Login response has an expired timestamp',
      })
    }

    clearSession()
    token.value = result.accessToken
    expiresAt.value = result.expiresAt
    username.value = me.username
    role.value = me.role
    verified.value = true
    signedInAt.value = new Date().toISOString()
    verifiedAt.value = signedInAt.value
    idleAt = Date.now() + INACTIVITY_MS
    lockedUsername = ''
    lockReason.value = null
    scheduleExpiryTimer()
  }

  async function logout(): Promise<LogoutOutcome> {
    const activeToken = token.value
    if (!activeToken) {
      clearSession()
      return 'logged-out'
    }

    try {
      await logoutRequest(activeToken, { notifyUnauthorized: false })
      if (token.value === activeToken) clearSession()
      return 'logged-out'
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        if (token.value === activeToken) clearSession()
        return 'already-invalid'
      }
      throw error
    }
  }

  return {
    token,
    expiresAt,
    username,
    role,
    verified,
    verifiedAt,
    signedInAt,
    sessionError,
    lockReason,
    hasSession,
    hasVerifiedSession,
    isExpired,
    checkDeadline,
    recordActivity,
    lockSession,
    clearSession,
    loadMe,
    login,
    logout,
  }
})
