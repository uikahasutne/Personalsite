<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowDown, ArrowUp, CircleCheck, Delete, EditPen, Loading, Plus, Refresh, View } from '@element-plus/icons-vue'

import {
  deleteFeatureItem,
  listFeatureItems,
  updateFeatureItem,
  type FeatureCollection,
  type FeatureItem,
  type FeatureItemMap,
  type FeaturePage,
  type PhotoItem,
} from '@/api/features'
import { ApiError } from '@/api/http'
import ErrorNotice from '@/components/common/ErrorNotice.vue'
import ActionConfirmDialog from '@/components/taxonomy/ActionConfirmDialog.vue'
import { classifyArticleDeleteError } from '@/components/taxonomy/errors'
import {
  featureInputFromItem,
  featureItemThumb,
  featureItemTitle,
  formatDecimal,
  loadAllAlbums,
  publicPathForKind,
} from '@/components/features/featureForm'
import {
  FEATURE_LIST_ROUTE_NAMES,
  buildQuery,
  normalizeQuery,
  parseListQuery,
  publicUrl,
  type FeatureListQuery,
} from '@/components/features/featureList'
import { useI18n } from '@/i18n'
import { useFeatureI18n, type FeatureMessageKey } from '@/i18n/features'
import { useAuthStore } from '@/stores/auth'

const PAGE_SIZE = 10

const route = useRoute()
const router = useRouter()
const { t, formatDateTime } = useI18n()
const { tf } = useFeatureI18n()
const auth = useAuthStore()

const kind = computed<FeatureCollection>(() => route.meta.featureKind as FeatureCollection)
const kindLabel = computed(() => tf(`kind.${kind.value}` as FeatureMessageKey))

const headingRef = ref<HTMLElement | null>(null)
const loading = ref(false)
const loadedOnce = ref(false)
const loadError = ref<unknown>(null)
const pageData = ref<FeaturePage<FeatureItem> | null>(null)
const page = ref(1)
const albumFilter = ref('')
const filterForm = ref('')
let requestSeq = 0

const albums = ref<FeatureItemMap['albums'][]>([]
)
const albumsLoading = ref(false)
const albumsError = ref(false)
let albumsRequestSeq = 0

const items = computed(() => pageData.value?.items ?? [])
const total = computed(() => pageData.value?.total ?? 0)
const pageSize = computed(() => pageData.value?.size ?? PAGE_SIZE)
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))
const pageOutOfRange = computed(() => loadedOnce.value && page.value > 1 && page.value > totalPages.value)
const hasActiveFilter = computed(() => albumFilter.value !== '')

const albumNameById = computed(() => {
  const map = new Map<string, string>()
  for (const album of albums.value) map.set(album.id, album.title)
  return map
})

const pageNumbers = computed<number[]>(() => {
  const pages = totalPages.value
  if (pages <= 7) return Array.from({ length: pages }, (_, index) => index + 1)
  const current = Math.min(page.value, pages)
  const start = Math.max(1, Math.min(current - 2, pages - 4))
  const numbers: number[] = []
  for (let offset = 0; offset < 5; offset += 1) numbers.push(start + offset)
  return numbers
})

const loadingKindLabel = computed(() => kindLabel.value)

const createRouteName = computed(() => `${kind.value}-new`)

async function loadAlbums(): Promise<void> {
  const token = auth.token
  if (!token || kind.value !== 'photos') return
  const seq = ++albumsRequestSeq
  albumsLoading.value = true
  albumsError.value = false
  try {
    const result = await loadAllAlbums(token)
    if (seq !== albumsRequestSeq) return
    albums.value = result.items
  } catch (error) {
    if (seq !== albumsRequestSeq) return
    if (error instanceof ApiError && error.status === 401) return
    albumsError.value = true
  } finally {
    if (seq === albumsRequestSeq) albumsLoading.value = false
  }
}

