import { computed, ref, watch } from 'vue'
import { defineStore } from 'pinia'

export type ThemeMode = 'system' | 'light' | 'dark'

const STORAGE_KEY = 'blog-admin-theme'
const DARK_QUERY = '(prefers-color-scheme: dark)'
const REDUCED_MOTION_QUERY = '(prefers-reduced-motion: reduce)'

function isThemeMode(value: unknown): value is ThemeMode {
  return value === 'system' || value === 'light' || value === 'dark'
}

function readStoredMode(): ThemeMode {
  try {
    const stored = window.localStorage.getItem(STORAGE_KEY)
    return isThemeMode(stored) ? stored : 'system'
  } catch {
    return 'system'
  }
}

function mediaMatches(query: string): boolean {
  return typeof window.matchMedia === 'function' && window.matchMedia(query).matches
}

export const useThemeStore = defineStore('theme', () => {
  const mode = ref<ThemeMode>(readStoredMode())
  const systemDark = ref(mediaMatches(DARK_QUERY))
  const prefersReducedMotion = ref(mediaMatches(REDUCED_MOTION_QUERY))

  const resolved = computed<'light' | 'dark'>(() => {
    if (mode.value === 'system') return systemDark.value ? 'dark' : 'light'
    return mode.value
  })

  function applyTheme(): void {
    const root = document.documentElement
    root.dataset.theme = resolved.value
    root.classList.toggle('dark', resolved.value === 'dark')
    root.dataset.motion = prefersReducedMotion.value ? 'off' : 'on'
  }

  function setMode(next: ThemeMode): void {
    if (!isThemeMode(next)) return
    mode.value = next
    try {
      window.localStorage.setItem(STORAGE_KEY, next)
    } catch {
      // 本地存储不可用时仅保持当前页面内的主题设置
    }
  }

  let initialized = false

  function init(): void {
    if (initialized) return
    initialized = true
    applyTheme()

    if (typeof window.matchMedia === 'function') {
      window.matchMedia(DARK_QUERY).addEventListener('change', (event) => {
        systemDark.value = event.matches
      })
      window
        .matchMedia(REDUCED_MOTION_QUERY)
        .addEventListener('change', (event) => {
          prefersReducedMotion.value = event.matches
        })
    }

    window.addEventListener('storage', (event) => {
      if (event.key === STORAGE_KEY && isThemeMode(event.newValue)) {
        mode.value = event.newValue
      }
    })
  }

  watch([resolved, prefersReducedMotion], applyTheme, { flush: 'sync' })

  return {
    mode,
    resolved,
    systemDark,
    prefersReducedMotion,
    setMode,
    init,
  }
})
