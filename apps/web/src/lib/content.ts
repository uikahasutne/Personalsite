export const COLLECTIONS_PAGE_SIZE = 24;
export const MOMENTS_PAGE_SIZE = 10;

// Validates a local media URL; anything else is dropped so broken or unsafe
// values never reach an <img src>.
export function safeMediaUrl(value: string | null | undefined): string {
  return typeof value === 'string' && /^\/api\/v1\/media\/[0-9a-f]{32}$/.test(value)
    ? value
    : '';
}

// Only absolute HTTPS links without embedded credentials are rendered.
export function safeExternalUrl(value: string | null | undefined): string {
  if (typeof value !== 'string') return '';
  const trimmed = value.trim();
  if (trimmed.length < 1 || trimmed.length > 500 || /\s/.test(trimmed)) return '';
  if (!/^https:\/\//i.test(trimmed)) return '';
  const authority = trimmed.slice('https://'.length).split(/[/?#]/, 1)[0] ?? '';
  if (authority.includes('@')) return '';
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== 'https:' || !parsed.hostname) return '';
    if (parsed.username !== '' || parsed.password !== '') return '';
    return trimmed;
  } catch {
    return '';
  }
}

export function formatGameScore(rating: number | null): string {
  if (rating === null) return '';
  return rating.toFixed(1);
}

export function formatHours(hours: number | null): string {
  if (hours === null) return '';
  return Number.isInteger(hours) ? String(hours) : hours.toFixed(1);
}

export function formatProfileDate(value: string | null | undefined, locale: string): string {
  if (!value) return '';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '';
  try {
    return new Intl.DateTimeFormat(locale, {
      year: 'numeric',
      month: 'long',
      day: 'numeric',
      timeZone: 'Asia/Shanghai',
    }).format(date);
  } catch {
    return '';
  }
}
