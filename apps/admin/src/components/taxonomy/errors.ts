import type { ApiError } from '@/api/http'

export type TaxonomyErrorKind =
  | 'conflict'
  | 'inUse'
  | 'notFound'
  | 'validation'
  | 'network'
  | 'timeout'
  | 'server'
  | 'unauthorized'
  | 'unknown'

/**
 * Maps a taxonomy API failure to a stable error kind using the contract codes from T07C/CORE.
 * The caller supplies localized messages; this helper only classifies.
 */
export function classifyTaxonomyError(error: unknown): TaxonomyErrorKind {
  const api = error as Partial<ApiError> | null
  const code = typeof api?.code === 'string' ? api.code : ''
  const status = typeof api?.status === 'number' ? api.status : 0

  if (code === 'TERM_CONFLICT') return 'conflict'
  if (code === 'TERM_IN_USE') return 'inUse'
  if (code === 'TERM_NOT_FOUND' || status === 404) return 'notFound'
  if (code === 'VALIDATION_ERROR' || status === 400) return 'validation'
  if (code === 'NETWORK_ERROR') return 'network'
  if (code === 'TIMEOUT') return 'timeout'
  if (status === 401 || code === 'UNAUTHORIZED') return 'unauthorized'
  if (status >= 500) return 'server'
  return 'unknown'
}

/** True when the failure is transient and a plain retry with the same input makes sense. */
export function isRetryableTaxonomyFailure(error: unknown): boolean {
  const api = error as Partial<ApiError> | null
  if (!api || typeof api.status !== 'number') return true
  if (api.status === 0 || api.status >= 500) return true
  if (api.code === 'NETWORK_ERROR' || api.code === 'TIMEOUT') return true
  return false
}

export type ArticleDeleteErrorKind = 'published' | 'notFound' | 'network' | 'timeout' | 'server' | 'unauthorized' | 'unknown'

export function classifyArticleDeleteError(error: unknown): ArticleDeleteErrorKind {
  const api = error as Partial<ApiError> | null
  const code = typeof api?.code === 'string' ? api.code : ''
  const status = typeof api?.status === 'number' ? api.status : 0

  if (code === 'ARTICLE_PUBLISHED' || (status === 409 && code !== 'ARTICLE_NOT_FOUND')) {
    return 'published'
  }
  if (code === 'ARTICLE_NOT_FOUND' || status === 404) return 'notFound'
  if (code === 'NETWORK_ERROR') return 'network'
  if (code === 'TIMEOUT') return 'timeout'
  if (status === 401 || code === 'UNAUTHORIZED') return 'unauthorized'
  if (status >= 500) return 'server'
  return 'unknown'
}
