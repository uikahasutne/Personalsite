import { apiGet, buildQueryString, invalidResponse, isRecord, type RequestOptions } from './http';
import { isValidMediaUrl } from '@/lib/settings';

export const MUSIC_PAGE_SIZE = 12;
// Mirrors the public contract: audio/external URLs are absolute HTTPS, no
// embedded credentials, at most 500 characters. Invalid values are dropped
// instead of reaching an anchor href or the audio element.
const MAX_URL_LENGTH = 500;

export interface MusicTrack {
  id: string;
  title: string;
  artist: string;
  album: string;
  cover: string;
  audioUrl: string;
  externalUrl: string;
}

export interface MusicPage {
  items: MusicTrack[];
  page: number;
  size: number;
  total: number;
}

export interface MusicListParams {
  page?: number;
  size?: number;
}

function recordValue(value: unknown): Record<string, unknown> {
  if (!isRecord(value)) throw invalidResponse();
  return value;
}

function stringValue(value: unknown): string {
  if (typeof value !== 'string') throw invalidResponse();
  return value;
}

function optionalString(value: unknown): string {
  return typeof value === 'string' ? value : '';
}

function numberValue(value: unknown): number {
  if (typeof value !== 'number' || !Number.isFinite(value)) throw invalidResponse();
  return value;
}

function arrayValue(value: unknown): unknown[] {
  if (!Array.isArray(value)) throw invalidResponse();
  return value;
}

export function sanitizeHttpsUrl(value: unknown): string {
  if (typeof value !== 'string') return '';
  const trimmed = value.trim();
  if (trimmed.length < 1 || trimmed.length > MAX_URL_LENGTH) return '';
  if (/\s/.test(trimmed)) return '';
  if (!/^https:\/\//i.test(trimmed)) return '';
  const authority = trimmed.slice('https://'.length).split(/[/?#]/, 1)[0] ?? '';
  if (authority.length === 0 || authority.includes('@')) return '';
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== 'https:') return '';
    if (!parsed.hostname) return '';
    if (parsed.username !== '' || parsed.password !== '') return '';
    return trimmed;
  } catch {
    return '';
  }
}

function parseTrack(value: unknown): MusicTrack {
  const record = recordValue(value);
  const cover = record['cover'];
  return {
    id: stringValue(record['id']),
    title: stringValue(record['title']),
    artist: stringValue(record['artist']),
    album: optionalString(record['album']),
    cover: isValidMediaUrl(cover) ? cover : '',
    audioUrl: sanitizeHttpsUrl(record['audioUrl']),
    externalUrl: sanitizeHttpsUrl(record['externalUrl']),
  };
}

function parseMusicPage(value: unknown): MusicPage {
  const record = recordValue(value);
  return {
    items: arrayValue(record['items']).map(parseTrack),
    page: numberValue(record['page']),
    size: numberValue(record['size']),
    total: numberValue(record['total']),
  };
}

export function listMusic(
  params: MusicListParams = {},
  options: RequestOptions = {},
): Promise<MusicPage> {
  const query = buildQueryString({ page: params.page, size: params.size });
  return apiGet(`/music${query}`, parseMusicPage, options);
}
