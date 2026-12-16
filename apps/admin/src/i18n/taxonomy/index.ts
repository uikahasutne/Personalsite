import { useI18n, type Locale } from '@/i18n'
import { enUS } from './en-US'
import { jaJP } from './ja-JP'
import { zhCN, type TaxonomyMessageKey, type TaxonomyMessages } from './zh-CN'

export type { TaxonomyMessageKey, TaxonomyMessages } from './zh-CN'

const dictionaries: Record<Locale, TaxonomyMessages> = {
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

/** Translate a taxonomy/article-delete resource for an explicit locale (also useful in tests). */
export function translateTaxonomy(
  locale: Locale,
  key: TaxonomyMessageKey,
  params?: Record<string, string | number>,
): string {
  const dictionary = dictionaries[locale] ?? dictionaries['zh-CN']
  return interpolate(dictionary[key] ?? zhCN[key] ?? key, params)
}

export function useTaxonomyI18n() {
  const { locale } = useI18n()

  function tt(key: TaxonomyMessageKey, params?: Record<string, string | number>): string {
    return translateTaxonomy(locale.value, key, params)
  }

  return { locale, tt }
}
