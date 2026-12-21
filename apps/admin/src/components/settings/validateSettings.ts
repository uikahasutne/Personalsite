import { validStudio, studioDefaults } from '../../../../../packages/studio-settings'
import {
  BACKGROUND_OPTIONS,
  FONT_OPTIONS,
  MAX_SOCIALS,
  MEDIA_URL_PATTERN,
  MODULE_OPTIONS,
  NAVIGATION_OPTIONS,
  type BackgroundKey,
  type FontKey,
  type ModuleKey,
  type NavigationKey,
  type SiteSettings,
  type SocialLink,
} from '@/api/settings'
import type { MessageKey } from '@/i18n'

export interface SettingsValidationError {
  path: string
  key: MessageKey
  params?: Record<string, string | number>
}

export interface SettingsValidationResult {
  settings: SiteSettings | null
  errors: SettingsValidationError[]
}

const ROOT_KEYS = [
  'revision',
  'name',
  'logo',
  'avatar',
  'signature',
  'backgrounds',
  'accent',
  'font',
  'opacity',
  'blur',
  'motion',
  'particles',
  'navigation',
  'modules',
  'socials',
  'footer',
  'player',
  'seo',
  'announcement',
  'studio',
] as const

const ACCENT_PATTERN = /^#[0-9a-fA-F]{6}$/
const NAVIGATION_SET = new Set<string>(NAVIGATION_OPTIONS)
const MODULE_SET = new Set<string>(MODULE_OPTIONS)
const BACKGROUND_SET = new Set<string>(BACKGROUND_OPTIONS)
const FONT_SET = new Set<string>(FONT_OPTIONS)

export function charCount(value: string): number {
  return Array.from(value).length
}

