import { apiGet, invalidResponse, isRecord, type RequestOptions } from './http';
import { arrayValue, recordValue, stringValue } from './records';
import {
  isValidMediaUrl,
  MAX_SOCIAL_LABEL_LENGTH,
  MAX_SOCIAL_URL_LENGTH,
  type SocialLink,
} from '@/lib/settings';

// Public profile singleton: GET /api/v1/profile
// {intro, avatar, socials, techStack}. Avatar and socials inherit the site
// settings when empty (docs/FEATURES.md).
export interface Profile {
  intro: string;
  photo?: string;
  avatar: string;
  socials: SocialLink[];
  techStack: string[];
}

export function isSafeHttpsUrl(value: unknown): value is string {
  if (typeof value !== 'string') return false;
  const trimmed = value.trim();
  if (trimmed.length < 1 || trimmed.length > MAX_SOCIAL_URL_LENGTH) return false;
  if (/\s/.test(trimmed)) return false;
  if (!/^https:\/\//i.test(trimmed)) return false;
  const authority = trimmed.slice('https://'.length).split(/[/?#]/, 1)[0] ?? '';
  if (authority.includes('@')) return false;
  try {
    const parsed = new URL(trimmed);
    return (
      parsed.protocol === 'https:' &&
      parsed.hostname.length > 0 &&
      parsed.username === '' &&
      parsed.password === ''
    );
  } catch {
    return false;
  }
}

function parseProfileSocials(value: unknown): SocialLink[] {
  const result: SocialLink[] = [];
  for (const entry of arrayValue(value)) {
    if (!isRecord(entry)) continue;
    const label = typeof entry['label'] === 'string' ? entry['label'].trim() : '';
    if (label.length < 1 || label.length > MAX_SOCIAL_LABEL_LENGTH) continue;
    if (!isSafeHttpsUrl(entry['url'])) continue;
    result.push({ label, url: entry['url'].trim() });
  }
  return result;
}

function parseProfile(value: unknown): Profile {
  if (!isRecord(value)) throw invalidResponse();
  const record = recordValue(value);
  const rawAvatar = record['avatar'];
  const techStack = arrayValue(record['techStack'])
    .map((item) => stringValue(item).trim())
    .filter((item) => item.length > 0);
  return {
    intro: typeof record['intro'] === 'string' ? record['intro'] : '',
    photo: typeof record['photo'] === 'string' && isValidMediaUrl(record['photo']) ? record['photo'] : '',
    avatar: isValidMediaUrl(rawAvatar) ? rawAvatar : '',
    socials: parseProfileSocials(record['socials'] ?? []),
    techStack,
  };
}

export function getProfile(options: RequestOptions = {}): Promise<Profile> {
  return apiGet('/profile', parseProfile, options);
}
