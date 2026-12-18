<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import { Close, Menu, SwitchButton, UserFilled } from '@element-plus/icons-vue'

import BrandMark from '@/components/common/BrandMark.vue'
import ErrorNotice from '@/components/common/ErrorNotice.vue'
import ThemeMenu from '@/components/common/ThemeMenu.vue'
import { useI18n, type MessageKey } from '@/i18n'
import type { FeatureCollection } from '@/api/features'
import { loginLocation } from '@/router/session'
import { useAuthStore } from '@/stores/auth'

type NavSection = 'dashboard' | 'articles' | 'taxonomy' | 'media' | 'settings' | FeatureCollection | 'profile'
type NavGroupKey = 'overview' | 'content' | 'system'

interface NavItem {
  section: NavSection
  labelKey: MessageKey
  to: { name: string }
  icon: readonly string[]
}

interface NavGroup {
  key: NavGroupKey
  labelKey: MessageKey
  items: NavItem[]
}

const { t } = useI18n()
const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

// Inline stroke icons (24x24 viewBox) grouped by module for readable mobile navigation.
const ICON_PATHS: Record<NavSection, readonly string[]> = {
  dashboard: ['M4 13h6V4H4z', 'M14 20h6v-9h-6z', 'M4 20h6v-4H4z', 'M14 8h6V4h-6z'],
  articles: ['M6 4h9l3 3v13H6z', 'M9 11h6', 'M9 15h6'],
  taxonomy: ['M4 7h10', 'M4 12h16', 'M4 17h7', 'M18 5v4', 'M14 15v4'],
  moments: ['M5 5h14v11H9l-4 3z', 'M9 10h6'],
  music: ['M9 18V6l10-2v12', 'M9 18a2.5 2.5 0 1 1-5 0a2.5 2.5 0 0 1 5 0', 'M19 16a2.5 2.5 0 1 1-5 0a2.5 2.5 0 0 1 5 0'],
  games: ['M7 8h10a4 4 0 0 1 4 4v2a3 3 0 0 1-5 2l-1-1H9l-1 1a3 3 0 0 1-5-2v-2a4 4 0 0 1 4-4z', 'M8 11v3', 'M6.5 12.5h3', 'M16 11.5h.01', 'M18 13.5h.01'],
  albums: ['M4 6h16v12H4z', 'M4 16l4.5-4 3.5 3 3-2 5 4', 'M15.5 9.5h.01'],
  photos: ['M4 8h4l1.5-2h5L16 8h4v11H4z', 'M12 16.5a3.5 3.5 0 1 0 0-7a3.5 3.5 0 0 0 0 7z'],
  projects: ['M4 8h16v11H4z', 'M9 8V5h6v3', 'M4 13h16'],
  profile: ['M12 12a4 4 0 1 0 0-8a4 4 0 0 0 0 8z', 'M5 20a7 7 0 0 1 14 0'],
  media: ['M4 5h16v14H4z', 'M4 15l4-4 3 3 2-2 7 6', 'M15.5 9.5h.01'],
  settings: ['M12 15a3 3 0 1 0 0-6a3 3 0 0 0 0 6z', 'M12 3v2.5', 'M12 18.5V21', 'M3 12h2.5', 'M18.5 12H21', 'M5.6 5.6l1.8 1.8', 'M16.6 16.6l1.8 1.8', 'M18.4 5.6l-1.8 1.8', 'M7.4 16.6l-1.8 1.8'],
}

function navItem(section: NavSection, labelKey: MessageKey, name: string): NavItem {
  return { section, labelKey, to: { name }, icon: ICON_PATHS[section] }
}

