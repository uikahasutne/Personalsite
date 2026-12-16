<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  ChatDotRound,
  CircleCheck,
  Collection,
  Document,
  Headset,
  Picture,
  Plus,
  Refresh,
  Setting,
  Suitcase,
  Trophy,
  User,
} from '@element-plus/icons-vue'

import { ApiError } from '@/api/http'
import ErrorNotice from '@/components/common/ErrorNotice.vue'
import { useI18n } from '@/i18n'
import { useAuthStore } from '@/stores/auth'

const { t, formatDateTime, formatTime } = useI18n()
const auth = useAuthStore()
const router = useRouter()

const verifying = ref(false)
const verifyFeedback = ref<string | null>(null)

function openArticles(): void {
  void router.push({ name: 'articles' })
}

function openNewArticle(): void {
  void router.push({ name: 'article-new' })
}

function openMedia(): void {
  void router.push({ name: 'media' })
}

function openSettings(): void {
  void router.push({ name: 'settings' })
}

const FEATURE_SHORTCUTS = [
  { name: 'moments', labelKey: 'layout.nav.moments', icon: ChatDotRound },
  { name: 'music', labelKey: 'layout.nav.music', icon: Headset },
  { name: 'games', labelKey: 'layout.nav.games', icon: Trophy },
  { name: 'albums', labelKey: 'layout.nav.albums', icon: Collection },
  { name: 'photos', labelKey: 'layout.nav.photos', icon: Picture },
  { name: 'projects', labelKey: 'layout.nav.projects', icon: Suitcase },
  { name: 'profile', labelKey: 'layout.nav.profile', icon: User },
] as const

function openFeature(name: (typeof FEATURE_SHORTCUTS)[number]['name']): void {
  void router.push({ name })
}

const roleLabel = computed(() => {
  if (auth.role === 'ADMIN') return t('dashboard.account.roleAdmin')
  return t('dashboard.account.roleUnknown')
})

const expiresText = computed(() => formatDateTime(auth.expiresAt))
const signedInText = computed(() => formatDateTime(auth.signedInAt))

async function verifyIdentity(): Promise<void> {
  if (verifying.value) return
  verifying.value = true
  verifyFeedback.value = null
  try {
    await auth.loadMe()
    verifyFeedback.value = t('dashboard.verifySuccess', { time: formatTime(auth.verifiedAt) })
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return
    // 其他错误已写入 auth.sessionError，由 ErrorNotice 展示并支持重试
  } finally {
    verifying.value = false
  }
}
</script>

