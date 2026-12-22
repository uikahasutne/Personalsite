import {
  apiGet,
  apiPost,
  buildQueryString,
  invalidResponse,
  isRecord,
  type RequestOptions,
} from './http';

export interface Term {
  coverUrl?: string;
  id: string;
  name: string;
}

export interface CountedTerm extends Term {
  articleCount: number;
}

export interface Summary {
  id: string;
  slug: string;
  title: string;
  excerpt: string;
  coverUrl: string;
  contentType: 'ARTICLE' | 'NOTE';
  category: Term | null;
  tags: Term[];
  publishedAt: string | null;
  updatedAt: string;
  viewCount: number;
}

export interface ArticleLink {
  slug: string;
  title: string;
}

export interface Detail extends Summary {
  markdown: string;
  previous: ArticleLink | null;
  next: ArticleLink | null;
  related: Summary[];
}

export interface ArticlePage {
  items: Summary[];
  page: number;
  size: number;
  total: number;
}

export interface ArchiveMonth {
  month: string;
  articleCount: number;
}

export interface ArticleListParams {
  page?: number;
  size?: number;
  q?: string;
  categoryId?: string;
  tagId?: string;
  month?: string;
}

export interface ViewCount {
  viewCount: number;
}

const MONTH_PATTERN = /^\d{4}-(0[1-9]|1[0-2])$/;

function recordValue(value: unknown): Record<string, unknown> {
  if (!isRecord(value)) throw invalidResponse();
  return value;
}

function stringValue(value: unknown): string {
  if (typeof value !== 'string') throw invalidResponse();
  return value;
}

function nullableStringValue(value: unknown): string | null {
  if (value === null) return null;
  return stringValue(value);
}

function numberValue(value: unknown): number {
  if (typeof value !== 'number' || !Number.isFinite(value)) throw invalidResponse();
  return value;
}

function arrayValue(value: unknown): unknown[] {
  if (!Array.isArray(value)) throw invalidResponse();
  return value;
}

function parseTerm(value: unknown): Term {
  const record = recordValue(value);
  return {
    id: stringValue(record['id']),
    name: stringValue(record['name']),
    coverUrl: typeof record['coverUrl'] === 'string' ? record['coverUrl'] : '',
  };
}

function parseCountedTerm(value: unknown): CountedTerm {
  const record = recordValue(value);
  return {
    id: stringValue(record['id']),
    name: stringValue(record['name']),
    coverUrl: typeof record['coverUrl'] === 'string' ? record['coverUrl'] : '',
    articleCount: numberValue(record['articleCount']),
  };
}

function parseArticleLink(value: unknown): ArticleLink | null {
  if (value === null) return null;
  const record = recordValue(value);
  return {
    slug: stringValue(record['slug']),
    title: stringValue(record['title']),
  };
}

function parseSummary(value: unknown): Summary {
  const record = recordValue(value);
  const categoryValue = record['category'];
  return {
    id: stringValue(record['id']),
    slug: stringValue(record['slug']),
    title: stringValue(record['title']),
    excerpt: stringValue(record['excerpt']),
    coverUrl: typeof record['coverUrl'] === 'string' ? record['coverUrl'] : '',
    contentType: record['contentType'] === 'NOTE' ? 'NOTE' : 'ARTICLE',
    category: categoryValue === null ? null : parseTerm(categoryValue),
    tags: arrayValue(record['tags']).map(parseTerm),
    publishedAt: nullableStringValue(record['publishedAt']),
    updatedAt: stringValue(record['updatedAt']),
    viewCount: numberValue(record['viewCount']),
  };
}

function parseDetail(value: unknown): Detail {
  const record = recordValue(value);
  return {
    ...parseSummary(record),
    markdown: stringValue(record['markdown']),
    previous: parseArticleLink(record['previous']),
    next: parseArticleLink(record['next']),
    related: arrayValue(record['related']).map(parseSummary),
  };
}

function parseArticlePage(value: unknown): ArticlePage {
  const record = recordValue(value);
  return {
    items: arrayValue(record['items']).map(parseSummary),
    page: numberValue(record['page']),
    size: numberValue(record['size']),
    total: numberValue(record['total']),
  };
}

function parseArchiveMonth(value: unknown): ArchiveMonth {
  const record = recordValue(value);
  const month = stringValue(record['month']);
  if (!MONTH_PATTERN.test(month)) throw invalidResponse();
  return {
    month,
    articleCount: numberValue(record['articleCount']),
  };
}

function parseViewCount(value: unknown): ViewCount {
  const record = recordValue(value);
  return { viewCount: numberValue(record['viewCount']) };
}

export function listArticles(
  params: ArticleListParams = {},
  options: RequestOptions = {},
): Promise<ArticlePage> {
  const query = buildQueryString({
    page: params.page ?? 1,
    size: params.size ?? 20,
    q: params.q,
    categoryId: params.categoryId,
    tagId: params.tagId,
    month: params.month,
  });
  return apiGet(`/articles${query}`, parseArticlePage, options);
}

export function getArticle(slug: string, options: RequestOptions = {}): Promise<Detail> {
  return apiGet(`/articles/${encodeURIComponent(slug)}`, parseDetail, options);
}

export function recordArticleView(
  slug: string,
  options: RequestOptions = {},
): Promise<ViewCount> {
  return apiPost(`/articles/${encodeURIComponent(slug)}/views`, parseViewCount, options);
}

export function listCategories(options: RequestOptions = {}): Promise<CountedTerm[]> {
  return apiGet('/categories', (value) => arrayValue(value).map(parseCountedTerm), options);
}

export function listTags(options: RequestOptions = {}): Promise<CountedTerm[]> {
  return apiGet('/tags', (value) => arrayValue(value).map(parseCountedTerm), options);
}

export function listArchives(options: RequestOptions = {}): Promise<ArchiveMonth[]> {
  return apiGet('/archives', (value) => arrayValue(value).map(parseArchiveMonth), options);
}