const NAV_GROUPS: NavGroup[] = [
  {
    key: 'overview',
    labelKey: 'layout.nav.groups.overview',
    items: [navItem('dashboard', 'layout.nav.dashboard', 'dashboard')],
  },
  {
    key: 'content',
    labelKey: 'layout.nav.groups.content',
    items: [
      navItem('articles', 'layout.nav.articles', 'articles'),
      navItem('taxonomy', 'layout.nav.taxonomy', 'taxonomy'),
      navItem('moments', 'layout.nav.moments', 'moments'),
      navItem('music', 'layout.nav.music', 'music'),
      navItem('games', 'layout.nav.games', 'games'),
      navItem('albums', 'layout.nav.albums', 'albums'),
      navItem('photos', 'layout.nav.photos', 'photos'),
      navItem('projects', 'layout.nav.projects', 'projects'),
      navItem('profile', 'layout.nav.profile', 'profile'),
    ],
  },
  {
    key: 'system',
    labelKey: 'layout.nav.groups.system',
    items: [navItem('media', 'layout.nav.media', 'media'), navItem('settings', 'layout.nav.settings', 'settings')],
  },
]

const activeSection = computed<NavSection | null>(() => {
  const kind = route.meta.featureKind
  if (kind) return kind
  if (route.name === 'profile') return 'profile'
  if (route.name === 'articles' || route.name === 'article-new' || route.name === 'article-edit') {
    return 'articles'
  }
  if (route.name === 'taxonomy') return 'taxonomy'
  if (route.name === 'media') return 'media'
  if (route.name === 'settings') return 'settings'
  if (route.name === 'dashboard') return 'dashboard'
  return null
})

const MOBILE_QUERY = '(max-width: 63.99rem)'
const navOpen = ref(false)
const menuButtonRef = ref<HTMLButtonElement | null>(null)
const mobileNavRef = ref<HTMLElement | null>(null)

function isMobileViewport(): boolean {
  if (typeof window === 'undefined') return false
  if (typeof window.matchMedia !== 'function') return window.innerWidth < 1024
  return window.matchMedia(MOBILE_QUERY).matches
}

function closeNav(restoreFocus = false): void {
  if (!navOpen.value) return
  navOpen.value = false
  if (restoreFocus) {
    void nextTick(() => menuButtonRef.value?.focus())
  }
}

function toggleNav(): void {
  navOpen.value = !navOpen.value
  if (navOpen.value) {
    void nextTick(() => {
      const first = mobileNavRef.value?.querySelector<HTMLElement>('.admin-nav__link')
      first?.focus()
    })
  }
}

function handleKeydown(event: KeyboardEvent): void {
  if (event.key === 'Escape' && navOpen.value) {
    event.preventDefault()
    closeNav(true)
  }
}

watch(
  () => route.fullPath,
  () => {
    navOpen.value = false
  },
)

watch(navOpen, (open) => {
  if (typeof document === 'undefined') return
  document.removeEventListener('keydown', handleKeydown)
  if (open) document.addEventListener('keydown', handleKeydown)
})

