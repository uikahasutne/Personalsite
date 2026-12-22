import {
  MAX_FEATURE_PAGE_SIZE,
  listFeatureItems,
  type FeatureCollection,
  type FeatureInput,
  type FeatureItemMap,
  type ProfileData,
} from '@/api/features'
import type { FeatureMessageKey } from '@/i18n/features'
import type { SocialLink } from '@/api/settings'

export const MAX_TITLE_CHARS = 150
export const MAX_ALBUM_CHARS = 150
export const MAX_LONG_TEXT_CHARS = 5000
export const MAX_CAPTION_CHARS = 500
export const MAX_URL_CHARS = 500
export const MAX_MOMENT_IMAGES = 12
export const MAX_TECH_STACK = 30
export const MAX_TECH_ITEM_CHARS = 40
export const MAX_SOCIALS = 10
export const MAX_SOCIAL_LABEL_CHARS = 40

/** Local media storage URL from the admin media API: /api/v1/media/<32 lowercase hex>. */
export const LOCAL_MEDIA_URL = /^\/api\/v1\/media\/[0-9a-f]{32}$/

export function charCount(value: string): number {
  return Array.from(value).length
}

export function isValidLocalMedia(value: string): boolean {
  return LOCAL_MEDIA_URL.test(value)
}

/**
 * Absolute HTTPS URL without embedded credentials, up to MAX_URL_CHARS characters.
 * Mirrors the BACKOFFICE settings rule; the backend never fetches these URLs.
 */
