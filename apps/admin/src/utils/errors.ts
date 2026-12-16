import { ApiError } from '@/api/http'
import type { MessageKey } from '@/i18n'

const CODE_KEYS = new Map<string, MessageKey>([
  ['INVALID_CREDENTIALS', 'errors.invalidCredentials'],
  ['UNAUTHORIZED', 'errors.unauthorized'],
  ['VALIDATION_ERROR', 'errors.validation'],
  ['RATE_LIMITED', 'errors.rateLimited'],
  ['FORBIDDEN', 'errors.forbidden'],
  ['NETWORK_ERROR', 'errors.network'],
  ['TIMEOUT', 'errors.timeout'],
  ['INTERNAL_ERROR', 'errors.internal'],
  ['INVALID_RESPONSE', 'errors.invalidResponse'],
  ['ARTICLE_NOT_FOUND', 'errors.articleNotFound'],
  ['SLUG_CONFLICT', 'errors.slugConflict'],
])

export type ErrorContext = 'default' | 'login'

export function errorMessageKey(error: unknown, context: ErrorContext = 'default'): MessageKey {
  if (!(error instanceof ApiError)) return 'errors.unknown'
  if (context === 'login' && error.code === 'UNAUTHORIZED') return 'login.verifyFailed'

  const mapped = CODE_KEYS.get(error.code)
  if (mapped) return mapped

  if (error.status === 401) return 'errors.unauthorized'
  if (error.status === 403) return 'errors.forbidden'
  if (error.status === 429) return 'errors.rateLimited'
  if (error.status >= 500) return 'errors.internal'
  if (error.status === 0) return 'errors.network'
  return 'errors.unknown'
}

export function isRetryableError(error: unknown): boolean {
  return error instanceof ApiError && (error.status === 0 || error.status >= 500)
}
