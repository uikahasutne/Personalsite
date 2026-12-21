import { studioDefaults, validStudio, type StudioSettings } from '../../../../packages/studio-settings';
import { apiRequest } from './http'

export const NAVIGATION_OPTIONS = [
  'home',
  'articles',
  'categories',
  'tags',
  'archives',
  'moments',
  'music',
  'games',
  'albums',
  'projects',
  'about',
  'links',
  'guestbook',
] as const
export type NavigationKey = (typeof NAVIGATION_OPTIONS)[number]

export const MODULE_OPTIONS = ['latest', 'categories', 'archives', 'moments', 'collections'] as const
export type ModuleKey = (typeof MODULE_OPTIONS)[number]

export const FONT_OPTIONS = ['system', 'serif', 'sans'] as const
export type FontKey = (typeof FONT_OPTIONS)[number]

export const BACKGROUND_OPTIONS = [...NAVIGATION_OPTIONS, 'articleDetail', 'notes'] as const
export type BackgroundKey = (typeof BACKGROUND_OPTIONS)[number]

export const MAX_SOCIALS = 10
export const MAX_BACKGROUND_PIXELS = 20_000_000
export const MEDIA_URL_PATTERN = /^\/api\/v1\/media\/[0-9a-f]{32}$/

export interface SocialLink {
  label: string
  url: string
}

export interface PlayerSettings {
  enabled: boolean
  volume: number
}

export interface SeoSettings {
  title: string
  description: string
}

export interface SiteSettings {
  revision: number
  name: string
  logo: string
  avatar: string
  signature: string
  backgrounds: Partial<Record<BackgroundKey, string>>
  accent: string
  font: FontKey
  opacity: number
  blur: number
  motion: boolean
  particles: boolean
  navigation: NavigationKey[]
  modules: ModuleKey[]
  socials: SocialLink[]
  footer: string
  player: PlayerSettings
  seo: SeoSettings
  studio: StudioSettings;
  announcement: string
}

const endpoint = '/api/v1/admin/settings'

export function createDefaultSettings(): SiteSettings {
  return {
    revision: 0,
    name: '个人博客',
    logo: '',
    avatar: '',
    signature: '愿每一次到站，都有故事可写。',
    backgrounds: {},
    accent: '#9381C9',
    font: 'system',
    opacity: 80,
    blur: 16,
    motion: true,
    particles: true,
    navigation: ['home', 'articles', 'categories', 'tags', 'archives'],
    modules: ['latest', 'categories', 'archives'],
    socials: [],
    footer: '',
    player: { enabled: true, volume: 50 },
    seo: { title: '', description: '' },
    studio: studioDefaults(),
  announcement: '',
  }
}

export function cloneSettings(settings: SiteSettings): SiteSettings {
  return {
    ...settings,
    studio: validStudio(settings.studio) ? { ...settings.studio, nav: [...settings.studio.nav] } : studioDefaults(),
    backgrounds: { ...settings.backgrounds },
    navigation: [...settings.navigation],
    modules: [...settings.modules],
    socials: settings.socials.map((social) => ({ ...social })),
    player: { ...settings.player },
    seo: { ...settings.seo },
  }
}

export async function loadAdminSettings(token: string): Promise<SiteSettings> {
  return apiRequest<SiteSettings>(endpoint, { token })
}

export async function saveAdminSettings(
  settings: SiteSettings,
  token: string,
): Promise<SiteSettings> {
  return apiRequest<SiteSettings>(endpoint, {
    method: 'PUT',
    body: settings,
    token,
  })
}