onMounted(() => {
  window.addEventListener('resize', handleResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  document.removeEventListener('keydown', handleKeydown)
})

function handleResize(): void {
  if (!isMobileViewport() && navOpen.value) navOpen.value = false
}

const mainRef = ref<HTMLElement | null>(null)
const loggingOut = ref(false)
const logoutError = ref<unknown>(null)

async function handleLogout(): Promise<void> {
  if (loggingOut.value) return
  logoutError.value = null
  loggingOut.value = true
  try {
    const outcome = await auth.logout()
    await router.replace(
      outcome === 'already-invalid' ? loginLocation('expired') : loginLocation('loggedOut'),
    )
  } catch (error) {
    logoutError.value = error
  } finally {
    loggingOut.value = false
  }
}

onMounted(() => {
  void nextTick(() => {
    mainRef.value?.focus({ preventScroll: true })
  })
})
</script>

<template>
  <div class="admin-shell">
    <a class="skip-link" href="#main-content">{{ t('common.skipToMain') }}</a>
    <header class="admin-header" :class="{ 'is-nav-open': navOpen }">
      <div class="admin-header__inner">
        <RouterLink :to="{ name: 'dashboard' }" class="brand" :aria-label="t('app.name')">
          <BrandMark :size="34" />
          <span class="brand__text">
            <span class="brand__site">{{ t('app.siteName') }}</span>
            <span class="brand__badge">{{ t('app.shortName') }}</span>
          </span>
        </RouterLink>
        <button
          ref="menuButtonRef"
          type="button"
          class="admin-menu-toggle"
          :aria-expanded="navOpen"
          aria-controls="admin-main-nav"
          @click="toggleNav"
        >
          <el-icon :size="18" aria-hidden="true">
            <Close v-if="navOpen" />
            <Menu v-else />
          </el-icon>
          <span>{{ t('layout.nav.menuToggle') }}</span>
        </button>
        <nav
          id="admin-main-nav"
          ref="mobileNavRef"
          class="admin-nav"
          :class="{ 'is-open': navOpen }"
          :aria-label="t('layout.nav.label')"
        >
          <div v-for="group in NAV_GROUPS" :key="group.key" class="admin-nav__group">
            <p :id="`admin-nav-group-${group.key}`" class="admin-nav__group-label">
              {{ t(group.labelKey) }}
            </p>
            <ul class="admin-nav__list" :aria-labelledby="`admin-nav-group-${group.key}`">
              <li v-for="item in group.items" :key="item.section">
                <RouterLink
                  :to="item.to"
                  class="admin-nav__link"
                  :class="{ 'is-active': activeSection === item.section }"
                  :aria-current="activeSection === item.section ? 'page' : undefined"
                >
                  <svg class="admin-nav__icon" viewBox="0 0 24 24" aria-hidden="true" focusable="false">
                    <path v-for="(d, index) in item.icon" :key="index" :d="d" />
                  </svg>
                  <span>{{ t(item.labelKey) }}</span>
                </RouterLink>
              </li>
            </ul>
          </div>
        </nav>
        <div class="admin-header__actions">
          <ThemeMenu />
          <div
            class="user-chip"
            role="group"
            :aria-label="t('layout.currentUser', { username: auth.username || '—' })"
            :title="auth.username || undefined"
          >
            <el-icon :size="16" aria-hidden="true">
              <UserFilled />
            </el-icon>
            <span class="user-chip__name">{{ auth.username || '—' }}</span>
          </div>
          <el-button
            class="logout-button"
            :loading="loggingOut"
            :disabled="loggingOut"
            :aria-label="loggingOut ? t('common.loggingOut') : t('common.logout')"
            @click="handleLogout"
          >
            <el-icon v-if="!loggingOut" aria-hidden="true">
              <SwitchButton />
            </el-icon>
            <span>{{ loggingOut ? t('common.loggingOut') : t('common.logout') }}</span>
          </el-button>
        </div>
      </div>
    </header>

    <div v-if="logoutError" class="admin-banner">
      <div class="admin-banner__inner">
        <ErrorNotice
          :error="logoutError"
          :title="t('dashboard.logoutError.title')"
          :description="t('dashboard.logoutError.description')"
          show-retry
          :retrying="loggingOut"
          :retry-label="t('common.retry')"
          @retry="handleLogout"
        />
      </div>
    </div>

    <main id="main-content" ref="mainRef" class="admin-main" tabindex="-1">
      <RouterView />
    </main>
  </div>
</template>

<style scoped>
.admin-shell {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
  min-height: 100dvh;
  background:
    radial-gradient(
      circle at 8% 0%,
      color-mix(in srgb, var(--accent) 12%, transparent),
      transparent 32rem
    ),
    radial-gradient(
      circle at 100% 100%,
      color-mix(in srgb, var(--accent) 9%, transparent),
      transparent 30rem
    ),
    var(--paper);
}

.admin-header {
  position: sticky;
  top: 0;
  z-index: 100;
  border-bottom: 1px solid color-mix(in srgb, var(--edge) 70%, transparent);
  background-color: color-mix(in srgb, var(--paper) 82%, transparent);
  backdrop-filter: blur(var(--blur));
  -webkit-backdrop-filter: blur(var(--blur));
}

.admin-header__inner {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem 1rem;
  width: 100%;
  max-width: 78rem;
  margin: 0 auto;
  padding: 0.75rem clamp(1rem, 3vw, 2rem);
  box-sizing: border-box;
}

.admin-header.is-nav-open .admin-header__inner {
  align-content: flex-start;
  height: 100vh;
  height: 100dvh;
}

.admin-menu-toggle {
  display: inline-flex;
  align-items: center;
  gap: 0.375rem;
  min-height: 2.75rem;
  margin-left: auto;
  padding: 0 0.875rem;
  border: 1px solid var(--edge);
  border-radius: 999px;
  background-color: color-mix(in srgb, var(--paper) 85%, transparent);
  color: var(--ink);
  font: inherit;
  font-size: 0.9375rem;
  font-weight: 600;
  cursor: pointer;
}

.admin-menu-toggle:hover {
  border-color: var(--accent);
  color: var(--accent);
}

.admin-menu-toggle:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: 2px;
}