export function isAbsoluteHttpsUrl(value: string): boolean {
  if (value === '' || charCount(value) > MAX_URL_CHARS) return false
  if (/\s/.test(value)) return false
  if (!/^https:\/\//i.test(value)) return false
  let parsed: URL
  try {
    parsed = new URL(value)
  } catch {
    return false
  }
  if (parsed.protocol !== 'https:') return false
  if (parsed.username !== '' || parsed.password !== '') return false
  if (!parsed.hostname) return false
  return true
}

/** Audio source: absolute HTTPS URL without embedded credentials (no local media; media are images only). */
export function isValidAudioUrl(value: string): boolean {
  return isAbsoluteHttpsUrl(value)
}

/** 0–10 with at most one decimal place, or null when the input is empty/blank. */
export function parseRating(raw: string): { value: number | null; valid: boolean } {
  const trimmed = raw.trim()
  if (trimmed === '') return { value: null, valid: true }
  if (!/^\d+(\.\d)?$/.test(trimmed)) return { value: null, valid: false }
  const value = Number(trimmed)
  if (!Number.isFinite(value) || value < 0 || value > 10) return { value: null, valid: false }
  return { value, valid: true }
}

/** Non-negative number with at most one decimal place. */
export function parseHours(raw: string): { value: number; valid: boolean } {
  const trimmed = raw.trim()
  if (trimmed === '') return { value: 0, valid: false }
  if (!/^\d+(\.\d)?$/.test(trimmed)) return { value: 0, valid: false }
  const value = Number(trimmed)
  if (!Number.isFinite(value) || value < 0) return { value: 0, valid: false }
  return { value, valid: true }
}

export function parseSortOrder(raw: string): { value: number; valid: boolean } {
  const trimmed = raw.trim()
  if (!/^\d+$/.test(trimmed)) return { value: 0, valid: false }
  const value = Number(trimmed)
  if (!Number.isSafeInteger(value) || value < 0) return { value: 0, valid: false }
  return { value, valid: true }
}

export function normalizeTechStack(items: string[]): string[] {
  const seen = new Set<string>()
  const result: string[] = []
  for (const raw of items) {
    const item = raw.trim()
    if (item === '' || seen.has(item)) continue
    seen.add(item)
    result.push(item)
  }
  return result
}

export function normalizeSocials(items: SocialLink[]): SocialLink[] {
  return items.map((item) => ({ label: item.label.trim(), url: item.url.trim() }))
}

export type FormIssue = { key: FeatureMessageKey; params?: Record<string, string | number> }

export interface FormValidation {
  input: FeatureInput | null
  errors: Record<string, FormIssue>
}

export function classifyFeatureError(error: unknown): FeatureMessageKey {
  const api = error as { status?: unknown; code?: unknown } | null
  const code = typeof api?.code === 'string' ? api.code : ''
  const status = typeof api?.status === 'number' ? api.status : 0
  if (code === 'MEDIA_IN_USE' || code === 'RESOURCE_IN_USE' || code === 'ALBUM_NOT_EMPTY') {
    return 'error.inUse'
  }
  if (code === 'RESOURCE_NOT_FOUND' || status === 404) return 'error.notFound'
  if (code === 'VALIDATION_ERROR' || status === 400) return 'error.validation'
  if (status === 409) return 'error.conflict'
  if (code === 'NETWORK_ERROR' || status === 0) return 'error.network'
  if (code === 'TIMEOUT') return 'error.timeout'
  if (status === 401 || code === 'UNAUTHORIZED') return 'error.unauthorized'
  if (status >= 500) return 'error.server'
  return 'error.unknown'
}

export function profileFromItem(item: {
  intro: string
  photo: string
  avatar: string
  socials: SocialLink[]
  techStack: string[]
}): ProfileData {
  return {
    intro: item.intro,
    photo: item.photo,
    avatar: item.avatar,
    socials: item.socials.map((social) => ({ ...social })),
    techStack: [...item.techStack],
  }
}

function validatePublishedFields(published: boolean, sortOrderRaw: string): { errors: Record<string, FormIssue>; sortOrder: number } {
  const errors: Record<string, FormIssue> = {}
  const sort = parseSortOrder(sortOrderRaw)
  if (!sort.valid) errors.sortOrder = { key: 'validation.sortOrder' }
  void published
  return { errors, sortOrder: sort.value }
}

/* ------------------------------------------------------------------------------------------- *
 * Shared form state for the collection editors (moments, music, games, albums, photos, projects)
 * ------------------------------------------------------------------------------------------- */

export interface CollectionFormState {
  kind: FeatureCollection
  published: boolean
  sortOrder: string
  channel: FeatureItemMap['moments']['channel']
  text: string
  images: string[]
  title: string
  artist: string
  album: string
  cover: string
  audioUrl: string
  externalUrl: string
  description: string
  caption: string
  review: string
  albumId: string
  image: string
  width: number
  height: number
  playStatus: string
  rating: string
  hours: string
  steamAppId: string
  techStack: string[]
  repoUrl: string
  demoUrl: string
  status: string
}

export function emptyCollectionForm(kind: FeatureCollection): CollectionFormState {
  return {
    kind,
    published: false,
    sortOrder: '0',
    channel: 'timeline',
    text: '',
    images: [],
    title: '',
    artist: '',
    album: '',
    cover: '',
    audioUrl: '',
    externalUrl: '',
    description: '',
    caption: '',
    review: '',
    albumId: '',
    image: '',
    width: 0,
    height: 0,
    playStatus: 'WISHLIST',
    rating: '',
    hours: '0',
    steamAppId: '',
    techStack: [],
    repoUrl: '',
    demoUrl: '',
    status: 'PLANNED',
  }
}

export function collectionFormFromItem(item: FeatureItemMap[FeatureCollection]): CollectionFormState {
  const base = emptyCollectionForm('moments')
  base.published = item.published
  base.sortOrder = String(item.sortOrder)
  if ('text' in item) {
    base.kind = 'moments'
    base.channel = item.channel
    base.text = item.text
    base.images = [...item.images]
  } else if ('artist' in item) {
    base.kind = 'music'
    base.title = item.title
    base.artist = item.artist
    base.album = item.album
    base.cover = item.cover
    base.audioUrl = item.audioUrl
    base.externalUrl = item.externalUrl
  } else if ('playStatus' in item) {
    base.kind = 'games'
    base.title = item.title
    base.cover = item.cover
    base.description = item.description
    base.playStatus = item.playStatus
    base.rating = item.rating === null ? '' : String(item.rating)
    base.hours = String(item.hours)
    base.review = item.review
    base.steamAppId = item.steamAppId ?? ''
  } else if ('albumId' in item) {
    base.kind = 'photos'
    base.albumId = item.albumId
    base.image = item.image
    base.caption = item.caption
    base.width = item.width
    base.height = item.height
  } else if ('techStack' in item) {
    base.kind = 'projects'
    base.title = item.title
    base.cover = item.cover
    base.description = item.description
    base.techStack = [...item.techStack]
    base.repoUrl = item.repoUrl
    base.demoUrl = item.demoUrl
    base.status = item.status
  } else {
    base.kind = 'albums'
    base.title = item.title
    base.description = item.description
    base.cover = item.cover
  }
  return base
}

function checkText(
  errors: Record<string, FormIssue>,
  field: string,
  value: string,
  max: number,
  required: boolean,
  labelKey: FeatureMessageKey,
): void {
  const count = charCount(value)
  if (required && value.trim() === '') {
    errors[field] = { key: 'validation.required', params: { field: labelKey } }
    return
  }
  if (count > max) {
    errors[field] = { key: 'validation.tooLong', params: { field: labelKey, max, count } }
  }
}

export function validateCollectionForm(
  form: CollectionFormState,
  albumExists?: (id: string) => boolean,
): FormValidation {
  const errors: Record<string, FormIssue> = {}
  const base = validatePublishedFields(form.published, form.sortOrder)
  Object.assign(errors, base.errors)
  let input: FeatureInput | null = null

  switch (form.kind) {
    case 'moments': {
      if (form.text.trim() === '' && form.images.length === 0) {
        errors.text = { key: 'validation.momentEmpty' }
      }
      checkText(errors, 'text', form.text, MAX_LONG_TEXT_CHARS, false, 'edit.field.text')
      if (form.images.length > MAX_MOMENT_IMAGES) errors.images = { key: 'validation.imagesMax' }
      if (form.images.some((image) => !isValidLocalMedia(image))) {
        errors.images = { key: 'validation.imageUrl' }
      }
      input = {
        channel: form.channel,
        text: form.text,
        images: [...form.images],
        sortOrder: base.sortOrder,
        published: form.published,
      }
      break
    }
    case 'music': {
      checkText(errors, 'title', form.title, MAX_TITLE_CHARS, true, 'edit.field.title')
      checkText(errors, 'artist', form.artist, MAX_TITLE_CHARS, true, 'edit.field.artist')
      checkText(errors, 'album', form.album, MAX_ALBUM_CHARS, false, 'edit.field.album')
      if (form.cover !== '' && !isValidLocalMedia(form.cover)) {
        errors.cover = { key: 'validation.imageUrl' }
      }
      if (form.audioUrl === '' && form.externalUrl === '') {
        errors.audioUrl = { key: 'validation.musicSourceRequired' }
      }
      if (form.audioUrl !== '' && !isValidAudioUrl(form.audioUrl)) {
        errors.audioUrl = { key: 'validation.audioUrlInvalid' }
      }
      if (form.externalUrl !== '' && !isAbsoluteHttpsUrl(form.externalUrl)) {
        errors.externalUrl = {
          key: 'validation.urlInvalid',
          params: { field: 'edit.field.externalUrl' },
        }
      }
      input = {
        title: form.title,
        artist: form.artist,
        album: form.album,
        cover: form.cover,
        audioUrl: form.audioUrl,
        externalUrl: form.externalUrl,
        sortOrder: base.sortOrder,
        published: form.published,
      }
      break
    }
    case 'games': {
      checkText(errors, 'title', form.title, MAX_TITLE_CHARS, true, 'edit.field.title')
      if (form.cover !== '' && !isValidLocalMedia(form.cover)) {
        errors.cover = { key: 'validation.imageUrl' }
      }
      checkText(errors, 'description', form.description, MAX_LONG_TEXT_CHARS, false, 'edit.field.description')
      checkText(errors, 'review', form.review, MAX_LONG_TEXT_CHARS, false, 'edit.field.review')
      const allowedPlay = ['WISHLIST', 'PLAYING', 'COMPLETED', 'PAUSED', 'DROPPED']
      if (!allowedPlay.includes(form.playStatus)) errors.playStatus = { key: 'validation.playStatus' }
      const rating = parseRating(form.rating)
      if (!rating.valid) errors.rating = { key: 'validation.rating' }
      const hours = parseHours(form.hours)
      if (!hours.valid) errors.hours = { key: 'validation.hours' }
      const steam = form.steamAppId.trim()
      if (steam !== '' && !/^\d+$/.test(steam)) errors.steamAppId = { key: 'validation.steamAppId' }
      input = {
        title: form.title,
        cover: form.cover,
        description: form.description,
        playStatus: form.playStatus,
        rating: rating.value,
        hours: hours.value,
        review: form.review,
        steamAppId: steam === '' ? null : steam,
        sortOrder: base.sortOrder,
        published: form.published,
      }
      break
    }
    case 'albums': {
      checkText(errors, 'title', form.title, MAX_TITLE_CHARS, true, 'edit.field.title')
      if (form.cover !== '' && !isValidLocalMedia(form.cover)) {
        errors.cover = { key: 'validation.imageUrl' }
      }
      checkText(errors, 'description', form.description, MAX_LONG_TEXT_CHARS, false, 'edit.field.description')
      input = {
        title: form.title,
        description: form.description,
        cover: form.cover,
        sortOrder: base.sortOrder,
        published: form.published,
      }
      break
    }
    case 'photos': {
      if (form.albumId === '') {
        errors.albumId = { key: 'validation.albumRequired' }
      } else if (albumExists && !albumExists(form.albumId)) {
        errors.albumId = { key: 'validation.albumRequired' }
      }
      if (form.image === '') {
        errors.image = { key: 'validation.required', params: { field: 'edit.field.image' } }
      } else if (!isValidLocalMedia(form.image)) {
        errors.image = { key: 'validation.imageUrl' }
      }
      checkText(errors, 'caption', form.caption, MAX_CAPTION_CHARS, false, 'edit.field.caption')
      // width/height are read-only: the server derives them from the locked media row and rejects
      // unknown fields (V5 PhotoService ALLOWED omits dimensions), so they are display-only here.
      input = {
        albumId: form.albumId,
        image: form.image,
        caption: form.caption,
        sortOrder: base.sortOrder,
        published: form.published,
      }
      break
    }
    case 'projects': {
      checkText(errors, 'title', form.title, MAX_TITLE_CHARS, true, 'edit.field.title')
      if (form.cover !== '' && !isValidLocalMedia(form.cover)) {
        errors.cover = { key: 'validation.imageUrl' }
      }
      checkText(errors, 'description', form.description, MAX_LONG_TEXT_CHARS, false, 'edit.field.description')
      const tech = normalizeTechStack(form.techStack)
      if (tech.length > MAX_TECH_STACK) errors.techStack = { key: 'validation.techMax' }
      if (tech.some((item) => charCount(item) < 1 || charCount(item) > MAX_TECH_ITEM_CHARS)) {
        errors.techStack = { key: 'validation.techItemLength' }
      }
      if (form.repoUrl !== '' && !isAbsoluteHttpsUrl(form.repoUrl)) {
        errors.repoUrl = { key: 'validation.urlInvalid', params: { field: 'edit.field.repoUrl' } }
      }
      if (form.demoUrl !== '' && !isAbsoluteHttpsUrl(form.demoUrl)) {
        errors.demoUrl = { key: 'validation.urlInvalid', params: { field: 'edit.field.demoUrl' } }
      }
      const allowedStatus = ['PLANNED', 'ACTIVE', 'COMPLETED', 'ARCHIVED']
      if (!allowedStatus.includes(form.status)) errors.status = { key: 'validation.projectStatus' }
      input = {
        title: form.title,
        cover: form.cover,
        description: form.description,
        techStack: tech,
        repoUrl: form.repoUrl,
        demoUrl: form.demoUrl,
        status: form.status,
        sortOrder: base.sortOrder,
        published: form.published,
      }
      break
    }
  }

  return { input: Object.keys(errors).length > 0 ? null : input, errors }
}

export interface ProfileFormState {
  intro: string
  photo: string
  avatar: string
  socials: SocialLink[]
  techStack: string[]
}

export function emptyProfileForm(): ProfileFormState {
  return { intro: '', photo: '', avatar: '', socials: [], techStack: [] }
}

export function profileFormFromData(data: ProfileData): ProfileFormState {
  return profileFromItem(data)
}

export function validateProfileForm(form: ProfileFormState): {
  input: ProfileData | null
  errors: Record<string, FormIssue>
} {
  const errors: Record<string, FormIssue> = {}
  const introCount = charCount(form.intro)
  if (introCount > MAX_LONG_TEXT_CHARS) {
    errors.intro = { key: 'validation.introMax', params: { count: introCount } }
  }
  if (form.avatar !== '' && !isValidLocalMedia(form.avatar)) {
    errors.avatar = { key: 'validation.imageUrl' }
  }
  if (form.socials.length > MAX_SOCIALS) errors.socials = { key: 'validation.socialMax' }
  form.socials.forEach((social, index) => {
    const label = social.label.trim()
    const url = social.url.trim()
    if (label === '') {
      errors[`socials.${index}.label`] = { key: 'validation.socialLabelRequired' }
    } else if (charCount(label) > MAX_SOCIAL_LABEL_CHARS) {
      errors[`socials.${index}.label`] = { key: 'validation.socialLabelTooLong' }
    }
    if (!isAbsoluteHttpsUrl(url)) {
      errors[`socials.${index}.url`] = { key: 'validation.socialUrl' }
    }
  })
  const tech = normalizeTechStack(form.techStack)
  if (tech.length > MAX_TECH_STACK) errors.techStack = { key: 'validation.techMax' }
  if (tech.some((item) => charCount(item) < 1 || charCount(item) > MAX_TECH_ITEM_CHARS)) {
    errors.techStack = { key: 'validation.techItemLength' }
  }
  const input: ProfileData = {
    intro: form.intro,
    photo: form.photo,
    avatar: form.avatar,
    socials: normalizeSocials(form.socials),
    techStack: tech,
  }
  return { input: Object.keys(errors).length > 0 ? null : input, errors }
}

/* ------------------------------------------------------------------------------------------- *
 * Option lists for selects and status tags
 * ------------------------------------------------------------------------------------------- */

export interface OptionMeta {
  value: string
  labelKey: FeatureMessageKey
}

export const PLAY_STATUS_OPTIONS: OptionMeta[] = [
  { value: 'WISHLIST', labelKey: 'playStatus.WISHLIST' },
  { value: 'PLAYING', labelKey: 'playStatus.PLAYING' },
  { value: 'COMPLETED', labelKey: 'playStatus.COMPLETED' },
  { value: 'PAUSED', labelKey: 'playStatus.PAUSED' },
  { value: 'DROPPED', labelKey: 'playStatus.DROPPED' },
]

export const PROJECT_STATUS_OPTIONS: OptionMeta[] = [
  { value: 'PLANNED', labelKey: 'projectStatus.PLANNED' },
  { value: 'ACTIVE', labelKey: 'projectStatus.ACTIVE' },
  { value: 'COMPLETED', labelKey: 'projectStatus.COMPLETED' },
  { value: 'ARCHIVED', labelKey: 'projectStatus.ARCHIVED' },
]

/** Loads the full album list (up to MAX_FEATURE_PAGE_SIZE) for selectors; pages through as needed. */
export async function loadAllAlbums(
  token: string,
): Promise<{ items: FeatureItemMap['albums'][]; total: number }> {
  const first = await listFeatureItems('albums', { page: 1, size: MAX_FEATURE_PAGE_SIZE }, token)
  const items = [...first.items]
  const totalPages = Math.ceil(first.total / first.size)
  for (let page = 2; page <= totalPages; page += 1) {
    const next = await listFeatureItems('albums', { page, size: MAX_FEATURE_PAGE_SIZE }, token)
    items.push(...next.items)
  }
  return { items, total: first.total }
}

/** Formats a floating value with up to one decimal place, trimming trailing zeroes. */
export function formatDecimal(value: number): string {
  if (!Number.isFinite(value)) return '—'
  return Number.isInteger(value) ? String(value) : value.toFixed(1)
}


/** Public visitor path for each feature module (photos are integrated into the albums page). */
export function publicPathForKind(kind: FeatureCollection | 'profile'): string {
  switch (kind) {
    case 'moments':
      return '/d/life'
    case 'music':
      return '/d/life?tab=music'
    case 'games':
      return '/d/life?tab=games'
    case 'albums':
    case 'photos':
      return '/d/life?tab=album'
    case 'projects':
      return '/d/projects'
    case 'profile':
      return '/d/about'
  }
}

/** Builds the writable payload from an existing item, optionally overriding sortOrder/published. */
export function featureInputFromItem(
  item: FeatureItemMap[FeatureCollection],
  overrides: { sortOrder?: number; published?: boolean } = {},
): FeatureInput {
  const form = collectionFormFromItem(item)
  if (overrides.sortOrder !== undefined) form.sortOrder = String(overrides.sortOrder)
  if (overrides.published !== undefined) form.published = overrides.published
  const { input } = validateCollectionForm(form)
  if (!input) throw new Error('INVALID_EXISTING_ITEM')
  return input
}

/** Human label for list items, derived from the kind's business fields. */
export function featureItemTitle(kind: FeatureCollection, item: FeatureItemMap[FeatureCollection]): string {
  switch (kind) {
    case 'moments': {
      const text = ((item as FeatureItemMap['moments']).text ?? '').replace(/!\[[^\]]*\]\([^)]+\)/g, ' ').trim()
      if (text === '') return ''
      return charCount(text) > 60 ? Array.from(text).slice(0, 60).join('') + '…' : text
    }
    case 'music': {
      const music = item as FeatureItemMap['music']
      return music.album ? `${music.title} · ${music.artist} · ${music.album}` : `${music.title} · ${music.artist}`
    }
    case 'photos': {
      const photo = item as FeatureItemMap['photos']
      return (photo.caption ?? '').trim()
    }
    default: {
      const itemWithTitle = item as { title: string }
      return itemWithTitle.title
    }
  }
}

/** Primary thumbnail for list items: cover, first moment image, or photo image. */
export function featureItemThumb(kind: FeatureCollection, item: FeatureItemMap[FeatureCollection]): string {
  if (kind === 'moments') {
    const moment = item as FeatureItemMap['moments']
    return moment.text.match(/!\[[^\]]*\]\((\/api\/v1\/media\/[0-9a-f]{32})\)/)?.[1] ?? moment.images[0] ?? ''
  }
  if (kind === 'photos') return (item as FeatureItemMap['photos']).image ?? ''
  return (item as { cover?: string }).cover || ''
}
