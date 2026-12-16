import { ref } from 'vue'

import type { Locale, MessageKey, Messages } from './schema'
import { enUS } from './locales/en-US'
import { jaJP } from './locales/ja-JP'
import { zhCN } from './locales/zh-CN'

export type { Locale, MessageKey } from './schema'

const STORAGE_KEY = 'blog-admin-locale'
const DEFAULT_LOCALE: Locale = 'zh-CN'
const LOCALE_TAGS: Record<Locale, string> = {
  'zh-CN': 'zh-CN',
  'en-US': 'en-US',
  'ja-JP': 'ja-JP',
}

const dictionaries: Record<Locale, Messages> = {
  'zh-CN': zhCN,
  'en-US': enUS,
  'ja-JP': jaJP,
}

function isLocale(value: unknown): value is Locale {
  return typeof value === 'string' && value in dictionaries
}

function readStoredLocale(): Locale {
  try {
    const stored = window.localStorage.getItem(STORAGE_KEY)
    return isLocale(stored) ? stored : DEFAULT_LOCALE
  } catch {
    return DEFAULT_LOCALE
  }
}

function applyDocumentLocale(locale: Locale): void {
  if (typeof document !== 'undefined') {
    document.documentElement.lang = LOCALE_TAGS[locale]
  }
}

const localeRef = ref<Locale>(readStoredLocale())
applyDocumentLocale(localeRef.value)

function lookup(messages: Messages, key: string): string | undefined {
  let current: unknown = messages
  for (const segment of key.split('.')) {
    if (typeof current !== 'object' || current === null || !(segment in current)) {
      return undefined
    }
    current = (current as Record<string, unknown>)[segment]
  }
  return typeof current === 'string' ? current : undefined
}

function interpolate(template: string, params?: Record<string, string | number>): string {
  if (!params) return template
  return template.replace(/\{(\w+)\}/g, (match, name: string) => {
    const value = params[name]
    return value === undefined ? match : String(value)
  })
}

export function translate(key: MessageKey, params?: Record<string, string | number>): string {
  const template =
    lookup(dictionaries[localeRef.value], key) ?? lookup(dictionaries[DEFAULT_LOCALE], key) ?? key
  return interpolate(template, params)
}

export function setLocale(next: Locale): void {
  if (!isLocale(next)) return
  localeRef.value = next
  applyDocumentLocale(next)
  try {
    window.localStorage.setItem(STORAGE_KEY, next)
  } catch {
    // 本地存储不可用时仅保持内存中的语言设置
  }
}

export function formatDateTime(value: string | null | undefined): string {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '—'
  return new Intl.DateTimeFormat(LOCALE_TAGS[localeRef.value], {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  }).format(date)
}

export function formatTime(value: string | null | undefined): string {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '—'
  return new Intl.DateTimeFormat(LOCALE_TAGS[localeRef.value], {
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  }).format(date)
}

export function useI18n() {
  return {
    locale: localeRef,
    t: translate,
    formatDateTime,
    formatTime,
  }
}
