<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import {
  CircleCheck,
  Document,
  Picture,
  Plus,
  Refresh,
  Setting,
  ChatDotRound,
  ArrowRight,
} from '@element-plus/icons-vue'

import { listAdminArticles, type AdminArticlePage } from '@/api/articles'
import { ApiError } from '@/api/http'
import ErrorNotice from '@/components/common/ErrorNotice.vue'
import { useI18n } from '@/i18n'
import { useAuthStore } from '@/stores/auth'

const { t, locale, formatDateTime, formatTime } = useI18n()
const auth = useAuthStore()

const verifying = ref(false)
const verifyFeedback = ref<string | null>(null)
const recent = ref<AdminArticlePage>()
const drafts = ref(0)
const failed = ref(false)
const today = computed(() =>
  new Intl.DateTimeFormat(locale.value, {
    month: 'long',
    day: 'numeric',
    weekday: 'long',
  }).format(new Date()),
)
const shortcuts = [
  { name: 'media', label: 'layout.nav.media', icon: Picture },
  { name: 'moments', label: 'layout.nav.moments', icon: ChatDotRound },
  { name: 'settings', label: 'layout.nav.settings', icon: Setting },
] as const

async function loadArticles() {
  const token = auth.token
  if (!token) return
  failed.value = false
  try {
    const [articles, pending] = await Promise.all([
      listAdminArticles({ page: 1, size: 6 }, token),
      listAdminArticles({ page: 1, size: 1, status: 'DRAFT' }, token),
    ])
    if (token !== auth.token) return
    recent.value = articles
    drafts.value = pending.total
  } catch {
    failed.value = true
  }
}

watch(
  () => auth.hasVerifiedSession,
  (verified) => {
    if (verified) void loadArticles()
  },
  { immediate: true },
)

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

    <template v-if="auth.hasVerifiedSession">
      <header class="coast">
        <p>{{ today }}</p>
        <h1>{{ t('dashboard.title') }}</h1>
        <RouterLink :to="{ name: 'article-new' }"
          ><el-icon><Plus /></el-icon>{{ t('dashboard.articles.create') }}</RouterLink
        >
      </header>
      <div class="columns">
        <section>
          <div class="heading">
            <h2>{{ t('desk.recent') }}</h2>
            <RouterLink :to="{ name: 'articles' }"
              >{{ t('layout.nav.articles') }} <el-icon><ArrowRight /></el-icon
            ></RouterLink>
          </div>
          <div v-if="failed" role="alert">
            {{ t('desk.error') }}
            <el-button @click="loadArticles">{{ t('common.retry') }}</el-button>
          </div>
          <p v-else-if="!recent" role="status">{{ t('common.loading') }}</p>
          <template v-else>
            <p v-if="!recent.items.length">{{ t('desk.empty') }}</p>
            <RouterLink
              v-for="item in recent.items"
              :key="item.id"
              class="entry"
              :to="{ name: 'article-edit', params: { id: item.id } }"
            >
              <el-icon><Document /></el-icon>
              <span class="manuscript">
                <strong>{{ item.title }}</strong>
                <small
                  ><template v-if="item.category">{{ item.category.name }} · </template
                  >{{ formatDateTime(item.updatedAt) }}</small
                >
              </span>
              <small :class="{ live: item.status === 'PUBLISHED' }">{{
                t(item.status === 'DRAFT' ? 'articles.status.draft' : 'articles.status.published')
              }}</small>
            </RouterLink>
            <footer>
              {{ t('layout.nav.articles') }} <b>{{ recent.total }}</b> ·
              {{ t('articles.status.draft') }} <b>{{ drafts }}</b>
            </footer>
          </template>
        </section>
        <aside>
          <section>
            <h2>{{ t('desk.quick') }}</h2>
            <RouterLink
              v-for="link in shortcuts"
              :key="link.name"
              :to="{ name: link.name }"
              class="entry"
            >
              <el-icon><component :is="link.icon" /></el-icon>{{ t(link.label) }}
              <el-icon class="arrow"><ArrowRight /></el-icon>
            </RouterLink>
          </section>
          <details>
            <summary>{{ t('dashboard.account.title') }} · {{ auth.username }}</summary>
            <el-tag class="verified-tag" effect="plain">
              <el-icon :size="14" aria-hidden="true">
                <CircleCheck />
              </el-icon>
              <span>{{ t('dashboard.account.verified') }}</span>
            </el-tag>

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
            <p class="detail-row">{{ t('dashboard.session.pointRevoke') }}</p>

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
              <p class="verify-feedback" role="status" aria-live="polite">
                {{ verifyFeedback ?? '' }}
              </p>
            </div>
          </details>
        </aside>
      </div>
    </template>
  </div>
</template>

<style scoped>
.coast {
  background:
    linear-gradient(90deg, #102e42dc, #17395380 32%, transparent 70%),
    url('../../../web/studio/hill.png') center 53% / cover;
  padding: clamp(1.6rem, 4vw, 3rem);
  border-radius: 16px;
  color: white;
  font-size: 0.9rem;
}
h1 {
  color: white;
  font:
    600 2.25rem/1.3 'Songti SC',
    'SimSun',
    serif;
  letter-spacing: 0.09em;
  margin: 0.4rem 0 1.5rem;
}
a,
.heading {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}
.coast a {
  background: white;
  color: #163b48;
  width: fit-content;
  font-weight: 600;
  padding: 0.65rem 1rem;
  border-radius: 8px;
}
.coast a:hover {
  background: #d9f4ef;
}
.columns {
  display: grid;
  grid-template-columns: minmax(0, 2fr) minmax(17rem, 1fr);
  gap: 1.5rem;
  margin-top: 1.5rem;
  align-items: start;
}
section,
details {
  background: var(--glass);
  border: 1px solid var(--edge);
  border-radius: 12px;
  padding: 1.35rem;
  font-size: 0.9rem;
}
h2 {
  font-size: 1.1rem;
}
.heading {
  justify-content: space-between;
}
.heading,
aside h2 {
  margin-bottom: 1rem;
}
.heading a,
.live,
.entry:hover {
  color: var(--accent);
}
.heading a:hover {
  text-decoration: underline;
}
.entry {
  padding: 1rem 0;
  border-top: 1px solid var(--edge);
  gap: 0.8rem;
  transition: color 0.18s;
}
.entry:last-child {
  padding-bottom: 0;
}
.entry > .el-icon:first-child {
  font-size: 1.2rem;
  color: var(--accent);
}
.manuscript {
  min-width: 0;
  flex: 1;
}
strong,
small {
  display: block;
}
strong {
  font-size: 1.02rem;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
small,
footer,
.arrow,
details {
  color: var(--muted);
  font-size: 0.82rem;
}
footer {
  border-top: 1px solid var(--edge);
  padding-top: 1rem;
  word-spacing: 0.3rem;
}
footer b {
  color: var(--ink);
}
.arrow {
  margin-left: auto;
}
details {
  margin-top: 1rem;
  padding: 1rem 1.35rem;
  overflow-wrap: anywhere;
}
summary {
  cursor: pointer;
}
.verified-tag,
.detail-row,
.account-actions {
  margin-top: 0.85rem;
}
dd {
  color: var(--ink);
}
.detail-hint {
  display: block;
  color: var(--muted);
}
@media (max-width: 50rem) {
  .columns {
    grid-template-columns: minmax(0, 1fr);
    gap: 1rem;
    margin-top: 1rem;
  }
  section {
    padding: 1rem;
  }
  .coast {
    background-position: 65% center;
  }
}
</style>