async function load(): Promise<void> {
  const token = auth.token
  if (!token) return
  const seq = ++requestSeq
  loading.value = true
  loadError.value = null
  try {
    const result = await listFeatureItems(
      kind.value,
      {
        page: page.value,
        size: PAGE_SIZE,
        albumId: kind.value === 'photos' && albumFilter.value ? albumFilter.value : undefined,
      },
      token,
    )
    if (seq !== requestSeq) return
    pageData.value = result as FeaturePage<FeatureItem>
    loadedOnce.value = true
  } catch (error) {
    if (seq !== requestSeq) return
    if (error instanceof ApiError && error.status === 401) return
    loadError.value = error
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

function applyState(): void {
  const parsed: FeatureListQuery = parseListQuery(route.query)
  page.value = parsed.page
  albumFilter.value = kind.value === 'photos' ? parsed.albumId : ''
  filterForm.value = parsed.albumId
}

async function navigateTo(next: FeatureListQuery): Promise<void> {
  const query = buildQuery(next)
  if (normalizeQuery(route.query) === normalizeQuery(query)) {
    applyState()
    await load()
    return
  }
  await router.replace({ name: route.name as string, query })
}

function changeAlbum(): void {
  const albumId = kind.value === 'photos' ? filterForm.value : ''
  void navigateTo({ page: 1, albumId })
}

function resetFilters(): void {
  filterForm.value = ''
  void navigateTo({ page: 1, albumId: '' })
}

function changePage(target: number): void {
  if (loading.value || target < 1 || target > totalPages.value || target === page.value) return
  window.scrollTo({ top: 0 })
  void navigateTo({ page: target, albumId: albumFilter.value })
}

function openCreate(): void {
  void router.push({ name: createRouteName.value })
}

function openEdit(item: FeatureItem): void {
  void router.push({ name: `${kind.value}-edit`, params: { id: item.id } })
}

function itemTitle(item: FeatureItem): string {
  const title = featureItemTitle(kind.value, item as never)
  return title || tf('list.item.noPreview')
}

function publicUrlFor(item: FeatureItem): string | null {
  if (!item.published) return null
  if (kind.value === 'photos') return null
  return publicUrl(publicPathForKind(kind.value))
}

/* --------------------------------------------------------------------------------------------- *
 * Sorting: swap sortOrder with the adjacent row in the current page and persist both with PUT.
 * --------------------------------------------------------------------------------------------- */

const sorting = ref(false)
const sortError = ref('')

function canMove(index: number, delta: -1 | 1): boolean {
  const target = index + delta
  return !sorting.value && target >= 0 && target < items.value.length
}

async function moveItem(index: number, delta: -1 | 1): Promise<void> {
  const token = auth.token
  const list = items.value
  const targetIndex = index + delta
  if (!token || sorting.value || targetIndex < 0 || targetIndex >= list.length) return
  const current = list[index]
  const neighbor = list[targetIndex]
  if (current.sortOrder === neighbor.sortOrder) {
    sortError.value = tf('list.sort.error')
    return
  }
  sorting.value = true
  sortError.value = ''
  try {
    const [a, b] = delta === -1 ? [current, neighbor] : [neighbor, current]
    await updateFeatureItem(
      kind.value,
      b.id,
      featureInputFromItem(b as never, { sortOrder: a.sortOrder }),
      token,
    )
    await updateFeatureItem(
      kind.value,
      a.id,
      featureInputFromItem(a as never, { sortOrder: b.sortOrder }),
      token,
    )
    await load()
    if (!loadError.value) ElMessage.success(tf('list.sort.success'))
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return
    sortError.value = tf('list.sort.error')
    await load()
  } finally {
    sorting.value = false
  }
}

/* --------------------------------------------------------------------------------------------- *
 * Delete with confirmation dialog; on failure the dialog stays open for retry.
 * --------------------------------------------------------------------------------------------- */

const pendingDelete = ref<FeatureItem | null>(null)
const deleting = ref(false)
const deleteFailure = ref<{
  kind: ReturnType<typeof classifyArticleDeleteError>
  code: string
  requestId: string | null
} | null>(null)
const deleteSuccess = ref('')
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
      return tf('delete.error.inUse')
    case 'notFound':
      return tf('delete.error.notFound')
    case 'network':
      return tf('error.network')
    case 'timeout':
      return tf('error.timeout')
    case 'server':
      return tf('error.server')
    case 'unauthorized':
      return tf('error.unauthorized')
    default:
      return tf('delete.error.other')
  }
})

const deleteErrorMeta = computed(() => {
  const failure = deleteFailure.value
  if (!failure) return null
  return { code: failure.code, requestId: failure.requestId }
})

function requestDelete(item: FeatureItem): void {
  if (deleting.value) return
  deleteSuccess.value = ''
  deleteFailure.value = null
  pendingDelete.value = item
}