<template>
  <div class="dashboard">
    <header class="page-head">
      <p class="page-eyebrow">{{ t('app.shortName') }}</p>
      <h1 class="page-title">{{ t('dashboard.title') }}</h1>
      <p class="page-subtitle">{{ t('dashboard.subtitle') }}</p>
    </header>

    <ErrorNotice
      v-if="!auth.hasVerifiedSession && auth.sessionError"
      variant="panel"
      :error="auth.sessionError"
      :title="t('dashboard.verifyError.title')"
      :description="t('dashboard.verifyError.description')"
      show-retry
      :retrying="verifying"
      :retry-label="t('dashboard.refresh')"
      @retry="verifyIdentity"
    />

    <ErrorNotice
      v-else-if="auth.hasVerifiedSession && auth.sessionError"
      :error="auth.sessionError"
      :title="t('dashboard.refreshError.title')"
      :description="t('dashboard.refreshError.description')"
      show-retry
      :retrying="verifying"
      :retry-label="t('dashboard.refresh')"
      @retry="verifyIdentity"
    />

    <div v-if="auth.hasVerifiedSession" class="workbench-grid">
      <el-card class="glass-card account-card" shadow="never">
        <div class="card-head">
          <div class="card-heading">
            <h2 class="card-title">{{ t('dashboard.account.title') }}</h2>
            <p class="card-subtitle">{{ t('dashboard.account.description') }}</p>
          </div>
          <el-tag class="verified-tag" effect="plain">
            <el-icon :size="14" aria-hidden="true">
              <CircleCheck />
            </el-icon>
            <span>{{ t('dashboard.account.verified') }}</span>
          </el-tag>
        </div>

        <dl class="detail-list">
          <div class="detail-row">
            <dt>{{ t('dashboard.account.username') }}</dt>
            <dd class="detail-strong">{{ auth.username }}</dd>
          </div>
          <div class="detail-row">
            <dt>{{ t('dashboard.account.role') }}</dt>
            <dd>{{ roleLabel }}</dd>
          </div>
          <div class="detail-row">
            <dt>{{ t('dashboard.account.expiresAt') }}</dt>
            <dd>
              <span class="detail-time">{{ expiresText }}</span>
              <span class="detail-hint">{{ t('dashboard.account.expiresHint') }}</span>
            </dd>
          </div>
          <div class="detail-row">
            <dt>{{ t('dashboard.account.signedInAt') }}</dt>
            <dd class="detail-time">{{ signedInText }}</dd>
          </div>
          <div class="detail-row">
            <dt>{{ t('dashboard.account.tokenStorage') }}</dt>
            <dd>{{ t('dashboard.account.tokenStorageValue') }}</dd>
          </div>
        </dl>

        <div class="account-actions">
          <el-button
            type="primary"
            :loading="verifying"
            :disabled="verifying"
            :aria-busy="verifying"
            @click="verifyIdentity"
          >
            <el-icon v-if="!verifying" aria-hidden="true">
              <Refresh />
            </el-icon>
            <span>{{ verifying ? t('dashboard.refreshing') : t('dashboard.refresh') }}</span>
          </el-button>
          <p class="verify-feedback" role="status" aria-live="polite">{{ verifyFeedback ?? '' }}</p>
        </div>
      </el-card>

      <aside class="workbench-side">
        <el-card class="glass-card articles-card" shadow="never">
          <h2 class="card-title">{{ t('dashboard.articles.title') }}</h2>
          <p class="card-subtitle">{{ t('dashboard.articles.description') }}</p>
          <div class="articles-actions">
            <el-button type="primary" class="articles-action" @click="openArticles">
              <el-icon aria-hidden="true">
                <Document />
              </el-icon>
              <span>{{ t('dashboard.articles.manage') }}</span>
            </el-button>
            <el-button class="articles-action" @click="openNewArticle">
              <el-icon aria-hidden="true">
                <Plus />
              </el-icon>
              <span>{{ t('dashboard.articles.create') }}</span>
            </el-button>
          </div>
        </el-card>

        <el-card class="glass-card features-card" shadow="never">
          <h2 class="card-title">{{ t('dashboard.modules.title') }}</h2>
          <p class="card-subtitle">{{ t('dashboard.modules.description') }}</p>
          <ul class="feature-shortcuts">
            <li v-for="item in FEATURE_SHORTCUTS" :key="item.name">
              <el-button class="feature-shortcut" @click="openFeature(item.name)">
                <el-icon aria-hidden="true">
                  <component :is="item.icon" />
                </el-icon>
                <span>{{ t(item.labelKey) }}</span>
              </el-button>
            </li>
          </ul>
        </el-card>

        <el-card class="glass-card media-card" shadow="never">
          <h2 class="card-title">{{ t('dashboard.media.title') }}</h2>
          <p class="card-subtitle">{{ t('dashboard.media.description') }}</p>
          <div class="articles-actions">
            <el-button type="primary" class="articles-action" @click="openMedia">
              <el-icon aria-hidden="true">
                <Picture />
              </el-icon>
              <span>{{ t('dashboard.media.manage') }}</span>
            </el-button>
          </div>
        </el-card>

        <el-card class="glass-card settings-card" shadow="never">
          <h2 class="card-title">{{ t('dashboard.settings.title') }}</h2>
          <p class="card-subtitle">{{ t('dashboard.settings.description') }}</p>
          <div class="articles-actions">
            <el-button type="primary" class="articles-action" @click="openSettings">
              <el-icon aria-hidden="true">
                <Setting />
              </el-icon>
              <span>{{ t('dashboard.settings.manage') }}</span>
            </el-button>
          </div>
        </el-card>

        <el-card class="glass-card" shadow="never">
          <h2 class="card-title">{{ t('dashboard.session.title') }}</h2>
          <p class="card-subtitle">{{ t('dashboard.session.description') }}</p>
          <ul class="session-points">
            <li>
              <el-icon :size="16" aria-hidden="true">
                <CircleCheck />
              </el-icon>
              <span>{{ t('dashboard.session.pointMemory') }}</span>
            </li>
            <li>
              <el-icon :size="16" aria-hidden="true">
                <CircleCheck />
              </el-icon>
              <span>{{ t('dashboard.session.pointRevoke') }}</span>
            </li>
          </ul>
        </el-card>

        <el-card class="glass-card" shadow="never">
          <h2 class="card-title">{{ t('dashboard.upcoming.title') }}</h2>
          <p class="card-subtitle">{{ t('dashboard.upcoming.description') }}</p>
        </el-card>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.dashboard {
  display: flex;
  flex-direction: column;
  gap: clamp(1.25rem, 2.5vw, 1.75rem);
}

