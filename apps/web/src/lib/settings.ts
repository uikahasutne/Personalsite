import { studioDefaults, validStudio, type StudioSettings } from '../../../../packages/studio-settings';
// Public site settings contract from docs/BACKOFFICE.md.
// Every value coming from GET /api/v1/settings is sanitized field by field so
// malformed or unsafe values fall back to the documented defaults instead of
// reaching the DOM.

export const NAV_KEYS = [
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
] as const;

export type NavKey = (typeof NAV_KEYS)[number];

export const MODULE_KEYS = [
  'latest',
  'categories',
  'archives',
  'moments',
  'collections',
] as const;

export type ModuleKey = (typeof MODULE_KEYS)[number];

export const BACKGROUND_KEYS = [...NAV_KEYS, 'articleDetail', 'notes'] as const;

export type BackgroundKey = (typeof BACKGROUND_KEYS)[number];

export const FONT_OPTIONS = ['system', 'serif', 'sans'] as const;

export type SiteFont = (typeof FONT_OPTIONS)[number];

export interface SocialLink {
  label: string;
  url: string;
}

export interface SiteSettings {
  revision: number;
  name: string;
  logo: string;
  avatar: string;
  signature: string;
  backgrounds: Partial<Record<BackgroundKey, string>>;
  accent: string;
  font: SiteFont;
  opacity: number;
  blur: number;
  motion: boolean;
  particles: boolean;
  navigation: NavKey[];
  modules: ModuleKey[];
  socials: SocialLink[];
  footer: string;
  player: { enabled: boolean; volume: number };
  seo: { title: string; description: string };
  studio: StudioSettings;
  announcement: string;
}

export const DEFAULT_NAVIGATION: readonly NavKey[] = [
  'home',
  'articles',
  'categories',
  'tags',
  'archives',
];

export const DEFAULT_MODULES: readonly ModuleKey[] = ['latest', 'categories', 'archives'];

export const DEFAULT_SETTINGS: SiteSettings = {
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
  navigation: [...DEFAULT_NAVIGATION],
  modules: [...DEFAULT_MODULES],
  socials: [],
  footer: '',
  player: { enabled: true, volume: 50 },
  seo: { title: '', description: '' },
  studio: studioDefaults(),
  announcement: '',
};

export const MAX_NAME_LENGTH = 40;
export const MAX_SIGNATURE_LENGTH = 200;
export const MAX_FOOTER_LENGTH = 200;
export const MAX_ANNOUNCEMENT_LENGTH = 500;
export const MAX_SEO_TITLE_LENGTH = 100;
export const MAX_SEO_DESCRIPTION_LENGTH = 300;
export const MAX_SOCIALS = 10;
export const MAX_SOCIAL_LABEL_LENGTH = 40;
export const MAX_SOCIAL_URL_LENGTH = 500;
export const MIN_OPACITY = 40;
export const MAX_OPACITY = 100;
export const MIN_BLUR = 0;
export const MAX_BLUR = 32;
export const MIN_VOLUME = 0;
export const MAX_VOLUME = 100;

export const ACCENT_PATTERN = /^#[0-9a-fA-F]{6}$/;
export const MEDIA_URL_PATTERN = /^\/api\/v1\/media\/[0-9a-f]{32}$/;

const NAV_KEY_SET = new Set<string>(NAV_KEYS);
const MODULE_KEY_SET = new Set<string>(MODULE_KEYS);
const BACKGROUND_KEY_SET = new Set<string>(BACKGROUND_KEYS);
const FONT_SET = new Set<string>(FONT_OPTIONS);

function isPlainRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

export function isValidMediaUrl(value: unknown): value is string {
  return typeof value === 'string' && (MEDIA_URL_PATTERN.test(value) ||
    (import.meta.env.MODE === 'static-preview' && /^\/site-media\/[0-9a-f]{32}\.(jpg|png)$/.test(value)));
}

function sanitizeMediaUrl(value: unknown): string {
  return isValidMediaUrl(value) ? value : '';
}

function sanitizeBoundedString(value: unknown, maxLength: number, fallback: string): string {
  if (typeof value !== 'string' || value.length > maxLength) return fallback;
  return value;
}

function sanitizeName(value: unknown): string {
  if (typeof value !== 'string') return DEFAULT_SETTINGS.name;
  const trimmed = value.trim();
  if (trimmed.length < 1 || trimmed.length > MAX_NAME_LENGTH) return DEFAULT_SETTINGS.name;
  return trimmed;
}

function sanitizeAccent(value: unknown): string {
  if (typeof value !== 'string' || !ACCENT_PATTERN.test(value)) return DEFAULT_SETTINGS.accent;
  return value.toUpperCase();
}

function sanitizeFont(value: unknown): SiteFont {
  return typeof value === 'string' && FONT_SET.has(value) ? (value as SiteFont) : DEFAULT_SETTINGS.font;
}

function sanitizeInteger(value: unknown, min: number, max: number, fallback: number): number {
  if (typeof value !== 'number' || !Number.isInteger(value) || value < min || value > max) {
    return fallback;
  }
  return value;
}

function sanitizeBoolean(value: unknown, fallback: boolean): boolean {
  return typeof value === 'boolean' ? value : fallback;
}

function sanitizeBackgrounds(value: unknown): Partial<Record<BackgroundKey, string>> {
  if (!isPlainRecord(value)) return {};
  const result: Partial<Record<BackgroundKey, string>> = {};
  for (const [key, raw] of Object.entries(value)) {
    if (!BACKGROUND_KEY_SET.has(key)) continue;
    if (!isValidMediaUrl(raw)) continue;
    result[key as BackgroundKey] = raw;
  }
  return result;
}

