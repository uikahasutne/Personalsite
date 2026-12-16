import { useI18n, type Locale } from '@/i18n'
import { enUS } from './en-US'
import { jaJP } from './ja-JP'
import { zhCN, type FeatureMessageKey, type FeatureMessages } from './zh-CN'

export type { FeatureMessageKey, FeatureMessages } from './zh-CN'

const dictionaries: Record<Locale, FeatureMessages> = {
  'zh-CN': zhCN,
  'en-US': enUS,
  'ja-JP': jaJP,
}

function interpolate(template: string, params?: Record<string, string | number>): string {
  if (!params) return template
  return template.replace(/\{(\w+)\}/g, (match, name: string) => {
    const value = params[name]
    return value === undefined ? match : String(value)
  })
}

/** Translate a feature-module resource for an explicit locale (also useful in tests). */
export function translateFeature(
  locale: Locale,
  key: FeatureMessageKey,
  params?: Record<string, string | number>,
): string {
  const dictionary = dictionaries[locale] ?? dictionaries['zh-CN']
  return interpolate(dictionary[key] ?? zhCN[key] ?? key, params)
}

export function useFeatureI18n() {
  const { locale } = useI18n()

  function tf(key: FeatureMessageKey, params?: Record<string, string | number>): string {
    return translateFeature(locale.value, key, params)
  }

  return { locale, tf }
}