.admin-nav {
  display: none;
  flex: 1 0 100%;
  flex-direction: column;
  gap: 0.75rem;
  order: 3;
  min-width: 0;
  min-height: 0;
  max-height: calc(100dvh - 9.5rem);
  padding: 0.25rem 0.25rem 0.75rem;
  overflow-y: auto;
  overscroll-behavior: contain;
  -webkit-overflow-scrolling: touch;
}

.admin-nav.is-open {
  display: flex;
  flex: 1 1 auto;
}

.admin-nav__group {
  display: flex;
  flex: none;
  flex-direction: column;
  gap: 0.25rem;
  min-width: 0;
}

.admin-nav__group-label {
  padding: 0 0.5rem;
  color: var(--muted);
  font-size: 0.8125rem;
  font-weight: 600;
  letter-spacing: 0.04em;
}

.admin-nav__list {
  display: flex;
  flex-direction: column;
  gap: 0.125rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.admin-nav__link {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  min-height: 2.75rem;
  padding: 0 0.75rem;
  border-radius: 0.75rem;
  color: var(--muted);
  font-size: 0.9375rem;
  font-weight: 500;
  line-height: 1.3;
  text-decoration: none;
  transition:
    color var(--duration) ease,
    background-color var(--duration) ease;
}

.admin-nav__icon {
  flex: none;
  width: 1.125rem;
  height: 1.125rem;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.75;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.admin-nav__link:hover {
  background-color: color-mix(in srgb, var(--accent) 10%, transparent);
  color: var(--accent);
}

.admin-nav__link.is-active {
  background-color: color-mix(in srgb, var(--accent) 14%, transparent);
  color: var(--accent);
  font-weight: 600;
}

.admin-nav__link:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: -2px;
}

@media (min-width: 64rem) {
  .admin-header__inner {
    display: grid;
    grid-template-areas:
      'brand actions'
      'nav nav';
    grid-template-columns: minmax(0, 1fr) auto;
    align-items: center;
    gap: 0.375rem 1rem;
    padding-top: 0.625rem;
    padding-bottom: 0.5rem;
  }

  .admin-header.is-nav-open .admin-header__inner {
    height: auto;
  }

  .brand {
    grid-area: brand;
    justify-self: start;
  }

  .admin-header__actions {
    grid-area: actions;
    justify-self: end;
  }

  .admin-menu-toggle {
    display: none;
  }

  .admin-nav,
  .admin-nav.is-open {
    display: flex;
    grid-area: nav;
    flex: initial;
    flex-direction: row;
    flex-wrap: wrap;
    align-items: center;
    gap: 0.25rem 0.5rem;
    order: 0;
    max-height: none;
    min-height: 0;
    padding: 0;
    overflow: visible;
  }

  .admin-nav__group {
    flex: 0 1 auto;
    flex-direction: row;
    flex-wrap: wrap;
    align-items: center;
    gap: 0.125rem;
    max-width: 100%;
  }

  .admin-nav__group + .admin-nav__group {
    padding-left: 0.5rem;
    border-left: 1px solid color-mix(in srgb, var(--edge) 70%, transparent);
  }

  .admin-nav__group-label {
    position: absolute;
    width: 1px;
    height: 1px;
    padding: 0;
    overflow: hidden;
    clip: rect(0 0 0 0);
    white-space: nowrap;
  }

  .admin-nav__list {
    flex-direction: row;
    flex-wrap: wrap;
    align-items: center;
  }

  .admin-nav__link {
    gap: 0.3rem;
    padding: 0 0.5rem;
    border-radius: 999px;
    font-size: 0.875rem;
    white-space: nowrap;
  }

  .admin-nav__link:focus-visible {
    outline: 3px solid var(--accent);
    outline-offset: 2px;
  }

  .admin-nav__icon {
    width: 1rem;
    height: 1rem;
  }
}

@media (min-width: 64rem) and (max-width: 79.99rem) {
  .admin-header__inner {
    padding-left: 1rem;
    padding-right: 1rem;
  }

  .admin-nav,
  .admin-nav.is-open {
    gap: 0.25rem 0.375rem;
  }

  .admin-nav__group + .admin-nav__group {
    padding-left: 0.375rem;
  }

  .admin-nav__link {
    gap: 0.25rem;
    padding: 0 0.4rem;
    font-size: 0.8125rem;
  }

  .admin-nav__icon {
    width: 0.9375rem;
    height: 0.9375rem;
  }
}

.brand {
  display: inline-flex;
  flex: none;
  align-items: center;
  gap: 0.625rem;
  min-height: 2.75rem;
  border-radius: 0.75rem;
  color: var(--ink);
  text-decoration: none;
}

.brand:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: 3px;
}

