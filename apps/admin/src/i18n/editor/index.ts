import { computed } from 'vue'
import type { MarkdownLocale } from '@blog/markdown'

import { useI18n, type Locale } from '@/i18n'
import { enUS } from './en-US'
import { jaJP } from './ja-JP'
import { zhCN, type EditorMessageKey, type EditorMessages } from './zh-CN'

export type { EditorMessageKey, EditorMessages } from './zh-CN'

const dictionaries: Record<Locale, EditorMessages> = {
  'zh-CN': zhCN,
  'en-US': enUS,
  'ja-JP': jaJP,
}

const MARKDOWN_LOCALES: Record<Locale, MarkdownLocale> = {
  'zh-CN': 'zh-CN',
  'en-US': 'en',
  'ja-JP': 'ja',
}

function interpolate(template: string, params?: Record<string, string | number>): string {
  if (!params) return template
  return template.replace(/\{(\w+)\}/g, (match, name: string) => {
    const value = params[name]
    return value === undefined ? match : String(value)
  })
}

/** Translate an editor resource for an explicit locale (also useful in tests). */
export function translateEditor(
  locale: Locale,
  key: EditorMessageKey,
  params?: Record<string, string | number>,
): string {
  const dictionary = dictionaries[locale] ?? dictionaries['zh-CN']
  return interpolate(dictionary[key] ?? zhCN[key] ?? key, params)
}

export function toMarkdownLocale(locale: Locale): MarkdownLocale {
  return MARKDOWN_LOCALES[locale] ?? 'zh-CN'
}

export function useEditorI18n() {
  const { locale } = useI18n()

  function te(key: EditorMessageKey, params?: Record<string, string | number>): string {
    return translateEditor(locale.value, key, params)
  }

  const markdownLocale = computed<MarkdownLocale>(() => toMarkdownLocale(locale.value))

  return { locale, te, markdownLocale }
}
