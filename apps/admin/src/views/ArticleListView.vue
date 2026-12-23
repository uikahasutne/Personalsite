<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter, type LocationQuery } from 'vue-router'
import { CircleCheck, Delete, EditPen, Loading, Plus, Refresh, Search, View } from '@element-plus/icons-vue'

import {
  deleteAdminArticle,
  isArticleStatus,
  listAdminArticles,
  type AdminArticlePage,
  type AdminArticleSummary,
  type ArticleStatus,
} from '@/api/articles'
import { ApiError } from '@/api/http'
import ArticleHistory from '@/components/articles/ArticleHistory.vue'
import ArticleStatusTag from '@/components/articles/ArticleStatusTag.vue'
import ErrorNotice from '@/components/common/ErrorNotice.vue'
import ActionConfirmDialog from '@/components/taxonomy/ActionConfirmDialog.vue'
import { classifyArticleDeleteError } from '@/components/taxonomy/errors'
import { useI18n } from '@/i18n'
import { useTaxonomyI18n } from '@/i18n/taxonomy'
import { useAuthStore } from '@/stores/auth'
import { publicArticleUrl } from '@/utils/public-site'

type StatusFilter = '' | ArticleStatus

interface AppliedFilters {
  page: number
  q: string
  status: StatusFilter
}

const PAGE_SIZE = 10

const { t, formatDateTime } = useI18n()
const { tt } = useTaxonomyI18n()
const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const headingRef = ref<HTMLElement | null>(null)
const loading = ref(false)
const loadedOnce = ref(false)
const loadError = ref<unknown>(null)
const pageData = ref<AdminArticlePage | null>(null)
const page = ref(1)
const q = ref('')
const section = computed(() => route.query.contentType === 'NOTE' ? 'NOTE' : route.query.contentType === 'ARTICLE' ? 'ARTICLE' : undefined)
const status = ref<StatusFilter>('')
const filterForm = reactive<{ q: string; status: StatusFilter }>({ q: '', status: '' })
let requestSeq = 0

const items = computed(() => pageData.value?.items ?? [])
const total = computed(() => pageData.value?.total ?? 0)
const pageSize = computed(() => pageData.value?.size ?? PAGE_SIZE)
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))
const pageOutOfRange = computed(
  () => loadedOnce.value && page.value > 1 && page.value > totalPages.value,
)
const hasActiveFilters = computed(() => q.value !== '' || status.value !== '')
const hasFilterInput = computed(
  () => filterForm.q.trim() !== '' || filterForm.status !== '' || hasActiveFilters.value,
)

const pageNumbers = computed<number[]>(() => {
  const pages = totalPages.value
  if (pages <= 7) return Array.from({ length: pages }, (_, index) => index + 1)
  const current = Math.min(page.value, pages)
  const start = Math.max(1, Math.min(current - 2, pages - 4))
  const numbers: number[] = []
  for (let offset = 0; offset < 5; offset += 1) numbers.push(start + offset)
  return numbers
})

function parseQuery(raw: LocationQuery): AppliedFilters {
  const pageRaw = Array.isArray(raw.page) ? raw.page[0] : raw.page
  const pageValue = typeof pageRaw === 'string' && /^\d+$/.test(pageRaw) ? Number(pageRaw) : 1
  const safePage = Number.isSafeInteger(pageValue) && pageValue >= 1 ? pageValue : 1

  const qRaw = Array.isArray(raw.q) ? raw.q[0] : raw.q
  const safeQ = typeof qRaw === 'string' ? qRaw.trim().slice(0, 100) : ''

  const statusRaw = Array.isArray(raw.status) ? raw.status[0] : raw.status
  const safeStatus: StatusFilter = isArticleStatus(statusRaw) ? statusRaw : ''

  return { page: safePage, q: safeQ, status: safeStatus }
}

function buildQuery(next: AppliedFilters): Record<string, string> {
  const query: Record<string, string> = {}
  if (section.value) query.contentType = section.value
  if (next.q) query.q = next.q
  if (next.status) query.status = next.status
  if (next.page > 1) query.page = String(next.page)
  return query
}

