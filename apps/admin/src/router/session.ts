export type LoginReason = 'required' | 'expired' | 'loggedOut'

export interface LoginLocation {
  name: 'login'
  query: Record<string, string>
}

export function isLoginReason(value: unknown): value is LoginReason {
  return value === 'required' || value === 'expired' || value === 'loggedOut'
}

export function sanitizeRedirect(value: unknown): string | null {
  if (typeof value !== 'string') return null
  if (!value.startsWith('/')) return null
  if (value.startsWith('//') || value.startsWith('/\\')) return null
  if (value.includes('\\') || value.includes('\n') || value.includes('\r')) return null
  if (value === '/') return null
  if (
    value === '/login' ||
    value.startsWith('/login?') ||
    value.startsWith('/login#') ||
    value.startsWith('/login/')
  ) {
    return null
  }
  return value
}

export function resolveSafeRedirect(value: unknown, fallback = '/dashboard'): string {
  return sanitizeRedirect(value) ?? fallback
}

export function loginLocation(reason: LoginReason, redirect?: unknown): LoginLocation {
  const query: Record<string, string> = { reason }
  const safeRedirect = sanitizeRedirect(redirect)
  if (safeRedirect) query.redirect = safeRedirect
  return { name: 'login', query }
}