function closeDeleteDialog(): void {
  if (deleting.value) return
  deleteFailure.value = null
  pendingDelete.value = null
}

function failureFrom(error: unknown) {
  const api = error as { code?: unknown; requestId?: unknown } | null
  const code = typeof api?.code === 'string' ? api.code : 'UNKNOWN'
  const kindValue =
    code === 'RESOURCE_IN_USE' || code === 'MEDIA_IN_USE' || code === 'ALBUM_NOT_EMPTY'
      ? 'published'
      : classifyArticleDeleteError(error)
  return {
    kind: kindValue as ReturnType<typeof classifyArticleDeleteError>,
    code,
    requestId: typeof api?.requestId === 'string' ? api.requestId : null,
  }
}

async function performDelete(): Promise<void> {
  const item = pendingDelete.value
  const token = auth.token
  if (!item || !token || deleting.value) return
  const seq = ++deleteSeq
  deleting.value = true
  deleteFailure.value = null
  try {
    await deleteFeatureItem(kind.value, item.id, token)
    if (seq !== deleteSeq) return
    const title = itemTitle(item)
    pendingDelete.value = null
    deleteSuccess.value = tf('delete.success', { title })
    if (items.value.length === 1 && page.value > 1) {
      await navigateTo({ page: page.value - 1, albumId: albumFilter.value })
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
    deleteFailure.value = failure
  } finally {
    if (seq === deleteSeq) deleting.value = false
  }
}

function handleRetry(): void {
  void load()
}

watch(
  () =>
    route.name && typeof route.name === 'string' && FEATURE_LIST_ROUTE_NAMES.includes(route.name)
      ? `${route.name}:${JSON.stringify(buildQuery(parseListQuery(route.query)))}`
      : null,
  (key, previous) => {
    if (key === null) return
    applyState()
    const switchedKind = previous === undefined || previous === null || previous.split(':')[0] !== route.name
    if (switchedKind) {
      pageData.value = null
      loadedOnce.value = false
      loadError.value = null
      deleteSuccess.value = ''
      sortError.value = ''
      pendingDelete.value = null
      deleteFailure.value = null
      requestSeq += 1
    }
    if (kind.value === 'photos') void loadAlbums()
    else if (switchedKind) albums.value = []
    void load()
  },
  { immediate: true },
)

onMounted(() => {
  headingRef.value?.focus({ preventScroll: true })
})
</script>

<template>
  <div class="feature-list-page">
    <header class="page-head">
      <div class="page-head__top">
        <div>
          <p class="page-eyebrow">{{ tf('list.eyebrow') }}</p>
          <h1 ref="headingRef" class="page-title" tabindex="-1">
            {{ tf('list.title', { kind: loadingKindLabel }) }}
          </h1>
        </div>
        <el-button type="primary" class="create-button" @click="openCreate">
          <el-icon aria-hidden="true">
            <Plus />
          </el-icon>
          <span>{{ tf('list.create', { kind: loadingKindLabel }) }}</span>
        </el-button>
      </div>
      <p class="page-subtitle">{{ tf('list.subtitle', { kind: loadingKindLabel }) }}</p>
    </header>

    <el-card v-if="kind === 'photos'" class="glass-card filter-card" shadow="never">
      <form class="filter-form" role="search" :aria-label="tf('list.filter.label', { kind: loadingKindLabel })" @submit.prevent="changeAlbum">
        <div class="filter-field">
          <label class="filter-label" for="photo-filter-album">{{ tf('list.filter.albumLabel') }}</label>
          <el-select
            id="photo-filter-album"
            v-model="filterForm"
            class="filter-control"
            size="large"
            :loading="albumsLoading"
            :disabled="albumsError"
            :aria-label="tf('list.filter.albumLabel')"
            :placeholder="tf('list.filter.albumAll')"
            @change="changeAlbum"
          >
            <el-option :label="tf('list.filter.albumAll')" value="" />
            <el-option
              v-for="album in albums"
              :key="album.id"
              :label="album.title"
              :value="album.id"
            />
          </el-select>
        </div>
        <div class="filter-actions">
          <el-button class="filter-action" :disabled="!hasActiveFilter" @click="resetFilters">
            <el-icon aria-hidden="true">
              <Refresh />
            </el-icon>
            <span>{{ tf('list.emptyFiltered.action') }}</span>
          </el-button>
        </div>
        <p v-if="albumsError" class="filter-alert" role="alert">
          {{ tf('edit.field.albumLoadError') }}
          <el-button link type="primary" @click="loadAlbums">{{ t('common.retry') }}</el-button>
        </p>
      </form>
    </el-card>

    <ErrorNotice
      v-if="loadError"
      variant="panel"
      :error="loadError"
      :title="tf('list.error.title', { kind: loadingKindLabel })"
      :description="tf('list.error.description', { kind: loadingKindLabel })"
      show-retry
      :retrying="loading"
      :retry-label="t('common.retry')"
      @retry="handleRetry"
    />

    <div v-else-if="!loadedOnce && loading" class="state-panel glass-surface" role="status" aria-live="polite">
      <el-icon class="spin" :size="22" aria-hidden="true">
        <Loading />
      </el-icon>
      <p class="state-title">{{ tf('list.loading', { kind: loadingKindLabel }) }}</p>
    </div>

    <template v-else-if="pageData">
      <div class="list-summary">
        <p class="list-count" role="status" aria-live="polite">
          {{ tf('list.summary', { total, kind: loadingKindLabel }) }}
        </p>
        <p v-if="loading" class="list-refreshing" role="status" aria-live="polite">
          <el-icon class="spin" :size="16" aria-hidden="true">
            <Loading />
          </el-icon>
          <span>{{ tf('list.refreshing') }}</span>
        </p>
      </div>

      <p v-if="deleteSuccess" class="status-banner" role="status">
        <el-icon :size="18" aria-hidden="true">
          <CircleCheck />
        </el-icon>
        <span>{{ deleteSuccess }}</span>
      </p>
      <p v-if="sortError" class="status-banner status-banner--error" role="alert">{{ sortError }}</p>

      <div v-if="items.length === 0" class="state-panel glass-surface" role="status">
        <template v-if="pageOutOfRange">
          <h2 class="state-title">{{ tf('list.outOfRange.title') }}</h2>
          <p class="state-description">{{ tf('list.outOfRange.description') }}</p>
          <el-button type="primary" class="state-action" @click="changePage(1)">
            {{ tf('list.outOfRange.action') }}
          </el-button>
        </template>
        <template v-else-if="hasActiveFilter">
          <h2 class="state-title">{{ tf('list.emptyFiltered.title', { kind: loadingKindLabel }) }}</h2>
          <p class="state-description">{{ tf('list.emptyFiltered.description') }}</p>
          <el-button type="primary" class="state-action" @click="resetFilters">
            {{ tf('list.emptyFiltered.action') }}
          </el-button>
        </template>
        <template v-else>
          <h2 class="state-title">{{ tf('list.empty.title', { kind: loadingKindLabel }) }}</h2>
          <p class="state-description">{{ tf('list.empty.description', { kind: loadingKindLabel }) }}</p>
          <el-button type="primary" class="state-action" @click="openCreate">
            <el-icon aria-hidden="true">
              <Plus />
            </el-icon>
            <span>{{ tf('list.create', { kind: loadingKindLabel }) }}</span>
          </el-button>
        </template>
      </div>

      <template v-else>
        <ul class="feature-items" :class="{ 'is-refreshing': loading }" :aria-busy="loading">
          <li v-for="(item, index) in items" :key="item.id" class="feature-item glass-surface">
            <div class="feature-item__head">
              <div class="feature-item__thumb">
                <img
                  v-if="featureItemThumb(kind, item as never)"
                  :src="featureItemThumb(kind, item as never)"
                  alt=""
                  loading="lazy"
                  decoding="async"
                />
                <span v-else class="feature-item__thumb-empty" aria-hidden="true">{{ index + 1 }}</span>
              </div>
              <div class="feature-item__title-row">
                <RouterLink
                  class="feature-item__title"
                  :to="{ name: `${kind}-edit`, params: { id: item.id } }"
                >
                  {{ itemTitle(item) }}
                </RouterLink>
                <el-tag
                  class="publish-tag"
                  :class="item.published ? 'is-published' : 'is-hidden'"
                  effect="plain"
                >
                  {{ item.published ? tf('list.status.published') : tf('list.status.hidden') }}
                </el-tag>
              </div>
            </div>

            <dl class="feature-item__meta">
              <div class="meta-cell">
                <dt>{{ tf('list.item.sortOrder') }}</dt>
                <dd class="numeric">{{ item.sortOrder }}</dd>
              </div>
              <template v-if="kind === 'moments'">
                <div class="meta-cell">
                  <dt>{{ t('lifeChannel.label') }}</dt>
                  <dd>{{ t(`lifeChannel.${(item as FeatureItemMap['moments']).channel}`) }}</dd>
                  <dt>{{ tf('edit.field.images') }}</dt>
                  <dd class="numeric">{{ tf('list.item.images', { count: (item as FeatureItemMap['moments']).images.length }) }}</dd>
                </div>
                <div class="meta-cell">
                  <dt>{{ tf('list.item.publishedAt') }}</dt>
                  <dd class="numeric">{{ formatDateTime((item as FeatureItemMap['moments']).publishedAt) }}</dd>
                </div>
              </template>
              <template v-else-if="kind === 'music'">
                <div class="meta-cell">
                  <dt>{{ tf('edit.field.artist') }}</dt>
                  <dd>{{ (item as FeatureItemMap['music']).artist }}</dd>
                </div>
                <div class="meta-cell">
                  <dt>{{ tf('edit.field.album') }}</dt>
                  <dd>{{ (item as FeatureItemMap['music']).album || '—' }}</dd>
                </div>
              </template>
              <template v-else-if="kind === 'games'">
                <div class="meta-cell">
                  <dt>{{ tf('edit.field.playStatus') }}</dt>
                  <dd>{{ tf(`playStatus.${(item as FeatureItemMap['games']).playStatus}` as FeatureMessageKey) }}</dd>
                </div>
                <div class="meta-cell">
                  <dt>{{ tf('edit.field.rating') }}</dt>
                  <dd class="numeric">{{ (item as FeatureItemMap['games']).rating === null ? '—' : formatDecimal((item as FeatureItemMap['games']).rating as number) }}</dd>
                </div>
                <div class="meta-cell">
                  <dt>{{ tf('edit.field.hours') }}</dt>
                  <dd class="numeric">{{ formatDecimal((item as FeatureItemMap['games']).hours) }}</dd>
                </div>
              </template>
              <template v-else-if="kind === 'photos'">
                <div class="meta-cell">
                  <dt>{{ tf('list.item.album') }}</dt>
                  <dd>{{ albumNameById.get((item as PhotoItem).albumId) ?? tf('list.item.albumUnknown') }}</dd>
                </div>
                <div class="meta-cell">
                  <dt>{{ tf('list.item.dimensions') }}</dt>
                  <dd class="numeric">{{ (item as PhotoItem).width }} × {{ (item as PhotoItem).height }}</dd>
                </div>
              </template>
              <template v-else-if="kind === 'projects'">
                <div class="meta-cell">
                  <dt>{{ tf('edit.field.projectStatus') }}</dt>
                  <dd>{{ tf(`projectStatus.${(item as FeatureItemMap['projects']).status}` as FeatureMessageKey) }}</dd>
                </div>
                <div class="meta-cell">
                  <dt>{{ tf('edit.field.techStack') }}</dt>
                  <dd>{{ (item as FeatureItemMap['projects']).techStack.join('、') || '—' }}</dd>
                </div>
              </template>
              <div class="meta-cell">
                <dt>{{ tf('list.item.updatedAt') }}</dt>
                <dd class="numeric">{{ formatDateTime(item.updatedAt) }}</dd>
              </div>
            </dl>

            <div class="feature-item__actions">
              <el-button
                type="primary"
                plain
                class="item-action"
                :aria-label="tf('list.actions.editAria', { title: itemTitle(item) })"
                @click="openEdit(item)"
              >
                <el-icon aria-hidden="true">
                  <EditPen />
                </el-icon>
                <span>{{ tf('list.actions.edit') }}</span>
              </el-button>
              <el-button
                class="item-action"
                :disabled="!canMove(index, -1)"
                :aria-label="tf('list.actions.moveUpAria', { title: itemTitle(item) })"
                @click="moveItem(index, -1)"
              >
                <el-icon aria-hidden="true">
                  <ArrowUp />
                </el-icon>
                <span>{{ tf('list.actions.moveUp') }}</span>
              </el-button>
              <el-button
                class="item-action"
                :disabled="!canMove(index, 1)"
                :aria-label="tf('list.actions.moveDownAria', { title: itemTitle(item) })"
                @click="moveItem(index, 1)"
              >
                <el-icon aria-hidden="true">
                  <ArrowDown />
                </el-icon>
                <span>{{ tf('list.actions.moveDown') }}</span>
              </el-button>
              <a
                v-if="publicUrlFor(item)"
                class="public-link item-action"
                :href="publicUrlFor(item) as string"
                target="_blank"
                rel="noopener noreferrer"
                :aria-label="tf('list.actions.viewPublicAria', { title: itemTitle(item) })"
              >
                <el-icon aria-hidden="true">
                  <View />
                </el-icon>
                <span>{{ tf('list.actions.viewPublic') }}</span>
              </a>
              <el-button
                type="danger"
                plain
                class="item-action"
                :disabled="deleting"
                :aria-label="tf('list.actions.deleteAria', { title: itemTitle(item) })"
                @click="requestDelete(item)"
              >
                <el-icon aria-hidden="true">
                  <Delete />
                </el-icon>
                <span>{{ tf('list.actions.delete') }}</span>
              </el-button>
            </div>
          </li>
        </ul>

        <nav v-if="total > 0 && !pageOutOfRange" class="pagination" :aria-label="tf('list.pagination.label', { kind: loadingKindLabel })">
          <div class="pagination__pager">
            <el-button class="page-button" :disabled="loading || page <= 1" @click="changePage(page - 1)">
              {{ tf('list.pagination.previous') }}
            </el-button>
            <el-button
              v-for="number in pageNumbers"
              :key="number"
              class="page-button page-number"
              :class="{ 'is-current': number === page }"
              :aria-current="number === page ? 'page' : undefined"
              :aria-label="tf('list.pagination.pageInfo', { page: number, pages: totalPages })"
              :disabled="loading"
              @click="changePage(number)"
            >
              {{ number }}
            </el-button>
            <el-button class="page-button" :disabled="loading || page >= totalPages" @click="changePage(page + 1)">
              {{ tf('list.pagination.next') }}
            </el-button>
          </div>
          <p class="pagination__info">
            {{ tf('list.pagination.pageInfo', { page, pages: totalPages }) }}
          </p>
        </nav>
      </template>
    </template>

    <ActionConfirmDialog
      v-model="deleteDialogVisible"
      :title="tf('delete.confirmTitle', { kind: loadingKindLabel })"
      :message="tf('delete.confirmMessage', { title: pendingDelete ? itemTitle(pendingDelete) : '' })"
      :hint="tf('delete.confirmHint')"
      :confirm-text="deleting ? tf('delete.deleting') : tf('delete.confirm')"
      :cancel-text="tf('delete.cancel')"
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
            <dt>{{ tf('delete.objectTitle') }}</dt>
            <dd>{{ itemTitle(pendingDelete) }}</dd>
          </div>
        </dl>
      </div>
    </ActionConfirmDialog>
  </div>
</template>

<style scoped>
.feature-list-page {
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
.page-button,
.item-action,
.public-link {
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
  flex: 1 1 16rem;
  flex-direction: column;
  gap: 0.375rem;
  min-width: 0;
  max-width: 24rem;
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
  gap: 0.625rem;
}

.filter-actions :deep(.el-button) {
  margin-left: 0;
}

.filter-alert {
  flex: 1 0 100%;
  color: var(--danger);
  font-size: 0.875rem;
}

.list-summary {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem 1rem;
}

.list-count {
  color: var(--ink);
  font-size: 0.9375rem;
  font-weight: 600;
}

.list-refreshing {
  display: inline-flex;
  align-items: center;
  gap: 0.375rem;
  color: var(--muted);
  font-size: 0.875rem;
}

.state-panel {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0.625rem;
  padding: clamp(2rem, 5vw, 3rem) 1.25rem;
  color: var(--muted);
  text-align: center;
}

.state-title {
  color: var(--ink);
  font-size: 1.25rem;
}

.state-description {
  max-width: 30rem;
  font-size: 0.9375rem;
  line-height: 1.65;
}

.status-banner {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  padding: 0.75rem 1rem;
  border: 1px solid color-mix(in srgb, var(--accent) 35%, transparent);
  border-radius: 0.875rem;
  background-color: color-mix(in srgb, var(--accent) 10%, var(--paper));
  color: var(--ink);
  font-size: 0.9375rem;
}

.status-banner--error {
  border-color: color-mix(in srgb, var(--danger) 35%, transparent);
  background-color: color-mix(in srgb, var(--danger) 8%, var(--paper));
  color: var(--danger);
}

.feature-items {
  display: flex;
  flex-direction: column;
  gap: 0.875rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.feature-items.is-refreshing {
  opacity: 0.65;
}

.feature-item {
  display: flex;
  flex-direction: column;
  gap: 0.875rem;
  padding: 1rem 1.125rem;
  min-width: 0;
}

.feature-item__head {
  display: flex;
  align-items: flex-start;
  gap: 0.75rem;
  min-width: 0;
}

.feature-item__thumb {
  display: grid;
  flex: none;
  width: 3.5rem;
  height: 3.5rem;
  overflow: hidden;
  place-items: center;
  border-radius: 0.75rem;
  background-color: color-mix(in srgb, var(--ink) 6%, var(--paper));
}

.feature-item__thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.feature-item__thumb-empty {
  color: var(--muted);
  font-family: var(--mono);
  font-size: 0.875rem;
}

.feature-item__title-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.375rem 0.625rem;
  min-width: 0;
}

.feature-item__title {
  color: var(--ink);
  font-family: var(--title);
  font-size: 1.0625rem;
  font-weight: 600;
  line-height: 1.45;
  text-decoration: none;
  overflow-wrap: anywhere;
}

.feature-item__title:hover {
  color: var(--accent);
}

.feature-item__title:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: 2px;
  border-radius: 0.375rem;
}

.publish-tag {
  display: inline-flex;
  flex: none;
  align-items: center;
  height: auto;
  padding: 0.2rem 0.625rem;
  font-size: 0.8125rem;
  font-weight: 600;
  line-height: 1.4;
}

.publish-tag.is-published {
  --el-tag-bg-color: color-mix(in srgb, var(--accent) 14%, transparent);
  --el-tag-border-color: color-mix(in srgb, var(--accent) 40%, transparent);
  --el-tag-text-color: var(--accent);
}

.publish-tag.is-hidden {
  --el-tag-bg-color: color-mix(in srgb, var(--muted) 10%, transparent);
  --el-tag-border-color: color-mix(in srgb, var(--muted) 38%, transparent);
  --el-tag-text-color: var(--ink);
}

.feature-item__meta {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(9.5rem, 1fr));
  gap: 0.5rem 1rem;
  margin: 0;
}

