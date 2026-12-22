import type { LocationQuery } from 'vue-router'

import type { FeatureCollection } from '@/api/features'
import { MAX_TERM_QUERY_CHARS } from '@/api/taxonomy'

export interface FeatureListQuery {
  page: number
  albumId: string
}

export const FEATURE_LIST_ROUTE_NAMES: readonly string[] = [
  'moments',
  'music',
  'games',
  'albums',
  'photos',
  'projects',
]

export function parseListQuery(raw: LocationQuery): FeatureListQuery {
  const pageRaw = Array.isArray(raw.page) ? raw.page[0] : raw.page
  const pageValue = typeof pageRaw === 'string' && /^\d+$/.test(pageRaw) ? Number(pageRaw) : 1
  const safePage = Number.isSafeInteger(pageValue) && pageValue >= 1 ? pageValue : 1

  const albumRaw = Array.isArray(raw.albumId) ? raw.albumId[0] : raw.albumId
  const safeAlbum = typeof albumRaw === 'string' && /^\d+$/.test(albumRaw) ? albumRaw : ''
  return { page: safePage, albumId: safeAlbum }
}

export function buildQuery(next: FeatureListQuery): Record<string, string> {
  const query: Record<string, string> = {}
  if (next.albumId) query.albumId = next.albumId
  if (next.page > 1) query.page = String(next.page)
  return query
}

export function normalizeQuery(raw: LocationQuery): string {
  const pairs: Array<[string, string]> = []
  for (const key of ['albumId', 'page']) {
    const value = raw[key]
    const single = Array.isArray(value) ? value[0] : value
    if (typeof single === 'string' && single !== '') pairs.push([key, single])
  }
  return JSON.stringify(pairs)
}

/** Resolves a public visitor URL for a feature page, mapping admin dev/preview ports to the web app. */
export function publicUrl(path: string): string {
  const url = new URL(window.location.href)
  if (url.port === '5174') url.port = '5173'
  else if (url.port === '4174') url.port = '4173'
  const destination = new URL(path, url.origin)
  url.pathname = destination.pathname
  url.search = destination.search
  url.hash = ''
  return url.toString()
}

export const MAX_LIST_QUERY_CHARS = MAX_TERM_QUERY_CHARS

/** Safely narrows a route's featureKind meta value. */
export function isFeatureCollection(value: unknown): value is FeatureCollection {
  return (
    value === 'moments' ||
    value === 'music' ||
    value === 'games' ||
    value === 'albums' ||
    value === 'photos' ||
    value === 'projects'
  )
}
