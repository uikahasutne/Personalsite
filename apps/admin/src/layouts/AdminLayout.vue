<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import { SwitchButton, UserFilled } from '@element-plus/icons-vue'

import BrandMark from '@/components/common/BrandMark.vue'
import ErrorNotice from '@/components/common/ErrorNotice.vue'
import ThemeMenu from '@/components/common/ThemeMenu.vue'
import { useI18n } from '@/i18n'
import { loginLocation } from '@/router/session'
import { useAuthStore } from '@/stores/auth'

const { t } = useI18n()
const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const isArticlesSection = computed(
  () =>
    route.name === 'articles' || route.name === 'article-new' || route.name === 'article-edit',
)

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
    <header class="admin-header">
      <div class="admin-header__inner">
        <RouterLink :to="{ name: 'dashboard' }" class="brand" :aria-label="t('app.name')">
          <BrandMark :size="34" />
          <span class="brand__text">
            <span class="brand__site">{{ t('app.siteName') }}</span>
            <span class="brand__badge">{{ t('app.shortName') }}</span>
          </span>
        </RouterLink>
        <nav class="admin-nav" :aria-label="t('layout.nav.label')">
          <RouterLink
            :to="{ name: 'dashboard' }"
            class="admin-nav__link"
            :class="{ 'is-active': route.name === 'dashboard' }"
            :aria-current="route.name === 'dashboard' ? 'page' : undefined"
          >
            {{ t('layout.nav.dashboard') }}
          </RouterLink>
          <RouterLink
            :to="{ name: 'articles' }"
            class="admin-nav__link"
            :class="{ 'is-active': isArticlesSection }"
            :aria-current="isArticlesSection ? 'page' : undefined"
          >
            {{ t('layout.nav.articles') }}
          </RouterLink>
          <RouterLink
            :to="{ name: 'taxonomy' }"
            class="admin-nav__link"
            :class="{ 'is-active': route.name === 'taxonomy' }"
            :aria-current="route.name === 'taxonomy' ? 'page' : undefined"
          >
            {{ t('layout.nav.taxonomy') }}
          </RouterLink>
          <RouterLink
            :to="{ name: 'media' }"
            class="admin-nav__link"
            :class="{ 'is-active': route.name === 'media' }"
            :aria-current="route.name === 'media' ? 'page' : undefined"
          >
            {{ t('layout.nav.media') }}
          </RouterLink>
          <RouterLink
            :to="{ name: 'settings' }"
            class="admin-nav__link"
            :class="{ 'is-active': route.name === 'settings' }"
            :aria-current="route.name === 'settings' ? 'page' : undefined"
          >
            {{ t('layout.nav.settings') }}
          </RouterLink>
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

.admin-nav {
  display: flex;
  flex: 1 0 100%;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.25rem;
  order: 3;
  min-width: 0;
}

.admin-nav__link {
  display: inline-flex;
  align-items: center;
  min-height: 2.75rem;
  padding: 0 0.875rem;
  border-radius: 999px;
  color: var(--muted);
  font-size: 0.9375rem;
  font-weight: 500;
  text-decoration: none;
  transition:
    color var(--duration) ease,
    background-color var(--duration) ease;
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
  outline: 3px solid var(--accent);
  outline-offset: 2px;
}

@media (min-width: 64rem) {
  .admin-header__inner {
    flex-wrap: nowrap;
    gap: 1rem;
  }

  .admin-nav {
    flex: 0 1 auto;
    order: 0;
    margin-left: 0.5rem;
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
  align-items: center;
  gap: 0.5rem;
  min-width: 0;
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