export function isValidMediaUrl(value: string): boolean {
  return MEDIA_URL_PATTERN.test(value)
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function hasExactKeys(record: Record<string, unknown>, keys: string[]): boolean {
  const actual = Object.keys(record)
  return actual.length === keys.length && keys.every((key) => Object.prototype.hasOwnProperty.call(record, key))
}

function validateSocialUrl(url: string): MessageKey | null {
  if (url === '') return 'settings.validation.socialUrlRequired'
  if (charCount(url) > 500) return 'settings.validation.socialUrlMax'
  if (/\s/.test(url)) return 'settings.validation.socialUrlInvalid'
  let parsed: URL
  try {
    parsed = new URL(url)
  } catch {
    return 'settings.validation.socialUrlInvalid'
  }
  if (parsed.protocol !== 'https:') return 'settings.validation.socialUrlProtocol'
  if (parsed.username !== '' || parsed.password !== '') return 'settings.validation.socialUrlCredentials'
  if (!parsed.hostname) return 'settings.validation.socialUrlInvalid'
  if (!/^https:\/\//i.test(url)) return 'settings.validation.socialUrlInvalid'
  return null
}

function validateMediaField(
  value: unknown,
  path: string,
  errors: SettingsValidationError[],
  invalidKey: MessageKey,
): string {
  if (typeof value !== 'string') {
    errors.push({ path, key: 'settings.validation.stringFieldInvalid', params: { field: path } })
    return ''
  }
  if (value !== '' && !isValidMediaUrl(value)) {
    errors.push({ path, key: invalidKey })
    return ''
  }
  return value
}

export function validateSettingsInput(input: unknown): SettingsValidationResult {
  const errors: SettingsValidationError[] = []
  if (!isRecord(input)) {
    return { settings: null, errors: [{ path: '', key: 'settings.validation.rootNotObject' }] }
  }

  for (const key of Object.keys(input)) {
    if (!(ROOT_KEYS as readonly string[]).includes(key)) {
      errors.push({ path: key, key: 'settings.validation.unknownField', params: { field: key } })
    }
  }
  for (const key of ROOT_KEYS) {
    if (key !== 'studio' && !Object.prototype.hasOwnProperty.call(input, key)) {
      errors.push({ path: key, key: 'settings.validation.missingField', params: { field: key } })
    }
  }

  const studio = input.studio ?? studioDefaults()
  if (!validStudio(studio)) return { settings: null, errors: [{path:'studio',key:'settings.studio.invalid'}] }
  const revisionValue = input.revision
  if (
    typeof revisionValue !== 'number' ||
    !Number.isInteger(revisionValue) ||
    revisionValue < 0
  ) {
    errors.push({ path: 'revision', key: 'settings.validation.revisionInvalid' })
  }
  const revision = typeof revisionValue === 'number' && Number.isInteger(revisionValue) && revisionValue >= 0 ? revisionValue : 0

  const stringField = (key: string): string => {
    const value = input[key]
    if (typeof value !== 'string') {
      errors.push({ path: key, key: 'settings.validation.stringFieldInvalid', params: { field: key } })
      return ''
    }
    return value
  }

  const rawName = stringField('name').trim()
  if (rawName === '') errors.push({ path: 'name', key: 'settings.validation.nameRequired' })
  else if (charCount(rawName) > 40) errors.push({ path: 'name', key: 'settings.validation.nameMax' })

  const signature = stringField('signature')
  if (charCount(signature) > 200) {
    errors.push({ path: 'signature', key: 'settings.validation.signatureMax' })
  }
  const footer = stringField('footer')
  if (charCount(footer) > 200) {
    errors.push({ path: 'footer', key: 'settings.validation.footerMax' })
  }
  const announcement = stringField('announcement')
  if (charCount(announcement) > 500) {
    errors.push({ path: 'announcement', key: 'settings.validation.announcementMax' })
  }

  const logo = validateMediaField(input.logo, 'logo', errors, 'settings.validation.mediaUrlInvalid')
  const avatar = validateMediaField(input.avatar, 'avatar', errors, 'settings.validation.mediaUrlInvalid')

  const backgrounds: Partial<Record<BackgroundKey, string>> = {}
  if (!isRecord(input.backgrounds)) {
    errors.push({ path: 'backgrounds', key: 'settings.validation.backgroundsStructure' })
  } else {
    for (const [key, rawValue] of Object.entries(input.backgrounds)) {
      const path = `backgrounds.${key}`
      if (!BACKGROUND_SET.has(key)) {
        errors.push({ path, key: 'settings.validation.backgroundKeyUnknown', params: { key } })
        continue
      }
      if (typeof rawValue !== 'string') {
        errors.push({ path, key: 'settings.validation.backgroundValueInvalid' })
        continue
      }
      if (rawValue !== '' && !isValidMediaUrl(rawValue)) {
        errors.push({ path, key: 'settings.validation.backgroundValueInvalid' })
        continue
      }
      if (rawValue !== '') backgrounds[key as BackgroundKey] = rawValue
    }
  }

  const accent = stringField('accent')
  if (!ACCENT_PATTERN.test(accent)) {
    errors.push({ path: 'accent', key: 'settings.validation.accentFormat' })
  }

  const fontValue = stringField('font')
  const font: FontKey = FONT_SET.has(fontValue) ? (fontValue as FontKey) : 'system'
  if (!FONT_SET.has(fontValue)) {
    errors.push({ path: 'font', key: 'settings.validation.fontInvalid' })
  }

  const integerField = (key: string, min: number, max: number, keyRange: MessageKey): number => {
    const value = input[key]
    if (typeof value !== 'number' || !Number.isInteger(value) || value < min || value > max) {
      errors.push({ path: key, key: keyRange })
      return min
    }
    return value
  }

  const opacity = integerField('opacity', 40, 100, 'settings.validation.opacityRange')
  const blur = integerField('blur', 0, 32, 'settings.validation.blurRange')

  const booleanField = (key: string): boolean => {
    const value = input[key]
    if (typeof value !== 'boolean') {
      errors.push({
        path: key,
        key: 'settings.validation.booleanFieldInvalid',
        params: { field: key },
      })
      return false
    }
    return value
  }
  const motion = booleanField('motion')
  const particles = booleanField('particles')

  const navigation: NavigationKey[] = []
  if (!Array.isArray(input.navigation) || input.navigation.some((item) => typeof item !== 'string')) {
    errors.push({ path: 'navigation', key: 'settings.validation.navigationType' })
  } else {
    const seen = new Set<string>()
    for (const item of input.navigation as string[]) {
      if (!NAVIGATION_SET.has(item)) {
        errors.push({
          path: 'navigation',
          key: 'settings.validation.navigationUnknown',
          params: { item },
        })
        continue
      }
      if (seen.has(item)) {
        errors.push({
          path: 'navigation',
          key: 'settings.validation.navigationDuplicate',
          params: { item },
        })
        continue
      }
      seen.add(item)
      navigation.push(item as NavigationKey)
    }
    if (!seen.has('home')) {
      errors.push({ path: 'navigation', key: 'settings.validation.navigationHomeRequired' })
    }
  }

  const modules: ModuleKey[] = []
  if (!Array.isArray(input.modules) || input.modules.some((item) => typeof item !== 'string')) {
    errors.push({ path: 'modules', key: 'settings.validation.modulesType' })
  } else {
    const seen = new Set<string>()
    for (const item of input.modules as string[]) {
      if (!MODULE_SET.has(item)) {
        errors.push({ path: 'modules', key: 'settings.validation.modulesUnknown', params: { item } })
        continue
      }
      if (seen.has(item)) {
        errors.push({
          path: 'modules',
          key: 'settings.validation.modulesDuplicate',
          params: { item },
        })
        continue
      }
      seen.add(item)
      modules.push(item as ModuleKey)
    }
  }

  const socials: SocialLink[] = []
  if (!Array.isArray(input.socials)) {
    errors.push({ path: 'socials', key: 'settings.validation.socialsType' })
  } else {
    if (input.socials.length > MAX_SOCIALS) {
      errors.push({ path: 'socials', key: 'settings.validation.socialsMax' })
    }
    input.socials.forEach((rawSocial, index) => {
      const base = `socials.${index}`
      if (!isRecord(rawSocial) || !hasExactKeys(rawSocial, ['label', 'url'])) {
        errors.push({ path: base, key: 'settings.validation.socialsStructure' })
        return
      }
      if (typeof rawSocial.label !== 'string' || typeof rawSocial.url !== 'string') {
        errors.push({ path: base, key: 'settings.validation.socialsStructure' })
        return
      }
      const label = rawSocial.label.trim()
      const url = rawSocial.url.trim()
      const labelPath = `${base}.label`
      const urlPath = `${base}.url`
      if (label === '') {
        errors.push({ path: labelPath, key: 'settings.validation.socialLabelRequired' })
      } else if (charCount(label) > 40) {
        errors.push({ path: labelPath, key: 'settings.validation.socialLabelMax' })
      }
      const urlIssue = validateSocialUrl(url)
      if (urlIssue) {
        errors.push({ path: urlPath, key: urlIssue })
      }
      socials.push({ label, url })
    })
  }

  const player = { enabled: true, volume: 50 }
  if (!isRecord(input.player) || !hasExactKeys(input.player, ['enabled', 'volume'])) {
    errors.push({ path: 'player', key: 'settings.validation.playerStructure' })
  } else {
    if (typeof input.player.enabled !== 'boolean') {
      errors.push({
        path: 'player.enabled',
        key: 'settings.validation.booleanFieldInvalid',
        params: { field: 'player.enabled' },
      })
    } else {
      player.enabled = input.player.enabled
    }
    const volumeValue = input.player.volume
    if (
      typeof volumeValue !== 'number' ||
      !Number.isInteger(volumeValue) ||
      volumeValue < 0 ||
      volumeValue > 100
    ) {
      errors.push({ path: 'player.volume', key: 'settings.validation.volumeRange' })
    } else {
      player.volume = volumeValue
    }
  }

  const seo = { title: '', description: '' }
  if (!isRecord(input.seo) || !hasExactKeys(input.seo, ['title', 'description'])) {
    errors.push({ path: 'seo', key: 'settings.validation.seoStructure' })
  } else {
    if (typeof input.seo.title !== 'string') {
      errors.push({
        path: 'seo.title',
        key: 'settings.validation.stringFieldInvalid',
        params: { field: 'seo.title' },
      })
    } else {
      seo.title = input.seo.title
      if (charCount(seo.title) > 100) {
        errors.push({ path: 'seo.title', key: 'settings.validation.seoTitleMax' })
      }
    }
    if (typeof input.seo.description !== 'string') {
      errors.push({
        path: 'seo.description',
        key: 'settings.validation.stringFieldInvalid',
        params: { field: 'seo.description' },
      })
    } else {
      seo.description = input.seo.description
      if (charCount(seo.description) > 300) {
        errors.push({ path: 'seo.description', key: 'settings.validation.seoDescriptionMax' })
      }
    }
  }

  if (errors.length > 0) return { settings: null, errors }

  return {
    settings: {
      revision,
      name: rawName,
      logo,
      avatar,
      signature,
      backgrounds,
      accent,
      font,
      opacity,
      blur,
      motion,
      particles,
      navigation,
      modules,
      socials,
      footer,
      player,
      seo,
      announcement,
      studio,
    },
    errors: [],
  }
}

export function referencedMediaUrls(settings: {
  logo: string
  avatar: string
  backgrounds: Partial<Record<BackgroundKey, string>>
}): string[] {
  const urls = new Set<string>()
  if (settings.logo) urls.add(settings.logo)
  if (settings.avatar) urls.add(settings.avatar)
  for (const value of Object.values(settings.backgrounds)) {
    if (typeof value === 'string' && value) urls.add(value)
  }
  return [...urls]
}
