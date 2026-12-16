import {
  buildQueryString,
  invalidResponse,
  isRecord,
  type QueryValue,
  type RequestOptions,
} from './http';
import { apiGet } from './http';

// Shared parsing helpers for the phase-four public content collections
// (moments, games, albums, photos, projects, profile). See docs/FEATURES.md.

export interface ResourceBase {
  id: string;
  createdAt: string;
  updatedAt: string;
  sortOrder: number;
  published: boolean;
}

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  total: number;
}

export interface PageParams {
  page?: number;
  size?: number;
}

export type RecordValue = Record<string, unknown>;

export function recordValue(value: unknown): RecordValue {
  if (!isRecord(value)) throw invalidResponse();
  return value;
}

export function stringValue(value: unknown): string {
  if (typeof value !== 'string') throw invalidResponse();
  return value;
}

export function numberValue(value: unknown): number {
  if (typeof value !== 'number' || !Number.isFinite(value)) throw invalidResponse();
  return value;
}

export function nullableStringValue(value: unknown): string | null {
  if (value === null) return null;
  return stringValue(value);
}

// Empty optional text fields may be serialized as "" or null; both display as "".
export function optionalText(value: unknown): string {
  if (typeof value === 'string') return value;
  if (value === null || value === undefined) return '';
  throw invalidResponse();
}

export function arrayValue(value: unknown): unknown[] {
  if (!Array.isArray(value)) throw invalidResponse();
  return value;
}

export function stringArrayValue(value: unknown): string[] {
  return arrayValue(value).map(stringValue);
}

// The public endpoints only ever return published records; metadata defaults
// keep the list resilient if an older response omits the envelope fields.
export function parseBase(record: RecordValue): ResourceBase {
  return {
    id: stringValue(record['id']),
    createdAt: optionalText(record['createdAt']),
    updatedAt: optionalText(record['updatedAt']),
    sortOrder: typeof record['sortOrder'] === 'number' ? record['sortOrder'] : 0,
    published: typeof record['published'] === 'boolean' ? record['published'] : true,
  };
}

export function parsePage<T>(value: unknown, parseItem: (item: unknown) => T): Page<T> {
  const record = recordValue(value);
  return {
    items: arrayValue(record['items']).map(parseItem),
    page: numberValue(record['page']),
    size: numberValue(record['size']),
    total: numberValue(record['total']),
  };
}

export function getPaged<T>(
  path: string,
  params: Record<string, QueryValue>,
  parseItem: (item: unknown) => T,
  options: RequestOptions = {},
): Promise<Page<T>> {
  const query = buildQueryString({
    page: params.page ?? 1,
    size: params.size ?? 12,
  });
  return apiGet(`${path}${query}`, (value) => parsePage(value, parseItem), options);
}
