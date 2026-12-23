import { ApiError, apiRequest, type ApiRequestOptions } from './http'

export type ContentType = 'ARTICLE' | 'NOTE'
export type ArticleStatus = 'DRAFT' | 'PUBLISHED' | 'PRIVATE'

export function isArticleStatus(value: unknown): value is ArticleStatus {
  return value === 'DRAFT' || value === 'PUBLISHED' || value === 'PRIVATE'
}

export interface Term {
  id: string
  name: string
}

export interface AdminArticleSummary {
  id: string
  slug: string
  contentType: ContentType
  coverUrl: string
  title: string
  excerpt: string
  category: Term | null
  tags: Term[]
  publishedAt: string | null
  updatedAt: string
  viewCount: number
  status: ArticleStatus
}

export interface AdminArticleDetail extends AdminArticleSummary {
  markdown: string
}

export interface AdminArticlePage {
  items: AdminArticleSummary[]
  page: number
  size: number
  total: number
}

export interface ArticleEditInput {
  contentType: ContentType
  coverUrl: string
  title: string
  slug: string
  markdown: string
  excerpt: string
  categoryName: string | null
  tagNames: string[]
  status: ArticleStatus
}

export interface AdminArticleListParams {
  page: number
  size: number
  q?: string
  contentType?: ContentType
  status?: ArticleStatus
}

export type ArticleRequestOptions = Pick<ApiRequestOptions, 'notifyUnauthorized'>

const DIGITS = /^\d+$/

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

function parseStatus(value: unknown): ArticleStatus {
  if (isArticleStatus(value)) return value
  throw invalidResponse()
}

function parseTerm(value: unknown): Term {
  if (!isRecord(value)) throw invalidResponse()
  if (typeof value.id !== 'string' || !DIGITS.test(value.id)) throw invalidResponse()
  if (typeof value.name !== 'string' || value.name.trim() === '') throw invalidResponse()
  return { id: value.id, name: value.name }
}

function parseNullableTerm(value: unknown): Term | null {
  if (value === null) return null
  return parseTerm(value)
}

function parseTags(value: unknown): Term[] {
  if (!Array.isArray(value)) throw invalidResponse()
  return value.map((item) => parseTerm(item))
}

function parseTimestamp(value: unknown): string {
  if (typeof value !== 'string' || value.length === 0) throw invalidResponse()
  if (!Number.isFinite(Date.parse(value))) throw invalidResponse()
  return value
}

function parseNullableTimestamp(value: unknown): string | null {
  if (value === null) return null
  return parseTimestamp(value)
}

function parseSummary(value: unknown): AdminArticleSummary {
  if (!isRecord(value)) throw invalidResponse()
  if (typeof value.id !== 'string' || !DIGITS.test(value.id)) throw invalidResponse()
  if (typeof value.slug !== 'string' || value.slug.length === 0) throw invalidResponse()
  if (typeof value.title !== 'string' || value.title.length === 0) throw invalidResponse()
  if (typeof value.excerpt !== 'string') throw invalidResponse()
  if (typeof value.viewCount !== 'number' || !Number.isInteger(value.viewCount)) {
    throw invalidResponse()
  }
  if (value.viewCount < 0) throw invalidResponse()
  return {
    id: value.id,
    slug: value.slug,
    coverUrl: typeof value.coverUrl === 'string' ? value.coverUrl : '',
    contentType: value.contentType === 'NOTE' ? 'NOTE' : 'ARTICLE',
    title: value.title,
    excerpt: value.excerpt,
    category: parseNullableTerm(value.category),
    tags: parseTags(value.tags),
    publishedAt: parseNullableTimestamp(value.publishedAt),
    updatedAt: parseTimestamp(value.updatedAt),
    viewCount: value.viewCount,
    status: parseStatus(value.status),
  }
}

function parseDetail(value: unknown): AdminArticleDetail {
  const summary = parseSummary(value)
  if (!isRecord(value) || typeof value.markdown !== 'string') throw invalidResponse()
  return { ...summary, markdown: value.markdown }
}

function parsePage(value: unknown): AdminArticlePage {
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
    items: value.items.map((item) => parseSummary(item)),
    page: value.page,
    size: value.size,
    total: value.total,
  }
}

export async function listAdminArticles(
  params: AdminArticleListParams,
  token: string,
  options: ArticleRequestOptions = {},
): Promise<AdminArticlePage> {
  const search = new URLSearchParams()
  search.set('page', String(params.page))
  search.set('size', String(params.size))
  if (params.q) search.set('q', params.q)
  if (params.contentType) search.set('contentType', params.contentType)
  if (params.status) search.set('status', params.status)

  const data = await apiRequest<unknown>(`/api/v1/admin/articles?${search.toString()}`, {
    token,
    ...options,
  })
  return parsePage(data)
}

export async function getAdminArticle(
  id: string,
  token: string,
  options: ArticleRequestOptions = {},
): Promise<AdminArticleDetail> {
  const data = await apiRequest<unknown>(`/api/v1/admin/articles/${encodeURIComponent(id)}`, {
    token,
    ...options,
  })
  return parseDetail(data)
}

export async function createAdminArticle(
  input: ArticleEditInput,
  token: string,
  options: ArticleRequestOptions = {},
): Promise<AdminArticleDetail> {
  const data = await apiRequest<unknown>('/api/v1/admin/articles', {
    method: 'POST',
    body: input,
    token,
    ...options,
  })
  return parseDetail(data)
}

export async function updateAdminArticle(
  id: string,
  input: ArticleEditInput,
  token: string,
  options: ArticleRequestOptions = {},
): Promise<AdminArticleDetail> {
  const data = await apiRequest<unknown>(`/api/v1/admin/articles/${encodeURIComponent(id)}`, {
    method: 'PUT',
    body: input,
    token,
    ...options,
  })
  return parseDetail(data)
}

/** Deletes a draft article. Published articles are rejected by the server with 409 ARTICLE_PUBLISHED. */
export async function deleteAdminArticle(
  id: string,
  token: string,
  options: ArticleRequestOptions = {},
): Promise<void> {
  await apiRequest<void>(`/api/v1/admin/articles/${encodeURIComponent(id)}`, {
    method: 'DELETE',
    token,
    ...options,
  })
}
