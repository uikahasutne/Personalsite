import { apiGet, invalidResponse, isRecord, type RequestOptions } from './http';
import { sanitizeSiteSettings, type SiteSettings } from '@/lib/settings';

function parseSettings(value: unknown): SiteSettings {
  if (!isRecord(value)) throw invalidResponse();
  return sanitizeSiteSettings(value);
}

export function getSettings(options: RequestOptions = {}): Promise<SiteSettings> {
  return apiGet('/settings', parseSettings, options);
}
