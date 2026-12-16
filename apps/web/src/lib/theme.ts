import type { SiteFont, SiteSettings } from './settings';

export interface Rgb {
  r: number;
  g: number;
  b: number;
}

export interface DerivedAccent {
  light: string;
  dark: string;
  onLight: string;
  onDark: string;
}

// Accent text can sit directly on the backdrop over a custom page image.
// In light theme the worst readable composite is the 86% paper scrim over a
// black image (#cfcbd7); glass cards at the minimum 40% opacity over the
// brand orb are lighter, so they have at least as much contrast.
const LIGHT_WORST_BACKGROUND = '#cfcbd7';
// In dark theme the worst case is the 86% dark paper scrim over a white image
// (#383546). Deriving against it also keeps the dark ink (#211b35) readable
// on accent-filled buttons.
const DARK_WORST_BACKGROUND = '#383546';
const LIGHT_ACCENT_TARGET = '#211B35';
const DARK_ACCENT_TARGET = '#FFFFFF';

export const LIGHT_ON_ACCENT = '#FFFFFF';
export const DARK_ON_ACCENT = '#211B35';

const MIN_CONTRAST = 4.6;

export const SERIF_STACK = '"Noto Serif SC", "Songti SC", SimSun, serif';
export const SANS_STACK = 'system-ui, "Microsoft YaHei", sans-serif';

export function parseHex(value: string): Rgb | null {
  if (!/^#[0-9a-fA-F]{6}$/.test(value)) return null;
  return {
    r: Number.parseInt(value.slice(1, 3), 16),
    g: Number.parseInt(value.slice(3, 5), 16),
    b: Number.parseInt(value.slice(5, 7), 16),
  };
}

export function toHex(color: Rgb): string {
  const channel = (value: number): string =>
    Math.max(0, Math.min(255, Math.round(value)))
      .toString(16)
      .padStart(2, '0');
  return `#${channel(color.r)}${channel(color.g)}${channel(color.b)}`.toUpperCase();
}

function toLinear(channel: number): number {
  const normalized = channel / 255;
  return normalized <= 0.04045
    ? normalized / 12.92
    : Math.pow((normalized + 0.055) / 1.055, 2.4);
}

export function relativeLuminance(color: Rgb): number {
  return 0.2126 * toLinear(color.r) + 0.7152 * toLinear(color.g) + 0.0722 * toLinear(color.b);
}

export function contrastRatio(left: Rgb, right: Rgb): number {
  const a = relativeLuminance(left);
  const b = relativeLuminance(right);
  return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
}

function mix(base: Rgb, toward: Rgb, amount: number): Rgb {
  return {
    r: Math.round(base.r + (toward.r - base.r) * amount),
    g: Math.round(base.g + (toward.g - base.g) * amount),
    b: Math.round(base.b + (toward.b - base.b) * amount),
  };
}

function deriveReadable(base: Rgb, targetBackground: Rgb, toward: Rgb): string {
  for (let step = 0; step <= 1000; step += 1) {
    const candidate = mix(base, toward, step / 1000);
    if (contrastRatio(candidate, targetBackground) >= MIN_CONTRAST) {
      return toHex(candidate);
    }
  }
  return toHex(toward);
}

export function deriveAccent(accent: string): DerivedAccent {
  const base = parseHex(accent) ?? parseHex('#9381C9')!;
  const lightTarget = parseHex(LIGHT_WORST_BACKGROUND)!;
  const darkTarget = parseHex(DARK_WORST_BACKGROUND)!;
  const light = deriveReadable(base, lightTarget, parseHex(LIGHT_ACCENT_TARGET)!);
  const dark = deriveReadable(base, darkTarget, parseHex(DARK_ACCENT_TARGET)!);
  return {
    light,
    dark,
    onLight: LIGHT_ON_ACCENT,
    onDark: DARK_ON_ACCENT,
  };
}

export function fontStacks(font: SiteFont): { title: string; body: string } {
  if (font === 'serif') return { title: SERIF_STACK, body: SERIF_STACK };
  if (font === 'sans') return { title: SANS_STACK, body: SANS_STACK };
  return { title: SERIF_STACK, body: SANS_STACK };
}

const SITE_THEME_PROPERTIES = [
  '--site-accent-light',
  '--site-on-accent-light',
  '--site-accent-dark',
  '--site-on-accent-dark',
  '--site-title-font',
  '--site-body-font',
  '--site-glass-opacity',
  '--site-blur',
] as const;

// Applies validated settings as CSS custom properties. CSS in main.css maps
// them onto the existing design tokens for each resolved theme.
export function applySiteTheme(settings: SiteSettings | null): void {
  if (typeof document === 'undefined') return;
  const root = document.documentElement;
  if (!settings) {
    root.removeAttribute('data-settings');
    for (const property of SITE_THEME_PROPERTIES) {
      root.style.removeProperty(property);
    }
    return;
  }

  const accent = deriveAccent(settings.accent);
  const fonts = fontStacks(settings.font);
  root.setAttribute('data-settings', 'on');
  root.style.setProperty('--site-accent-light', accent.light);
  root.style.setProperty('--site-on-accent-light', accent.onLight);
  root.style.setProperty('--site-accent-dark', accent.dark);
  root.style.setProperty('--site-on-accent-dark', accent.onDark);
  root.style.setProperty('--site-title-font', fonts.title);
  root.style.setProperty('--site-body-font', fonts.body);
  root.style.setProperty('--site-glass-opacity', String(settings.opacity));
  root.style.setProperty('--site-blur', `${settings.blur}px`);
}
