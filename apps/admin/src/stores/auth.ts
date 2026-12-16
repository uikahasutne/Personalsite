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

type SessionExpiredHandler = () => void

let sessionExpiredHandler: SessionExpiredHandler | null = null

export function setSessionExpiredHandler(handler: SessionExpiredHandler | null): void {
  sessionExpiredHandler = handler
}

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
  let expiryTimer: number | null = null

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
    token.value = null
    expiresAt.value = null
    username.value = ''
    role.value = null
    verified.value = false
    verifiedAt.value = null
    signedInAt.value = null
    sessionError.value = null
  }

  function expireSession(): void {
    clearSession()
    sessionExpiredHandler?.()
  }

  function scheduleExpiryTimer(): void {
    clearExpiryTimer()
    if (!token.value) return
    const remaining = parseExpiresAt(expiresAt.value) - Date.now()
    if (remaining <= 0) {
      expireSession()
      return
    }
    expiryTimer = window.setTimeout(
      () => {
        expiryTimer = null
        if (isExpired()) expireSession()
        else scheduleExpiryTimer()
      },
      Math.min(remaining, MAX_TIMEOUT_MS),
    )
  }

  async function loadMe(options: { notifyUnauthorized?: boolean } = {}): Promise<MeResponse> {
    const activeToken = token.value
    if (!activeToken) {
      throw new ApiError({ status: 401, code: 'UNAUTHORIZED', message: 'No active session' })
    }
    if (isExpired()) {
      expireSession()
      throw new ApiError({ status: 401, code: 'UNAUTHORIZED', message: 'Session expired' })
    }

    try {
      const me = await fetchMeRequest(activeToken, {
        notifyUnauthorized: options.notifyUnauthorized ?? true,
      })
      if (token.value !== activeToken) return me
      username.value = me.username
      role.value = me.role
      verified.value = true
      verifiedAt.value = new Date().toISOString()
      sessionError.value = null
      return me
    } catch (error) {
      const apiError = toApiError(error)
      if (token.value === activeToken) {
        if (apiError.status === 401) clearSession()
        else sessionError.value = apiError
      }
      throw error instanceof ApiError ? error : apiError
    }
  }

  async function login(usernameInput: string, password: string): Promise<void> {
    const result = await loginRequest({ username: usernameInput.trim(), password })
    clearSession()
    token.value = result.accessToken
    expiresAt.value = result.expiresAt
    username.value = result.username

    if (parseExpiresAt(result.expiresAt) <= Date.now()) {
      clearSession()
      throw new ApiError({
        status: 0,
        code: 'INVALID_RESPONSE',
        message: 'Login response has an expired timestamp',
      })
    }

    scheduleExpiryTimer()

    try {
      await loadMe({ notifyUnauthorized: false })
      signedInAt.value = new Date().toISOString()
    } catch (error) {
      clearSession()
      throw error
    }
  }

  async function logout(): Promise<LogoutOutcome> {
    const activeToken = token.value
    if (!activeToken) {
      clearSession()
      return 'logged-out'
    }

    try {
      await logoutRequest(activeToken, { notifyUnauthorized: false })
      clearSession()
      return 'logged-out'
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        clearSession()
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
    hasSession,
    hasVerifiedSession,
    isExpired,
    clearSession,
    loadMe,
    login,
    logout,
  }
})
