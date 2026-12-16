import type { LocationQuery, LocationQueryValue } from 'vue-router';
import type { Locale } from '@/i18n';

export const ARTICLES_PAGE_SIZE = 20;
export const MAX_SEARCH_LENGTH = 100;

const MONTH_PATTERN = /^\d{4}-(0[1-9]|1[0-2])$/;
const ID_PATTERN = /^\d+$/;

export interface ArticleListQuery {
  page: number;
  q: string;
  categoryId: string;
  tagId: string;
  month: string;
}

export const DEFAULT_LIST_QUERY: ArticleListQuery = {
  page: 1,
  q: '',
  categoryId: '',
  tagId: '',
  month: '',
};

export type ListFilterKey = 'q' | 'categoryId' | 'tagId' | 'month';

function firstQueryValue(
  value: LocationQueryValue | LocationQueryValue[] | undefined,
): string {
  if (Array.isArray(value)) {
    const first = value.find((item): item is string => typeof item === 'string');
    return first ?? '';
  }
  return typeof value === 'string' ? value : '';
}

export function parseListQuery(query: LocationQuery): ArticleListQuery {
  const pageRaw = firstQueryValue(query['page']);
  const parsedPage = /^\d+$/.test(pageRaw) ? Number(pageRaw) : 1;
  const page = Number.isSafeInteger(parsedPage) && parsedPage > 1 ? parsedPage : 1;

  const q = firstQueryValue(query['q']).trim().slice(0, MAX_SEARCH_LENGTH);

  const categoryRaw = firstQueryValue(query['categoryId']);
  const categoryId = ID_PATTERN.test(categoryRaw) ? categoryRaw : '';

  const tagRaw = firstQueryValue(query['tagId']);
  const tagId = ID_PATTERN.test(tagRaw) ? tagRaw : '';

  const monthRaw = firstQueryValue(query['month']);
  const month = MONTH_PATTERN.test(monthRaw) ? monthRaw : '';

  return { page, q, categoryId, tagId, month };
}

export function buildListRouteQuery(state: ArticleListQuery): Record<string, string> {
  const query: Record<string, string> = {};
  if (state.page > 1) query['page'] = String(state.page);
  if (state.q) query['q'] = state.q;
  if (state.categoryId) query['categoryId'] = state.categoryId;
  if (state.tagId) query['tagId'] = state.tagId;
  if (state.month) query['month'] = state.month;
  return query;
}

export function hasActiveListFilters(state: ArticleListQuery): boolean {
  return Boolean(state.q || state.categoryId || state.tagId || state.month);
}

export function isSameRouteQuery(
  left: Record<string, string>,
  right: Record<string, string>,
): boolean {
  const leftKeys = Object.keys(left);
  const rightKeys = Object.keys(right);
  if (leftKeys.length !== rightKeys.length) return false;
  return leftKeys.every((key) => left[key] === right[key]);
}

export function isValidMonth(month: string): boolean {
  return MONTH_PATTERN.test(month);
}

export function splitMonth(month: string): { year: number; month: number } | null {
  if (!MONTH_PATTERN.test(month)) return null;
  const year = Number(month.slice(0, 4));
  const monthNumber = Number(month.slice(5, 7));
  if (!Number.isSafeInteger(year) || !Number.isSafeInteger(monthNumber)) return null;
  return { year, month: monthNumber };
}

const monthFormatterCache = new Map<Locale, Intl.DateTimeFormat>();
const dateFormatterCache = new Map<Locale, Intl.DateTimeFormat>();
const dateKeyFormatter = new Intl.DateTimeFormat('en-CA', {
  timeZone: 'Asia/Shanghai',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
});

function getMonthFormatter(locale: Locale): Intl.DateTimeFormat {
  let formatter = monthFormatterCache.get(locale);
  if (!formatter) {
    formatter = new Intl.DateTimeFormat(locale, {
      year: 'numeric',
      month: 'long',
      timeZone: 'UTC',
    });
    monthFormatterCache.set(locale, formatter);
  }
  return formatter;
}

function getDateFormatter(locale: Locale): Intl.DateTimeFormat {
  let formatter = dateFormatterCache.get(locale);
  if (!formatter) {
    formatter = new Intl.DateTimeFormat(locale, {
      year: 'numeric',
      month: 'long',
      day: 'numeric',
      timeZone: 'Asia/Shanghai',
    });
    dateFormatterCache.set(locale, formatter);
  }
  return formatter;
}

function parseDate(value: string): Date | null {
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? null : date;
}

export function monthLabel(month: string, locale: Locale): string {
  const parts = splitMonth(month);
  if (!parts) return month;
  return getMonthFormatter(locale).format(new Date(Date.UTC(parts.year, parts.month - 1, 1)));
}

export function formatArticleDate(value: string | null | undefined, locale: Locale): string {
  if (!value) return '';
  const date = parseDate(value);
  if (!date) return '';
  return getDateFormatter(locale).format(date);
}

// Asia/Shanghai calendar day key, used to hide a redundant "updated" date.
export function shanghaiDateKey(value: string | null | undefined): string {
  if (!value) return '';
  const date = parseDate(value);
  if (!date) return '';
  return dateKeyFormatter.format(date);
}

// Rough reading-time estimate from raw Markdown text only; no Markdown rendering is performed.
export function estimateReadingMinutes(markdown: string): number {
  const text = markdown
    .replace(/```[\s\S]*?```/g, ' ')
    .replace(/`[^`]*`/g, ' ')
    .replace(/!\[[^\]]*\]\([^)]*\)/g, ' ')
    .replace(/\[([^\]]*)\]\([^)]*\)/g, '$1')
    .replace(/[#>*_~|]/g, ' ');

  const cjkMatches = text.match(/[\u3040-\u30ff\u3400-\u9fff\uac00-\ud7af]/g);
  const cjkCount = cjkMatches ? cjkMatches.length : 0;
  const latinWords = text
    .replace(/[\u3040-\u30ff\u3400-\u9fff\uac00-\ud7af]/g, ' ')
    .split(/\s+/)
    .filter((word) => /[A-Za-z0-9]/.test(word)).length;

  const units = cjkCount + latinWords * 1.5;
  return Math.max(1, Math.ceil(units / 300));
}