.meta-cell {
  display: flex;
  flex-direction: column;
  gap: 0.125rem;
  min-width: 0;
}

.meta-cell dt {
  color: var(--muted);
  font-size: 0.8125rem;
  line-height: 1.4;
}

.meta-cell dd {
  margin: 0;
  color: var(--ink);
  font-size: 0.9375rem;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.numeric {
  font-variant-numeric: tabular-nums;
}

.feature-item__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}

.feature-item__actions :deep(.el-button),
.public-link {
  margin-left: 0;
}

.public-link {
  display: inline-flex;
  align-items: center;
  padding: 0 0.9375rem;
  border: 1px solid var(--edge);
  border-radius: 999px;
  color: var(--ink);
  font-size: 0.9375rem;
  text-decoration: none;
}

.public-link:hover {
  border-color: var(--accent);
  color: var(--accent);
}

.public-link:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: 2px;
}

.pagination {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0.5rem;
}

.pagination__pager {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 0.375rem;
}

.pagination__pager :deep(.el-button) {
  margin-left: 0;
}

.page-number.is-current {
  border-color: var(--accent);
  color: var(--accent);
  font-weight: 600;
}

.pagination__info {
  color: var(--muted);
  font-size: 0.875rem;
}

.delete-object__list {
  display: flex;
  flex-direction: column;
  gap: 0.375rem;
  margin: 0 0 0.25rem;
}

.delete-object__list dt {
  color: var(--muted);
  font-size: 0.8125rem;
}

.delete-object__list dd {
  margin: 0;
  color: var(--ink);
  font-weight: 600;
  overflow-wrap: anywhere;
}

.spin {
  animation: feature-spin 1s linear infinite;
}

@keyframes feature-spin {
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

@media (max-width: 29.99rem) {
  .feature-item__actions {
    flex-direction: column;
  }

  .feature-item__actions :deep(.el-button),
  .public-link {
    width: 100%;
    justify-content: center;
  }
}
</style>
