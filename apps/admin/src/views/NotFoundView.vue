<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'

import BrandMark from '@/components/common/BrandMark.vue'
import ThemeMenu from '@/components/common/ThemeMenu.vue'
import { useI18n } from '@/i18n'
import { useAuthStore } from '@/stores/auth'

const { t } = useI18n()
const auth = useAuthStore()
const router = useRouter()

const targetName = computed<'dashboard' | 'login'>(() =>
  auth.hasVerifiedSession ? 'dashboard' : 'login',
)

function goBack(): void {
  void router.replace({ name: targetName.value })
}
</script>

<template>
  <div class="not-found-page">
    <a class="skip-link" href="#main-content">{{ t('common.skipToMain') }}</a>
    <header class="not-found-header">
      <div class="brand" role="group" :aria-label="t('app.name')">
        <BrandMark :size="34" />
        <span class="brand__text">
          <span class="brand__site">{{ t('app.siteName') }}</span>
          <span class="brand__badge">{{ t('app.shortName') }}</span>
        </span>
      </div>
      <ThemeMenu />
    </header>

    <main id="main-content" class="not-found-main" tabindex="-1">
      <section class="not-found-card glass-surface" aria-labelledby="not-found-title">
        <p class="not-found-code" aria-hidden="true">404</p>
        <h1 id="not-found-title" class="not-found-title">{{ t('notFound.title') }}</h1>
        <p class="not-found-description">{{ t('notFound.description') }}</p>
        <el-button type="primary" size="large" class="not-found-action" @click="goBack">
          {{ targetName === 'dashboard' ? t('notFound.backDashboard') : t('notFound.goLogin') }}
        </el-button>
      </section>
    </main>
  </div>
</template>

<style scoped>
.not-found-page {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
  min-height: 100dvh;
  padding: 0 clamp(1rem, 4vw, 2.5rem);
  background:
    radial-gradient(
      circle at 12% 6%,
      color-mix(in srgb, var(--accent) 16%, transparent),
      transparent 34rem
    ),
    radial-gradient(
      circle at 92% 96%,
      color-mix(in srgb, var(--accent) 10%, transparent),
      transparent 32rem
    ),
    var(--paper);
}

.not-found-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
  width: 100%;
  max-width: 72rem;
  margin: 0 auto;
  padding: 1.25rem 0;
}

.brand {
  display: inline-flex;
  align-items: center;
  gap: 0.625rem;
  color: var(--ink);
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

.not-found-main {
  display: flex;
  flex: 1;
  align-items: center;
  justify-content: center;
  width: 100%;
  padding: 1.5rem 0 3rem;
}

.not-found-main:focus {
  outline: none;
}

.not-found-card {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0.75rem;
  width: min(100%, 30rem);
  padding: clamp(1.75rem, 5vw, 2.75rem);
  box-sizing: border-box;
  text-align: center;
}

.not-found-code {
  color: var(--accent);
  font-family: var(--mono);
  font-size: 0.875rem;
  font-weight: 600;
  letter-spacing: 0.25em;
}

.not-found-title {
  font-size: clamp(1.5rem, 4vw, 2rem);
}

.not-found-description {
  color: var(--muted);
  font-size: 0.9375rem;
  line-height: 1.65;
}

.not-found-action {
  min-height: 2.75rem;
  margin-top: 0.75rem;
  padding: 0 1.5rem;
  border-radius: 999px;
}
</style>