function normalizeQuery(raw: LocationQuery): string {
  const pairs: Array<[string, string]> = []
  for (const key of ['q', 'status', 'page', 'contentType']) {
    const value = raw[key]
    const single = Array.isArray(value) ? value[0] : value
    if (typeof single === 'string' && single !== '') pairs.push([key, single])
  }
  return JSON.stringify(pairs)
}

function applyAppliedState(): void {
  const parsed = parseQuery(route.query)
  page.value = parsed.page
  q.value = parsed.q
  status.value = parsed.status
  filterForm.q = parsed.q
  filterForm.status = parsed.status
}

async function load(): Promise<void> {
  const token = auth.token
  if (!token) return
  const seq = ++requestSeq
  loading.value = true
  loadError.value = null
  try {
    const result = await listAdminArticles(
      {
        page: page.value,
        size: PAGE_SIZE,
        q: q.value || undefined,
        contentType: section.value,
        status: status.value || undefined,
      },
      token,
    )
    if (seq !== requestSeq) return
    pageData.value = result
    loadedOnce.value = true
  } catch (error) {
    if (seq !== requestSeq) return
    if (error instanceof ApiError && error.status === 401) return
    loadError.value = error
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

watch(
  () => (route.name === 'articles' ? JSON.stringify(buildQuery(parseQuery(route.query))) : null),
  (key) => {
    if (key === null) return
    applyAppliedState()
    void load()
  },
  { immediate: true },
)

async function navigateTo(next: AppliedFilters): Promise<void> {
  const query = buildQuery(next)
  if (normalizeQuery(route.query) === normalizeQuery(query)) {
    applyAppliedState()
    await load()
    return
  }
  await router.replace({ name: 'articles', query })
}

function submitFilters(): void {
  void navigateTo({ page: 1, q: filterForm.q.trim().slice(0, 100), status: filterForm.status })
}

function handleKeywordClear(): void {
  filterForm.q = ''
  submitFilters()
}

function resetFilters(): void {
  filterForm.q = ''
  filterForm.status = ''
  void navigateTo({ page: 1, q: '', status: '' })
}

function changePage(target: number): void {
  if (loading.value || target < 1 || target > totalPages.value || target === page.value) return
  window.scrollTo({ top: 0 })
  void navigateTo({ page: target, q: q.value, status: status.value })
}

function openEditor(id: string): void {
  void router.push({ name: 'article-edit', params: { id } })
}

function openNewArticle(): void {
  void router.push({ name: 'article-new', query: { contentType: section.value } })
}

function handleRetry(): void {
  void load()
}

/* -------------------------------------------------------------------------------------------- *
 * Draft deletion (T07C/T07CA). Only drafts can be deleted; published articles are refused locally
 * with the same contract error the server returns (409 ARTICLE_PUBLISHED) and the UI tells the
 * editor to withdraw the article first. The target is always shown in a confirmation dialog before
 * deleting. On failure the dialog stays open so the user can retry.
 * -------------------------------------------------------------------------------------------- */

const pendingDelete = ref<AdminArticleSummary | null>(null)
const deleting = ref(false)
const deleteFailure = ref<{ kind: ReturnType<typeof classifyArticleDeleteError>; code: string; requestId: string | null } | null>(null)
const deleteSuccess = ref('')
const deletePublishedNotice = ref<AdminArticleSummary | null>(null)
let deleteSeq = 0

const deleteDialogVisible = computed({
  get: () => pendingDelete.value !== null,
  set: (value: boolean) => {
    if (!value && !deleting.value) closeDeleteDialog()
  },
})

const deleteErrorMessage = computed(() => {
  const failure = deleteFailure.value
  if (!failure) return null
  switch (failure.kind) {
    case 'published':
      return tt('articleDelete.error.published')
    case 'notFound':
      return tt('articleDelete.error.notFound')
    case 'network':
      return tt('taxonomy.error.network')
    case 'timeout':
      return tt('taxonomy.error.timeout')
    case 'server':
      return tt('taxonomy.error.server')
    case 'unauthorized':
      return tt('taxonomy.error.unauthorized')
    default:
      return tt('articleDelete.error.other')
  }
})

const deleteErrorMeta = computed(() => {
  const failure = deleteFailure.value
  if (!failure) return null
  return { code: failure.code, requestId: failure.requestId }
})

function requestDelete(article: AdminArticleSummary): void {
  if (deleting.value) return
  deleteSuccess.value = ''
  deleteFailure.value = null
  deletePublishedNotice.value = null
  if (article.status === 'PUBLISHED') {
    deletePublishedNotice.value = article
    return
  }
  pendingDelete.value = article
}

function closeDeleteDialog(): void {
  if (deleting.value) return
  deleteFailure.value = null
  pendingDelete.value = null
}

function failureFrom(error: unknown): { kind: ReturnType<typeof classifyArticleDeleteError>; code: string; requestId: string | null } {
  const api = error as { code?: unknown; requestId?: unknown } | null
  return {
    kind: classifyArticleDeleteError(error),
    code: typeof api?.code === 'string' ? api.code : 'UNKNOWN',
    requestId: typeof api?.requestId === 'string' ? api.requestId : null,
  }
}

async function performDelete(): Promise<void> {
  const article = pendingDelete.value
  const token = auth.token
  if (!article || !token || deleting.value) return
  const seq = ++deleteSeq
  deleting.value = true
  deleteFailure.value = null
  try {
    await deleteAdminArticle(article.id, token)
    if (seq !== deleteSeq) return
    pendingDelete.value = null
    deleteSuccess.value = tt('articleDelete.success', { title: article.title })
    if (items.value.length === 1 && page.value > 1) {
      await navigateTo({ page: page.value - 1, q: q.value, status: status.value })
    } else {
      await load()
    }
  } catch (error) {
    if (seq !== deleteSeq) return
    const failure = failureFrom(error)
    if (failure.kind === 'unauthorized') {
      deleting.value = false
      return
    }
    // Any failure (including 404/405/409) keeps the dialog, object and data on screen for retry.
    deleteFailure.value = failure
  } finally {
    if (seq === deleteSeq) deleting.value = false
  }
}

function dismissPublishedNotice(): void {
  deletePublishedNotice.value = null
}

function goWithdraw(article: AdminArticleSummary): void {
  deletePublishedNotice.value = null
  openEditor(article.id)
}

onMounted(() => {
  void nextTick(() => {
    headingRef.value?.focus({ preventScroll: true })
  })
})
</script>

<template>
  <div class="articles-page">
    <header class="page-head">
      <div class="page-head__top">
        <div>
          <p class="page-eyebrow">{{ t('articles.list.eyebrow') }}</p>
          <h1 ref="headingRef" class="page-title" tabindex="-1">{{ t('articles.list.title') }}</h1>
        </div>
        <ArticleHistory />
        <el-button type="primary" class="create-button" @click="openNewArticle">
          <el-icon aria-hidden="true">
            <Plus />
          </el-icon>
          <span>{{ t('articles.list.create') }}</span>
        </el-button>
      </div>
      <p class="page-subtitle">{{ t('articles.list.subtitle') }}</p>
    </header>

    <el-radio-group
      :model-value="section || 'ALL'"
      :aria-label="t('section.label')"
      @change="value => router.replace({name:'articles',query:{...route.query,page:undefined,contentType:value==='ALL'?undefined:String(value)}})"
    >
      <el-radio-button value="ALL">{{ t('section.all') }}</el-radio-button>
      <el-radio-button value="ARTICLE">{{ t('section.article') }}</el-radio-button>
      <el-radio-button value="NOTE">{{ t('section.note') }}</el-radio-button>
    </el-radio-group>
    <el-card class="glass-card filter-card" shadow="never">
      <form
        class="filter-form"
        role="search"
        :aria-label="t('articles.list.filters.label')"
        @submit.prevent="submitFilters"
      >
        <div class="filter-field filter-field--status">
          <label class="filter-label" for="article-filter-status">
            {{ t('articles.list.filters.statusLabel') }}
          </label>
          <el-select
            id="article-filter-status"
            v-model="filterForm.status"
            class="filter-control"
            size="large"
            :placeholder="t('articles.list.filters.statusAll')"
            :aria-label="t('articles.list.filters.statusLabel')"
            @change="submitFilters"
          >
            <el-option :label="t('articles.list.filters.statusAll')" value="" />
            <el-option :label="t('articles.status.draft')" value="DRAFT" />
            <el-option :label="t('articles.status.published')" value="PUBLISHED" />
            <el-option :label="t('articles.status.private')" value="PRIVATE" />
          </el-select>
        </div>
        <div class="filter-field filter-field--keyword">
          <label class="filter-label" for="article-filter-q">
            {{ t('articles.list.filters.keywordLabel') }}
          </label>
          <el-input
            id="article-filter-q"
            v-model="filterForm.q"
            class="filter-control"
            name="q"
            size="large"
            maxlength="100"
            clearable
            autocomplete="off"
            :prefix-icon="Search"
            :placeholder="t('articles.list.filters.keywordPlaceholder')"
            @keydown.enter.prevent="submitFilters"
            @clear="handleKeywordClear"
          />
        </div>
        <div class="filter-actions">
          <el-button type="primary" native-type="submit" class="filter-action">
            <el-icon aria-hidden="true">
              <Search />
            </el-icon>
            <span>{{ t('articles.list.filters.search') }}</span>
          </el-button>
          <el-button class="filter-action" :disabled="!hasFilterInput" @click="resetFilters">
            <el-icon aria-hidden="true">
              <Refresh />
            </el-icon>
            <span>{{ t('articles.list.filters.reset') }}</span>
          </el-button>
        </div>
      </form>
    </el-card>

    <ErrorNotice
      v-if="loadError"
      variant="panel"
      :error="loadError"
      :title="t('articles.list.error.title')"
      :description="t('articles.list.error.description')"
      show-retry
      :retrying="loading"
      :retry-label="t('common.retry')"
      @retry="handleRetry"
    />

    <div
      v-else-if="!loadedOnce && loading"
      class="state-panel glass-surface"
      role="status"
      aria-live="polite"
    >
      <el-icon class="spin" :size="22" aria-hidden="true">
        <Loading />
      </el-icon>
      <p class="state-title">{{ t('articles.list.loading') }}</p>
    </div>

    <template v-else-if="pageData">
      <div class="list-summary">
        <p class="list-count" role="status" aria-live="polite">
          {{ t('articles.list.resultSummary', { total }) }}
        </p>
        <p v-if="loading" class="list-refreshing" role="status" aria-live="polite">
          <el-icon class="spin" :size="16" aria-hidden="true">
            <Loading />
          </el-icon>
          <span>{{ t('articles.list.refreshing') }}</span>
        </p>
      </div>

      <p v-if="deleteSuccess" class="status-banner status-banner--success" role="status">
        <el-icon :size="18" aria-hidden="true">
          <CircleCheck />
        </el-icon>
        <span>{{ deleteSuccess }}</span>
      </p>

      <div v-if="deletePublishedNotice" class="inline-notice" role="alert">
        <p class="inline-notice__title">
          {{ tt('articleDelete.error.published') }}
        </p>
        <p class="inline-notice__item">{{ deletePublishedNotice.title }}</p>
        <p class="inline-notice__hint">{{ tt('articleDelete.publishedHint') }}</p>
        <div class="inline-notice__actions">
          <el-button
            type="primary"
            size="small"
            class="inline-notice__button"
            @click="goWithdraw(deletePublishedNotice)"
          >
            {{ t('articles.list.actions.edit') }}
          </el-button>
          <el-button size="small" class="inline-notice__button" @click="dismissPublishedNotice">
            {{ tt('taxonomy.error.close') }}
          </el-button>
        </div>
      </div>

      <div v-if="items.length === 0" class="state-panel glass-surface" role="status">
        <template v-if="pageOutOfRange">
          <h2 class="state-title">{{ t('articles.list.outOfRange.title') }}</h2>
          <p class="state-description">{{ t('articles.list.outOfRange.description') }}</p>
          <el-button type="primary" class="state-action" @click="changePage(1)">
            {{ t('articles.list.outOfRange.action') }}
          </el-button>
        </template>
        <template v-else-if="hasActiveFilters">
          <h2 class="state-title">{{ t('articles.list.emptyFiltered.title') }}</h2>
          <p class="state-description">{{ t('articles.list.emptyFiltered.description') }}</p>
          <el-button type="primary" class="state-action" @click="resetFilters">
            {{ t('articles.list.emptyFiltered.action') }}
          </el-button>
        </template>
        <template v-else>
          <h2 class="state-title">{{ t('articles.list.empty.title') }}</h2>
          <p class="state-description">{{ t('articles.list.empty.description') }}</p>
          <el-button type="primary" class="state-action" @click="openNewArticle">
            <el-icon aria-hidden="true">
              <Plus />
            </el-icon>
            <span>{{ t('articles.list.empty.action') }}</span>
          </el-button>
        </template>
      </div>

      <template v-else>
        <ul class="article-list" :class="{ 'is-refreshing': loading }" :aria-busy="loading">
          <li v-for="article in items" :key="article.id" class="article-item glass-surface">
            <div class="article-item__head">
              <div class="article-item__title-row">
                <RouterLink
                  class="article-item__title"
                  :to="{ name: 'article-edit', params: { id: article.id } }"
                >
                  {{ article.title }}
                </RouterLink>
                <el-tag effect="plain">{{ t(article.contentType==='NOTE'?'section.note':'section.article') }}</el-tag>
                <ArticleStatusTag :status="article.status" />
              </div>
              <p class="article-item__excerpt">{{ article.excerpt || '—' }}</p>
            </div>

            <dl class="article-item__meta">
              <div class="meta-cell meta-cell--slug">
                <dt>{{ t('articles.list.item.slug') }}</dt>
                <dd class="mono">{{ article.slug }}</dd>
              </div>
              <div class="meta-cell">
                <dt>{{ t('articles.list.item.category') }}</dt>
                <dd>{{ article.category?.name ?? t('articles.list.item.uncategorized') }}</dd>
              </div>
              <div class="meta-cell meta-cell--tags">
                <dt>{{ t('articles.list.item.tags') }}</dt>
                <dd>
                  <ul v-if="article.tags.length > 0" class="tag-list">
                    <li v-for="tag in article.tags" :key="tag.id">
                      <el-tag class="term-tag" effect="plain">{{ tag.name }}</el-tag>
                    </li>
                  </ul>
                  <span v-else class="meta-empty">{{ t('articles.list.item.noTags') }}</span>
                </dd>
              </div>
              <div class="meta-cell">
                <dt>{{ t('articles.list.item.updatedAt') }}</dt>
                <dd class="numeric">{{ formatDateTime(article.updatedAt) }}</dd>
              </div>
              <div class="meta-cell">
                <dt>{{ t('articles.list.item.publishedAt') }}</dt>
                <dd class="numeric">
                  {{
                    article.publishedAt
                      ? formatDateTime(article.publishedAt)
                      : t('articles.list.item.unpublished')
                  }}
                </dd>
              </div>
              <div class="meta-cell">
                <dt>{{ t('articles.list.item.viewCount') }}</dt>
                <dd class="numeric">{{ article.viewCount }}</dd>
              </div>
            </dl>

            <div class="article-item__actions">
              <el-button
                type="primary"
                plain
                class="item-action"
                :aria-label="t('articles.list.actions.editAria', { title: article.title })"
                @click="openEditor(article.id)"
              >
                <el-icon aria-hidden="true">
                  <EditPen />
                </el-icon>
                <span>{{ t('articles.list.actions.edit') }}</span>
              </el-button>
              <a
                v-if="article.status === 'PUBLISHED'"
                class="public-link item-action"
                :href="publicArticleUrl(article.slug, article.contentType)"
                target="_blank"
                rel="noopener noreferrer"
                :aria-label="t('articles.list.actions.viewPublicAria', { title: article.title })"
              >
                <el-icon aria-hidden="true">
                  <View />
                </el-icon>
                <span>{{ t('articles.list.actions.viewPublic') }}</span>
              </a>
              <RouterLink
                v-if="article.status === 'PRIVATE'"
                class="public-link item-action"
                :to="{ name: 'article-edit', params: { id: article.id }, query: { preview: '1' } }"
                :aria-label="t('articles.editor.previewPrivateAria', { title: article.title })"
              >
                <el-icon aria-hidden="true"><View /></el-icon>
                <span>{{ t('articles.editor.previewPrivate') }}</span>
              </RouterLink>
              <el-button
                v-if="article.status !== 'PRIVATE'"
                type="danger"
                plain
                class="item-action"
                :disabled="deleting"
                :aria-label="tt('articleDelete.actionAria', { title: article.title })"
                @click="requestDelete(article)"
              >
                <el-icon aria-hidden="true">
                  <Delete />
                </el-icon>
                <span>{{ tt('articleDelete.action') }}</span>
              </el-button>
            </div>
          </li>
        </ul>

        <nav
          v-if="total > 0 && !pageOutOfRange"
          class="pagination"
          :aria-label="t('articles.list.pagination.label')"
        >
          <div class="pagination__pager">
            <el-button
              class="page-button"
              :disabled="loading || page <= 1"
              @click="changePage(page - 1)"
            >
              {{ t('articles.list.pagination.previous') }}
            </el-button>
            <el-button
              v-for="number in pageNumbers"
              :key="number"
              class="page-button page-number"
              :class="{ 'is-current': number === page }"
              :aria-current="number === page ? 'page' : undefined"
              :aria-label="t('articles.list.pagination.pageInfo', { page: number, pages: totalPages })"
              :disabled="loading"
              @click="changePage(number)"
            >
              {{ number }}
            </el-button>
            <el-button
              class="page-button"
              :disabled="loading || page >= totalPages"
              @click="changePage(page + 1)"
            >
              {{ t('articles.list.pagination.next') }}
            </el-button>
          </div>
          <p class="pagination__info">
            {{ t('articles.list.pagination.pageInfo', { page, pages: totalPages }) }}
          </p>
        </nav>
      </template>
    </template>

    <ActionConfirmDialog
      v-model="deleteDialogVisible"
      :title="tt('articleDelete.confirmTitle')"
      :message="
        tt('articleDelete.confirmMessage', {
          title: pendingDelete?.title ?? '',
        })
      "
      :hint="tt('articleDelete.confirmHint')"
      :confirm-text="deleting ? tt('articleDelete.deleting') : tt('articleDelete.confirm')"
      :cancel-text="tt('articleDelete.cancel')"
      tone="danger"
      :loading="deleting"
      :error-text="deleteErrorMessage"
      :error-meta="deleteErrorMeta"
      :meta-labels="{ requestId: t('common.requestId'), errorCode: t('common.errorCode') }"
      @confirm="performDelete"
    >
      <div v-if="pendingDelete" class="delete-object">
        <dl class="delete-object__list">
          <div>
            <dt>{{ tt('articleDelete.objectTitle') }}</dt>
            <dd class="delete-object__title">{{ pendingDelete.title }}</dd>
          </div>
          <div>
            <dt>{{ tt('articleDelete.objectSlug') }}</dt>
            <dd class="mono">{{ pendingDelete.slug }}</dd>
          </div>
          <div>
            <dt>{{ tt('articleDelete.objectStatus') }}</dt>
            <dd>
              <ArticleStatusTag :status="pendingDelete.status" />
            </dd>
          </div>
        </dl>
      </div>
    </ActionConfirmDialog>
  </div>
</template>

<style scoped>
.articles-page {
  display: flex;
  flex-direction: column;
  gap: clamp(1rem, 2.5vw, 1.5rem);
}

.page-head {
  display: flex;
  flex-direction: column;
  gap: 0.45rem;
}

.page-head__top {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: 0.75rem 1rem;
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

.page-title:focus {
  outline: none;
}

.page-subtitle {
  color: var(--muted);
  font-size: 0.9375rem;
  line-height: 1.65;
}

.create-button,
.filter-action,
.state-action,
.page-button {
  min-height: 2.75rem;
  border-radius: 999px;
}

.create-button :deep(.el-icon),
.filter-action :deep(.el-icon),
.state-action :deep(.el-icon),
.item-action :deep(.el-icon),
.public-link :deep(.el-icon) {
  margin-right: 0.35rem;
}

.filter-form {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 0.875rem 1rem;
}

.filter-field {
  display: flex;
  flex-direction: column;
  gap: 0.375rem;
  min-width: 0;
}

.filter-field--status {
  flex: 0 1 12rem;
}

.filter-field--keyword {
  flex: 1 1 16rem;
}

.filter-label {
  color: var(--ink);
  font-size: 0.875rem;
  font-weight: 600;
  line-height: 1.4;
}

.filter-control {
  width: 100%;
}

.filter-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}

.filter-actions :deep(.el-button) {
  margin-left: 0;
}

.list-summary {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 0.25rem 1rem;
  min-height: 1.75rem;
}

.list-count,
.list-refreshing {
  color: var(--muted);
  font-size: 0.9375rem;
  line-height: 1.5;
}

.list-refreshing {
  display: inline-flex;
  align-items: center;
  gap: 0.375rem;
}

.state-panel {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0.625rem;
  padding: clamp(1.75rem, 5vw, 3rem) clamp(1.25rem, 4vw, 2rem);
  text-align: center;
}

.state-title {
  font-size: 1.25rem;
  line-height: 1.4;
}

.state-description {
  max-width: 34rem;
  color: var(--muted);
  font-size: 0.9375rem;
  line-height: 1.65;
}

.state-action {
  margin-top: 0.5rem;
}

.article-list {
  display: flex;
  flex-direction: column;
  gap: 1rem;
  margin: 0;
  padding: 0;
  list-style: none;
  transition: opacity var(--duration) ease;
}

.article-list.is-refreshing {
  opacity: 0.65;
}

.article-item {
  display: flex;
  flex-direction: column;
  gap: 0.875rem;
  padding: clamp(1rem, 2.5vw, 1.5rem);
  transition: border-color var(--duration) ease;
}

.article-item:focus-within {
  border-color: color-mix(in srgb, var(--accent) 45%, var(--edge));
}

.article-item__head {
  display: flex;
  flex-direction: column;
  gap: 0.375rem;
  min-width: 0;
}

.article-item__title-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.5rem 0.75rem;
  min-width: 0;
}

.article-item__title {
  display: inline-flex;
  align-items: center;
  min-width: 0;
  min-height: 2.75rem;
  color: var(--ink);
  font-family: var(--title);
  font-size: 1.1875rem;
  font-weight: 600;
  line-height: 1.45;
  overflow-wrap: anywhere;
  text-decoration: none;
}

.article-item__title:hover {
  color: var(--accent);
  text-decoration: underline;
}

.article-item__excerpt {
  display: -webkit-box;
  overflow: hidden;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  color: var(--muted);
  font-size: 0.9375rem;
  line-height: 1.65;
  overflow-wrap: anywhere;
}

.article-item__meta {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 0.5rem 1.25rem;
  margin: 0;
  padding-top: 0.75rem;
  border-top: 1px dashed color-mix(in srgb, var(--edge) 72%, transparent);
}

@media (min-width: 48rem) {
  .article-item__meta {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .meta-cell--slug,
  .meta-cell--tags {
    grid-column: 1 / -1;
  }
}

@media (min-width: 64rem) {
  .article-item__meta {
    grid-template-columns: minmax(0, 1.5fr) minmax(0, 1fr) minmax(0, 1.5fr) repeat(3, minmax(0, 1fr));
  }

  .meta-cell--slug,
  .meta-cell--tags {
    grid-column: auto;
  }
}

.meta-cell {
  display: flex;
  flex-direction: column;
  gap: 0.125rem;
  min-width: 0;
}

.meta-cell dt {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.5;
}

.meta-cell dd {
  margin: 0;
  color: var(--ink);
  font-size: 0.9375rem;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.mono {
  font-family: var(--mono);
  font-size: 0.875rem;
}

.numeric {
  font-variant-numeric: tabular-nums;
}

.meta-empty {
  color: var(--muted);
  font-size: 0.875rem;
}

.tag-list {
  display: flex;
  flex-wrap: wrap;
  gap: 0.375rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.term-tag {
  --el-tag-bg-color: color-mix(in srgb, var(--accent) 8%, transparent);
  --el-tag-border-color: color-mix(in srgb, var(--edge) 85%, transparent);
  --el-tag-text-color: var(--ink);
  height: auto;
  padding: 0.125rem 0.5rem;
  border-radius: 999px;
  line-height: 1.4;
}

.article-item__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}

.item-action {
  min-height: 2.75rem;
  margin-left: 0;
  padding: 0 1rem;
  border-radius: 999px;
}

.public-link {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 1px solid color-mix(in srgb, var(--accent) 40%, var(--edge));
  background-color: color-mix(in srgb, var(--accent) 8%, transparent);
  color: var(--accent);
  font-size: 0.9375rem;
  font-weight: 600;
  line-height: 1.2;
  text-decoration: none;
  transition:
    background-color var(--duration) ease,
    border-color var(--duration) ease,
    color var(--duration) ease;
}

.public-link:hover {
  border-color: var(--accent);
  background-color: color-mix(in srgb, var(--accent) 16%, transparent);
}

.public-link:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: 2px;
}

.pagination {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem 1rem;
}

.pagination__pager {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.375rem;
}

.pagination__pager :deep(.el-button) {
  margin-left: 0;
}

.page-number {
  min-width: 2.75rem;
  padding: 0 0.5rem;
}

.page-number.is-current {
  --el-button-text-color: var(--on-accent);
  --el-button-bg-color: var(--accent);
  --el-button-border-color: var(--accent);
  --el-button-hover-text-color: var(--on-accent);
  --el-button-hover-bg-color: color-mix(in srgb, var(--accent) 88%, var(--ink));
  --el-button-hover-border-color: color-mix(in srgb, var(--accent) 88%, var(--ink));
  font-weight: 600;
}

.pagination__info {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.5;
}

.spin {
  animation: articles-spin 1s linear infinite;
}

@keyframes articles-spin {
  to {
    transform: rotate(360deg);
  }
}

@media (prefers-reduced-motion: reduce) {
  .spin {
    animation: none;
  }
}

:global(:root[data-motion='off']) .spin {
  animation: none;
}

@media (max-width: 47.99rem) {
  .filter-field--status,
  .filter-field--keyword {
    flex: 1 1 100%;
  }

  .filter-actions {
    width: 100%;
  }

  .filter-actions :deep(.el-button) {
    flex: 1 1 auto;
  }

  .article-item__actions :deep(.el-button),
  .article-item__actions .public-link {
    flex: 1 1 auto;
  }
}

.status-banner {
  display: flex;
  align-items: flex-start;
  gap: 0.5rem;
  padding: 0.75rem 1rem;
  border-radius: 0.875rem;
  color: var(--ink);
  font-size: 0.9375rem;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.status-banner--success {
  border: 1px solid color-mix(in srgb, var(--accent) 35%, transparent);
  background-color: color-mix(in srgb, var(--accent) 10%, var(--paper));
}

.status-banner .el-icon {
  flex: none;
  margin-top: 0.15rem;
  color: var(--accent);
}

.inline-notice {
  display: flex;
  flex-direction: column;
  gap: 0.375rem;
  padding: 0.875rem 1rem;
  border: 1px solid color-mix(in srgb, var(--accent) 35%, transparent);
  border-radius: 0.875rem;
  background-color: color-mix(in srgb, var(--accent) 8%, var(--paper));
  color: var(--ink);
}

.inline-notice__title {
  font-size: 0.9375rem;
  font-weight: 600;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.inline-notice__item {
  font-family: var(--title);
  font-size: 1rem;
  font-weight: 600;
  line-height: 1.45;
  overflow-wrap: anywhere;
}

.inline-notice__hint {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.inline-notice__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  margin-top: 0.25rem;
}

.inline-notice__button {
  min-height: 2.5rem;
  margin-left: 0;
  border-radius: 999px;
}

.delete-object {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  padding: 0.75rem 0.875rem;
  border: 1px solid color-mix(in srgb, var(--edge) 80%, transparent);
  border-radius: 0.875rem;
  background-color: color-mix(in srgb, var(--ink) 4%, var(--paper));
}

.delete-object__list {
  display: flex;
  flex-direction: column;
  gap: 0.4rem;
  margin: 0;
}

.delete-object__list div {
  display: grid;
  grid-template-columns: minmax(5rem, 7rem) minmax(0, 1fr);
  gap: 0.25rem 0.5rem;
  align-items: baseline;
}

.delete-object__list dt {
  color: var(--muted);
  font-size: 0.8125rem;
  line-height: 1.5;
}

.delete-object__list dd {
  margin: 0;
  color: var(--ink);
  font-size: 0.875rem;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.delete-object__title {
  font-family: var(--title);
  font-weight: 600;
}

.mono {
  font-family: var(--mono);
  font-size: 0.8125rem;
}

</style>
