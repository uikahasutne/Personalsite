import type { SocialLink } from './settings'
import { ApiError, apiRequest, type ApiRequestOptions } from './http'

export const FEATURE_COLLECTIONS = ['moments', 'music', 'games', 'albums', 'photos', 'projects'] as const
export type FeatureCollection = (typeof FEATURE_COLLECTIONS)[number]

export const PLAY_STATUSES = ['WISHLIST', 'PLAYING', 'COMPLETED', 'PAUSED', 'DROPPED'] as const
export type PlayStatus = (typeof PLAY_STATUSES)[number]

export const PROJECT_STATUSES = ['PLANNED', 'ACTIVE', 'COMPLETED', 'ARCHIVED'] as const
export type ProjectStatus = (typeof PROJECT_STATUSES)[number]

export interface FeatureBase {
  id: string
  sortOrder: number
  published: boolean
  createdAt: string
  updatedAt: string
}

export interface MomentItem extends FeatureBase {
  channel: 'timeline' | 'screen' | 'trips'
  text: string
  images: string[]
  publishedAt: string | null
}

export interface MusicItem extends FeatureBase {
  title: string
  artist: string
  album: string
  cover: string
  audioUrl: string
  externalUrl: string
}

export interface GameItem extends FeatureBase {
  title: string
  cover: string
  description: string
  playStatus: PlayStatus
  rating: number | null
  hours: number
  review: string
  steamAppId: string | null
}

export interface AlbumItem extends FeatureBase {
  title: string
  description: string
  cover: string
}

export interface PhotoItem extends FeatureBase {
  albumId: string
  image: string
  caption: string
  width: number
  height: number
}

export interface ProjectItem extends FeatureBase {
  title: string
  cover: string
  description: string
  techStack: string[]
  repoUrl: string
  demoUrl: string
  status: ProjectStatus
}

export interface FeatureItemMap {
  moments: MomentItem
  music: MusicItem
  games: GameItem
  albums: AlbumItem
  photos: PhotoItem
  projects: ProjectItem
}

export type FeatureItem = FeatureItemMap[FeatureCollection]

export interface FeaturePage<T extends FeatureItem = FeatureItem> {
  items: T[]
  page: number
  size: number
  total: number
}

export interface ListFeatureParams {
  page: number
  size: number
  albumId?: string
}

/** Writable payload: business fields plus sortOrder and published only. */
export type FeatureInput = Record<string, unknown>

export interface ProfileData {
  intro: string
  photo: string
  avatar: string
  socials: SocialLink[]
  techStack: string[]
}

export type FeatureRequestOptions = Pick<ApiRequestOptions, 'notifyUnauthorized'>

export const MAX_FEATURE_PAGE_SIZE = 100
const DIGITS = /^\d+$/
const PLAY_STATUS_SET = new Set<string>(PLAY_STATUSES)
const PROJECT_STATUS_SET = new Set<string>(PROJECT_STATUSES)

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

function parseId(value: unknown): string {
  if (typeof value !== 'string' || !DIGITS.test(value)) throw invalidResponse()
  return value
}

function parseString(value: unknown): string {
  if (typeof value !== 'string') throw invalidResponse()
  return value
}

function parseNonNegativeInteger(value: unknown): number {
  if (typeof value !== 'number' || !Number.isInteger(value) || value < 0) throw invalidResponse()
  return value
}

function parseTimestamp(value: unknown): string {
  if (typeof value !== 'string' || value.length === 0 || !Number.isFinite(Date.parse(value))) {
    throw invalidResponse()
  }
  return value
}

function parseNullableTimestamp(value: unknown): string | null {
  if (value === null) return null
  return parseTimestamp(value)
}

function parseStringArray(value: unknown): string[] {
  if (!Array.isArray(value)) throw invalidResponse()
  return value.map((entry) => parseString(entry))
}

function parseBase(value: unknown): FeatureBase {
  if (!isRecord(value)) throw invalidResponse()
  if (typeof value.published !== 'boolean') throw invalidResponse()
  return {
    id: parseId(value.id),
    sortOrder: parseNonNegativeInteger(value.sortOrder),
    published: value.published,
    createdAt: parseTimestamp(value.createdAt),
    updatedAt: parseTimestamp(value.updatedAt),
  }
}

function parseMoment(value: unknown): MomentItem {
  const base = parseBase(value)
  const record = value as Record<string, unknown>
  return {
    ...base,
    channel: record.channel === 'screen' || record.channel === 'trips' ? record.channel : 'timeline',
    text: parseString(record.text),
    images: parseStringArray(record.images),
    publishedAt: parseNullableTimestamp(record.publishedAt),
  }
}

function parseMusic(value: unknown): MusicItem {
  const base = parseBase(value)
  const record = value as Record<string, unknown>
  return {
    ...base,
    title: parseString(record.title),
    artist: parseString(record.artist),
    album: parseString(record.album),
    cover: parseString(record.cover),
    audioUrl: parseString(record.audioUrl),
    externalUrl: parseString(record.externalUrl),
  }
}

function parseGame(value: unknown): GameItem {
  const base = parseBase(value)
  const record = value as Record<string, unknown>
  if (typeof record.playStatus !== 'string' || !PLAY_STATUS_SET.has(record.playStatus)) {
    throw invalidResponse()
  }
  if (record.rating !== null && (typeof record.rating !== 'number' || !Number.isFinite(record.rating))) {
    throw invalidResponse()
  }
  if (typeof record.rating === 'number' && (record.rating < 0 || record.rating > 10)) {
    throw invalidResponse()
  }
  if (typeof record.hours !== 'number' || !Number.isFinite(record.hours) || record.hours < 0) {
    throw invalidResponse()
  }
  if (record.steamAppId !== null && typeof record.steamAppId !== 'string') {
    throw invalidResponse()
  }
  return {
    ...base,
    title: parseString(record.title),
    cover: parseString(record.cover),
    description: parseString(record.description),
    playStatus: record.playStatus as PlayStatus,
    rating: record.rating as number | null,
    hours: record.hours,
    review: parseString(record.review),
    steamAppId: record.steamAppId as string | null,
  }
}

