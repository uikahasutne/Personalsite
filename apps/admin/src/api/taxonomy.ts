import { ApiError, apiRequest, type ApiRequestOptions } from './http'

export type TermKind = 'categories' | 'tags'

export interface CountedTerm {
  id: string
  name: string
  coverUrl: string
  articleCount: number
}

export interface TermPage {
  items: CountedTerm[]
  page: number
  size: number
  total: number
}

export interface TermListParams {
  contentType?: 'ARTICLE' | 'NOTE'
  page: number
  size: number
  q?: string
}

export type TaxonomyRequestOptions = Pick<ApiRequestOptions, 'notifyUnauthorized'>

/** CORE term name rule: trimmed, 1–40 characters (counted as Unicode code points). */
export const MAX_TERM_NAME_CHARS = 40
export const MAX_TERM_QUERY_CHARS = 100
export const MAX_TERM_PAGE_SIZE = 100

const DIGITS = /^\d+$/

export function charCount(value: string): number {
  return Array.from(value).length
}

export function normalizeTermName(raw: string): string {
  return raw.trim()
}

export type TermNameIssue = 'empty' | 'tooLong'

/** Returns the validation issue for a raw name, or null when it is valid. */
export function termNameIssue(raw: string): TermNameIssue | null {
  const name = normalizeTermName(raw)
  if (name === '') return 'empty'
  if (charCount(name) > MAX_TERM_NAME_CHARS) return 'tooLong'
  return null
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function invalidResponse(): ApiError {
  return new ApiError({
    status: 0,
    code: 'INVALID_RESPONSE',
    message: 'Unexpected response payload',
  })
}

function parseCountedTerm(value: unknown): CountedTerm {
  if (!isRecord(value)) throw invalidResponse()
  if (typeof value.id !== 'string' || !DIGITS.test(value.id)) throw invalidResponse()
  if (typeof value.name !== 'string' || value.name.trim() === '') throw invalidResponse()
  if (
    typeof value.articleCount !== 'number' ||
    !Number.isInteger(value.articleCount) ||
    value.articleCount < 0
  ) {
    throw invalidResponse()
  }
  return { id: value.id, name: value.name, coverUrl: typeof value.coverUrl === 'string' ? value.coverUrl : '', articleCount: value.articleCount }
}

function parseTermPage(value: unknown): TermPage {
  if (!isRecord(value) || !Array.isArray(value.items)) throw invalidResponse()
  if (typeof value.page !== 'number' || !Number.isInteger(value.page) || value.page < 1) {
    throw invalidResponse()
  }
  if (typeof value.size !== 'number' || !Number.isInteger(value.size) || value.size < 1) {
    throw invalidResponse()
  }
  if (typeof value.total !== 'number' || !Number.isInteger(value.total) || value.total < 0) {
    throw invalidResponse()
  }
  return {
    items: value.items.map((item) => parseCountedTerm(item)),
    page: value.page,
    size: value.size,
    total: value.total,
  }
}

function collectionPath(kind: TermKind): string {
  return `/api/v1/admin/${kind}`
}

function itemPath(kind: TermKind, id: string): string {
  return `/api/v1/admin/${kind}/${encodeURIComponent(id)}`
}

export async function listAdminTerms(
  kind: TermKind,
  params: TermListParams,
  token: string,
  options: TaxonomyRequestOptions = {},
): Promise<TermPage> {
  const search = new URLSearchParams()
  search.set('page', String(params.page))
  search.set('size', String(params.size))
  if (kind === 'categories' && params.contentType) search.set('contentType', params.contentType)
  if (params.q) search.set('q', params.q)

  const data = await apiRequest<unknown>(`${collectionPath(kind)}?${search.toString()}`, {
    token,
    ...options,
  })
  return parseTermPage(data)
}

export async function createAdminTerm(
  kind: TermKind,
  name: string,
  token: string,
  options: TaxonomyRequestOptions = {},
  contentType?: 'ARTICLE' | 'NOTE',
): Promise<CountedTerm> {
  const suffix = kind === 'categories' && contentType ? '?contentType=' + contentType : ''
  const data = await apiRequest<unknown>(collectionPath(kind)+suffix, {
    method: 'POST',
    body: { name },
    token,
    ...options,
  })
  return parseCountedTerm(data)
}

export async function updateAdminTerm(
  kind: TermKind,
  id: string,
  name: string,
  token: string,
  options: TaxonomyRequestOptions = {},
): Promise<CountedTerm> {
  const data = await apiRequest<unknown>(itemPath(kind, id), {
    method: 'PUT',
    body: { name },
    token,
    ...options,
  })
  return parseCountedTerm(data)
}

export async function deleteAdminTerm(
  kind: TermKind,
  id: string,
  token: string,
  options: TaxonomyRequestOptions = {},
): Promise<void> {
  await apiRequest<void>(itemPath(kind, id), {
    method: 'DELETE',
    token,
    ...options,
  })
}