.page-head {
  display: flex;
  flex-direction: column;
  gap: 0.4rem;
}

.page-eyebrow {
  color: var(--accent);
  font-size: 0.875rem;
  font-weight: 600;
  letter-spacing: 0.1em;
}

.page-title {
  font-size: clamp(1.75rem, 4vw, 2.25rem);
  letter-spacing: 0.01em;
}

.page-subtitle {
  color: var(--muted);
  font-size: 0.9375rem;
  line-height: 1.65;
}

.workbench-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: clamp(1rem, 2.5vw, 1.5rem);
  align-items: start;
}

.workbench-side {
  display: flex;
  flex-direction: column;
  gap: clamp(1rem, 2.5vw, 1.5rem);
  min-width: 0;
}

@media (min-width: 64rem) {
  .workbench-grid {
    grid-template-columns: minmax(0, 1.55fr) minmax(0, 1fr);
  }
}

.card-head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: 0.75rem 1rem;
}

.card-heading {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  min-width: 0;
}

.card-title {
  font-size: 1.25rem;
  line-height: 1.35;
}

.card-subtitle {
  margin-top: 0.5rem;
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.65;
}

.card-heading .card-subtitle {
  margin-top: 0;
}

.verified-tag {
  display: inline-flex;
  flex: none;
  align-items: center;
  gap: 0.35rem;
  height: auto;
  padding: 0.3rem 0.625rem;
  border-radius: 999px;
  --el-tag-bg-color: color-mix(in srgb, var(--accent) 12%, transparent);
  --el-tag-border-color: color-mix(in srgb, var(--accent) 36%, transparent);
  --el-tag-text-color: var(--accent);
  font-size: 0.875rem;
  font-weight: 600;
  line-height: 1.4;
}

.detail-list {
  margin: 1.25rem 0 0;
  padding: 0;
}

.detail-row {
  display: grid;
  grid-template-columns: minmax(6.5rem, 9rem) minmax(0, 1fr);
  gap: 0.25rem 1rem;
  align-items: baseline;
  padding: 0.875rem 0;
  border-bottom: 1px dashed color-mix(in srgb, var(--edge) 72%, transparent);
}

.detail-row:last-child {
  padding-bottom: 0;
  border-bottom: none;
}

.detail-row dt {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.6;
}

.detail-row dd {
  display: flex;
  flex-direction: column;
  gap: 0.15rem;
  min-width: 0;
  margin: 0;
  color: var(--ink);
  font-size: 0.9375rem;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.detail-strong {
  font-weight: 600;
}

.detail-time {
  font-variant-numeric: tabular-nums;
}

.detail-hint {
  color: var(--muted);
  font-size: 0.875rem;
}

.account-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.75rem 1rem;
  margin-top: 1.5rem;
  padding-top: 1.25rem;
  border-top: 1px solid color-mix(in srgb, var(--edge) 55%, transparent);
}

.account-actions :deep(.el-button) {
  min-height: 2.75rem;
  padding: 0 1.25rem;
  border-radius: 999px;
}

.account-actions :deep(.el-icon) {
  margin-right: 0.35rem;
}

.verify-feedback {
  flex: 1 1 12rem;
  min-width: 0;
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.5;
}

.articles-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.625rem;
  margin-top: 1rem;
}

.articles-action {
  min-height: 2.75rem;
  border-radius: 999px;
}

.articles-action :deep(.el-icon) {
  margin-right: 0.35rem;
}

.session-points {
  display: flex;
  flex-direction: column;
  gap: 0.6rem;
  margin: 1rem 0 0;
  padding: 0;
  list-style: none;
}

.session-points li {
  display: flex;
  align-items: flex-start;
  gap: 0.5rem;
  color: var(--ink);
  font-size: 0.9375rem;
  line-height: 1.6;
}

.session-points .el-icon {
  flex: none;
  margin-top: 0.2rem;
  color: var(--accent);
}

@media (max-width: 29.99rem) {
  .detail-row {
    grid-template-columns: minmax(0, 1fr);
    gap: 0.125rem;
    padding: 0.75rem 0;
  }
}
.feature-shortcuts {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(8.5rem, 1fr));
  gap: 0.5rem;
  margin: 1rem 0 0;
  padding: 0;
  list-style: none;
}

.feature-shortcut {
  width: 100%;
  min-height: 2.75rem;
  margin-left: 0;
  border-radius: 999px;
}

.feature-shortcut :deep(.el-icon) {
  margin-right: 0.35rem;
}
</style>