function parseAlbum(value: unknown): AlbumItem {
  const base = parseBase(value)
  const record = value as Record<string, unknown>
  return {
    ...base,
    title: parseString(record.title),
    description: parseString(record.description),
    cover: parseString(record.cover),
  }
}

function parsePhoto(value: unknown): PhotoItem {
  const base = parseBase(value)
  const record = value as Record<string, unknown>
  return {
    ...base,
    albumId: parseId(record.albumId),
    image: parseString(record.image),
    caption: parseString(record.caption),
    width: parseNonNegativeInteger(record.width),
    height: parseNonNegativeInteger(record.height),
  }
}

function parseProject(value: unknown): ProjectItem {
  const base = parseBase(value)
  const record = value as Record<string, unknown>
  if (typeof record.status !== 'string' || !PROJECT_STATUS_SET.has(record.status)) {
    throw invalidResponse()
  }
  return {
    ...base,
    title: parseString(record.title),
    cover: parseString(record.cover),
    description: parseString(record.description),
    techStack: parseStringArray(record.techStack),
    repoUrl: parseString(record.repoUrl),
    demoUrl: parseString(record.demoUrl),
    status: record.status as ProjectStatus,
  }
}

function parseSocials(value: unknown): SocialLink[] {
  if (!Array.isArray(value)) throw invalidResponse()
  return value.map((entry) => {
    if (!isRecord(entry)) throw invalidResponse()
    return { label: parseString(entry.label), url: parseString(entry.url) }
  })
}

function parseProfile(value: unknown): ProfileData {
  if (!isRecord(value)) throw invalidResponse()
  return {
    intro: parseString(value.intro),
    photo: parseString(value.photo ?? ''),
    avatar: parseString(value.avatar),
    socials: parseSocials(value.socials),
    techStack: parseStringArray(value.techStack),
  }
}

const PARSERS: { [K in FeatureCollection]: (value: unknown) => FeatureItemMap[K] } = {
  moments: parseMoment,
  music: parseMusic,
  games: parseGame,
  albums: parseAlbum,
  photos: parsePhoto,
  projects: parseProject,
}

function collectionPath(kind: FeatureCollection): string {
  return `/api/v1/admin/${kind}`
}

function itemPath(kind: FeatureCollection, id: string): string {
  return `${collectionPath(kind)}/${encodeURIComponent(id)}`
}

function parsePage<T extends FeatureItem>(value: unknown, parseItem: (item: unknown) => T): FeaturePage<T> {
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
    items: value.items.map((item) => parseItem(item)),
    page: value.page,
    size: value.size,
    total: value.total,
  }
}

export async function listFeatureItems<K extends FeatureCollection>(
  kind: K,
  params: ListFeatureParams,
  token: string,
  options: FeatureRequestOptions = {},
): Promise<FeaturePage<FeatureItemMap[K]>> {
  const search = new URLSearchParams()
  search.set('page', String(params.page))
  search.set('size', String(params.size))
  if (params.albumId) search.set('albumId', params.albumId)

  const data = await apiRequest<unknown>(`${collectionPath(kind)}?${search.toString()}`, {
    token,
    ...options,
  })
  return parsePage(data, PARSERS[kind]) as FeaturePage<FeatureItemMap[K]>
}

export async function getFeatureItem<K extends FeatureCollection>(
  kind: K,
  id: string,
  token: string,
  options: FeatureRequestOptions = {},
): Promise<FeatureItemMap[K]> {
  const data = await apiRequest<unknown>(itemPath(kind, id), { token, ...options })
  return PARSERS[kind](data) as FeatureItemMap[K]
}

export async function createFeatureItem<K extends FeatureCollection>(
  kind: K,
  input: FeatureInput,
  token: string,
  options: FeatureRequestOptions = {},
): Promise<FeatureItemMap[K]> {
  const data = await apiRequest<unknown>(collectionPath(kind), {
    method: 'POST',
    body: input,
    token,
    ...options,
  })
  return PARSERS[kind](data) as FeatureItemMap[K]
}

export async function updateFeatureItem<K extends FeatureCollection>(
  kind: K,
  id: string,
  input: FeatureInput,
  token: string,
  options: FeatureRequestOptions = {},
): Promise<FeatureItemMap[K]> {
  const data = await apiRequest<unknown>(itemPath(kind, id), {
    method: 'PUT',
    body: input,
    token,
    ...options,
  })
  return PARSERS[kind](data) as FeatureItemMap[K]
}

export async function deleteFeatureItem(
  kind: FeatureCollection,
  id: string,
  token: string,
  options: FeatureRequestOptions = {},
): Promise<void> {
  await apiRequest<void>(itemPath(kind, id), {
    method: 'DELETE',
    token,
    ...options,
  })
}

const PROFILE_PATH = '/api/v1/admin/profile'

export async function getAdminProfile(
  token: string,
  options: FeatureRequestOptions = {},
): Promise<ProfileData> {
  const data = await apiRequest<unknown>(PROFILE_PATH, { token, ...options })
  return parseProfile(data)
}

export async function updateAdminProfile(
  input: ProfileData,
  token: string,
  options: FeatureRequestOptions = {},
): Promise<ProfileData> {
  const data = await apiRequest<unknown>(PROFILE_PATH, {
    method: 'PUT',
    body: input,
    token,
    ...options,
  })
  return parseProfile(data)
}