.brand__text {
  display: flex;
  flex-direction: column;
  line-height: 1.25;
}

.brand__site {
  font-family: var(--title);
  font-size: 1rem;
  font-weight: 600;
  letter-spacing: 0.02em;
}

.brand__badge {
  color: var(--muted);
  font-size: 0.875rem;
}

.admin-header__actions {
  display: flex;
  flex: none;
  align-items: center;
  gap: 0.5rem;
  min-width: 0;
  max-width: 100%;
}

.admin-header__actions :deep(.theme-trigger) {
  flex: none;
  white-space: nowrap;
}

.user-chip {
  display: inline-flex;
  align-items: center;
  gap: 0.375rem;
  max-width: 12rem;
  min-height: 2.5rem;
  padding: 0 0.625rem;
  border-radius: 999px;
  color: var(--muted);
  font-size: 0.875rem;
}

.user-chip__name {
  overflow: hidden;
  color: var(--ink);
  font-size: 0.875rem;
  font-weight: 500;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.logout-button {
  min-height: 2.75rem;
  border-radius: 999px;
}

.logout-button :deep(.el-icon) {
  margin-right: 0.25rem;
}

.admin-banner {
  width: 100%;
  max-width: 78rem;
  margin: 1rem auto 0;
  padding: 0 clamp(1rem, 3vw, 2rem);
  box-sizing: border-box;
}

.admin-banner__inner {
  width: 100%;
}

.admin-main {
  flex: 1;
  width: 100%;
  max-width: 78rem;
  margin: 0 auto;
  padding: clamp(1.25rem, 3vw, 2.5rem) clamp(1rem, 3vw, 2rem) 3rem;
  box-sizing: border-box;
}

.admin-main:focus {
  outline: none;
}

@media (max-width: 47.99rem) {
  .user-chip {
    max-width: 8rem;
    padding: 0 0.375rem;
  }

  .logout-button {
    padding: 0 0.75rem;
  }
}

@media (max-width: 23.99rem) {
  .brand__site {
    display: none;
  }

  .user-chip__name {
    display: none;
  }
}
</style>
