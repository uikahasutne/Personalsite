import { useI18n, type Locale, type MessageKey } from '@/i18n';
import en from './en';
import ja from './ja';
import zhCN, { type MusicMessageKey } from './zh-CN';

export type { MusicMessageKey };

type ExtendedKey = MusicMessageKey | MessageKey;

const catalogs: Record<Locale, Record<MusicMessageKey, string>> = {
  'zh-CN': zhCN,
  en,
  ja,
};

function isMusicKey(key: string): key is MusicMessageKey {
  return Object.prototype.hasOwnProperty.call(zhCN, key);
}

/**
 * Music-module translator. Music keys live under i18n/music/ and follow the
 * active site locale; generic keys such as `errors.*` fall back to the base
 * catalog so wording stays consistent across modules.
 */
export function useMusicI18n() {
  const { locale, t: baseT } = useI18n();

  function t(key: ExtendedKey, params?: Record<string, string | number>): string {
    if (!isMusicKey(key)) return baseT(key, params);
    const template = catalogs[locale.value][key];
    if (!params) return template;
    return template.replace(/\{(\w+)\}/g, (match, name: string) => {
      const value = params[name];
      return value === undefined ? match : String(value);
    });
  }

  return { t };
}