function sanitizeNavigation(value: unknown): NavKey[] {
  if (!Array.isArray(value) || value.length === 0) return [...DEFAULT_NAVIGATION];
  const seen = new Set<string>();
  const result: NavKey[] = [];
  for (const item of value) {
    if (typeof item !== 'string' || !NAV_KEY_SET.has(item) || seen.has(item)) {
      return [...DEFAULT_NAVIGATION];
    }
    seen.add(item);
    result.push(item as NavKey);
  }
  if (!seen.has('home')) return [...DEFAULT_NAVIGATION];
  return result;
}

function sanitizeModules(value: unknown): ModuleKey[] {
  if (!Array.isArray(value)) return [...DEFAULT_MODULES];
  const seen = new Set<string>();
  const result: ModuleKey[] = [];
  for (const item of value) {
    if (typeof item !== 'string' || !MODULE_KEY_SET.has(item) || seen.has(item)) {
      return [...DEFAULT_MODULES];
    }
    seen.add(item);
    result.push(item as ModuleKey);
  }
  return result;
}

function sanitizeSocialUrl(value: unknown): string | null {
  if (typeof value !== 'string') return null;
  const trimmed = value.trim();
  if (trimmed.length < 1 || trimmed.length > MAX_SOCIAL_URL_LENGTH) return null;
  if (/\s/.test(trimmed)) return null;
  if (!/^https:\/\//i.test(trimmed)) return null;
  // Reject userinfo before and after parsing (including an empty "@host" form).
  const authority = trimmed.slice('https://'.length).split(/[/?#]/, 1)[0] ?? '';
  if (authority.includes('@')) return null;
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== 'https:') return null;
    if (!parsed.hostname) return null;
    if (parsed.username !== '' || parsed.password !== '') return null;
    return trimmed;
  } catch {
    return null;
  }
}

function sanitizeSocials(value: unknown): SocialLink[] {
  if (!Array.isArray(value)) return [];
  const result: SocialLink[] = [];
  for (const entry of value) {
    if (result.length >= MAX_SOCIALS) break;
    if (!isPlainRecord(entry)) continue;
    const rawLabel = entry['label'];
    const label = typeof rawLabel === 'string' ? rawLabel.trim() : '';
    if (label.length < 1 || label.length > MAX_SOCIAL_LABEL_LENGTH) continue;
    const url = sanitizeSocialUrl(entry['url']);
    if (!url) continue;
    result.push({ label, url });
  }
  return result;
}

function sanitizePlayer(value: unknown): { enabled: boolean; volume: number } {
  if (!isPlainRecord(value)) return { ...DEFAULT_SETTINGS.player };
  return {
    enabled: sanitizeBoolean(value['enabled'], DEFAULT_SETTINGS.player.enabled),
    volume: sanitizeInteger(value['volume'], MIN_VOLUME, MAX_VOLUME, DEFAULT_SETTINGS.player.volume),
  };
}

function sanitizeSeo(value: unknown): { title: string; description: string } {
  if (!isPlainRecord(value)) return { ...DEFAULT_SETTINGS.seo };
  return {
    title: sanitizeBoundedString(value['title'], MAX_SEO_TITLE_LENGTH, ''),
    description: sanitizeBoundedString(value['description'], MAX_SEO_DESCRIPTION_LENGTH, ''),
  };
}

export function sanitizeSiteSettings(raw: unknown): SiteSettings {
  if (!isPlainRecord(raw)) return sanitizeSiteSettings({});
  return {
    revision: sanitizeInteger(raw['revision'], 0, Number.MAX_SAFE_INTEGER, 0),
    name: sanitizeName(raw['name']),
    logo: sanitizeMediaUrl(raw['logo']),
    avatar: sanitizeMediaUrl(raw['avatar']),
    signature: sanitizeBoundedString(
      raw['signature'],
      MAX_SIGNATURE_LENGTH,
      DEFAULT_SETTINGS.signature,
    ),
    backgrounds: sanitizeBackgrounds(raw['backgrounds']),
    accent: sanitizeAccent(raw['accent']),
    font: sanitizeFont(raw['font']),
    opacity: sanitizeInteger(raw['opacity'], MIN_OPACITY, MAX_OPACITY, DEFAULT_SETTINGS.opacity),
    blur: sanitizeInteger(raw['blur'], MIN_BLUR, MAX_BLUR, DEFAULT_SETTINGS.blur),
    motion: sanitizeBoolean(raw['motion'], DEFAULT_SETTINGS.motion),
    particles: sanitizeBoolean(raw['particles'], DEFAULT_SETTINGS.particles),
    navigation: sanitizeNavigation(raw['navigation']),
    modules: sanitizeModules(raw['modules']),
    socials: sanitizeSocials(raw['socials']),
    footer: sanitizeBoundedString(raw['footer'], MAX_FOOTER_LENGTH, DEFAULT_SETTINGS.footer),
    player: sanitizePlayer(raw['player']),
    seo: sanitizeSeo(raw['seo']),
    studio: validStudio(raw.studio) ? raw.studio : studioDefaults(),
    announcement: sanitizeBoundedString(
      raw['announcement'],
      MAX_ANNOUNCEMENT_LENGTH,
      DEFAULT_SETTINGS.announcement,
    ),
  };
}

export function resolvePageBackground(
  settings: SiteSettings | null,
  key: BackgroundKey,
): string | null {
  if (!settings) return null;
  const url = settings.backgrounds[key];
  return isValidMediaUrl(url) ? url : null;
}
