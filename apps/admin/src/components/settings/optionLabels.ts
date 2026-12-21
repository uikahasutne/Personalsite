import type {
  BackgroundKey,
  FontKey,
  ModuleKey,
  NavigationKey,
} from '@/api/settings'
import type { MessageKey } from '@/i18n'

export const NAVIGATION_LABEL_KEYS: Record<NavigationKey, MessageKey> = {
  home: 'settings.options.navigation.home',
  articles: 'settings.options.navigation.articles',
  categories: 'settings.options.navigation.categories',
  tags: 'settings.options.navigation.tags',
  archives: 'settings.options.navigation.archives',
  moments: 'settings.options.navigation.moments',
  music: 'settings.options.navigation.music',
  games: 'settings.options.navigation.games',
  albums: 'settings.options.navigation.albums',
  projects: 'settings.options.navigation.projects',
  about: 'settings.options.navigation.about',
  links: 'settings.options.navigation.links',
  guestbook: 'settings.options.navigation.guestbook',
}

export const MODULE_LABEL_KEYS: Record<ModuleKey, MessageKey> = {
  latest: 'settings.options.modules.latest',
  categories: 'settings.options.modules.categories',
  archives: 'settings.options.modules.archives',
  moments: 'settings.options.modules.moments',
  collections: 'settings.options.modules.collections',
}

export const BACKGROUND_LABEL_KEYS: Record<BackgroundKey, MessageKey> = {
  home: 'settings.options.navigation.home',
  articles: 'settings.options.navigation.articles',
  categories: 'settings.options.navigation.categories',
  tags: 'settings.options.navigation.tags',
  archives: 'settings.options.navigation.archives',
  moments: 'settings.options.navigation.moments',
  music: 'settings.options.navigation.music',
  games: 'settings.options.navigation.games',
  albums: 'settings.options.navigation.albums',
  projects: 'settings.options.navigation.projects',
  about: 'settings.options.navigation.about',
  links: 'settings.options.navigation.links',
  guestbook: 'settings.options.navigation.guestbook',
  notes: 'settings.studio.notes',
  articleDetail: 'settings.fields.backgrounds.articleDetail',
}

export const FONT_LABEL_KEYS: Record<FontKey, MessageKey> = {
  system: 'settings.fields.font.options.system',
  serif: 'settings.fields.font.options.serif',
  sans: 'settings.fields.font.options.sans',
}
