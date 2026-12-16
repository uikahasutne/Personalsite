const WORD_CHAR_RE = /[\p{L}\p{N}\p{M}]/u;
const SPACE_OR_SEPARATOR_RE = /[\s\-_]/u;

/** Convert heading text into a deterministic, Unicode-aware slug. */
export function slugifyHeading(text: string): string {
  const normalized = text.normalize('NFKC').trim().toLowerCase();
  let slug = '';
  for (const char of normalized) {
    if (WORD_CHAR_RE.test(char)) {
      slug += char;
    } else if (SPACE_OR_SEPARATOR_RE.test(char)) {
      slug += '-';
    }
    // Punctuation and symbols are dropped.
  }
  slug = slug.replace(/-+/g, '-').replace(/^-+|-+$/g, '');
  return slug;
}

export type HeadingIdAllocator = (text: string) => string;

/**
 * Create a per-document allocator that produces stable ids and appends
 * -2, -3, ... to duplicates (allocating around already-used suffixes).
 */
export function createHeadingIdAllocator(): HeadingIdAllocator {
  const used = new Set<string>();
  return (text: string): string => {
    const base = slugifyHeading(text) || 'section';
    let candidate = base;
    let suffix = 2;
    while (used.has(candidate)) {
      candidate = `${base}-${suffix}`;
      suffix += 1;
    }
    used.add(candidate);
    return candidate;
  };
}
