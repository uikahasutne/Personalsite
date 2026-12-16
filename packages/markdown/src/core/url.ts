const SCHEME_RE = /^([a-z][a-z0-9+.-]*):/i;
const CONTROL_AND_SPACE_RE = /[\u0000-\u0020\u007f-\u009f]+/g;
const SAFE_DATA_IMAGE_RE =
  /^data:image\/(?:png|jpe?g|gif|webp|avif);base64,[a-z0-9+/=]+$/i;

/** Remove ASCII control characters and whitespace that browsers ignore in URL schemes. */
export function compactUrl(url: string): string {
  return url.replace(CONTROL_AND_SPACE_RE, '');
}

/** Return the lower-case URL scheme, or null for relative/protocol-relative URLs. */
export function getUrlScheme(url: string): string | null {
  const match = SCHEME_RE.exec(compactUrl(url.trim()));
  return match ? (match[1] ?? '').toLowerCase() : null;
}

/**
 * Links may navigate only to http(s), mailto, tel or relative URLs.
 * javascript:, vbscript:, data:, file:, blob: and every other scheme are rejected.
 */
export function isSafeLinkUrl(url: string): boolean {
  const trimmed = url.trim();
  if (!trimmed) return false;
  const scheme = getUrlScheme(trimmed);
  if (scheme === null) return true;
  return scheme === 'http' || scheme === 'https' || scheme === 'mailto' || scheme === 'tel';
}

/**
 * Images may load from http(s), relative URLs or base64 raster data URLs.
 * SVG data URLs, HTML data URLs, javascript:, blob:, file: and other schemes are rejected.
 */
export function isSafeImageUrl(url: string): boolean {
  const trimmed = url.trim();
  if (!trimmed) return false;
  const scheme = getUrlScheme(trimmed);
  if (scheme === null) return true;
  if (scheme === 'http' || scheme === 'https') return true;
  if (scheme === 'data') {
    return SAFE_DATA_IMAGE_RE.test(compactUrl(trimmed));
  }
  return false;
}

/**
 * True for URLs that cause a network request outside the current document:
 * http(s) and protocol-relative URLs (including backslash variants that
 * browsers normalize to slashes).
 */
export function isRemoteResourceUrl(url: string): boolean {
  const trimmed = url.trim();
  const scheme = getUrlScheme(trimmed);
  if (scheme === 'http' || scheme === 'https') return true;
  if (scheme !== null) return false;
  const slashNormalized = compactUrl(trimmed).replace(/\\/g, '/');
  return slashNormalized.startsWith('//');
}

/** External navigation links (opened in a new tab in normal reading mode). */
export function isExternalLinkUrl(url: string): boolean {
  return isRemoteResourceUrl(url);
}

/** Whether an image URL is not a request to an external host. */
export function isPreviewAllowedImageUrl(url: string): boolean {
  const trimmed = url.trim();
  if (!trimmed) return false;
  if (!isSafeImageUrl(trimmed)) return false;
  return !isRemoteResourceUrl(trimmed);
}
