<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter, type LocationQuery } from 'vue-router'
import {
  CircleCheck,
  CopyDocument,
  Delete,
  InfoFilled,
  Loading,
  Refresh,
  Search,
  Upload,
  View,
} from '@element-plus/icons-vue'

import { ApiError } from '@/api/http'
import {
  folders, moveMedia, type Folder,
  deleteMedia,
  listMedia,
  uploadMedia,
  type Media,
  type MediaPage,
} from '@/api/media'
import ErrorNotice from '@/components/common/ErrorNotice.vue'
import ConfirmDialog from '@/components/settings/ConfirmDialog.vue'
import { useI18n, type MessageKey } from '@/i18n'
import { useAuthStore } from '@/stores/auth'

interface AppliedFilters {
  page: number
  q: string
}

interface ActionError {
  kind: 'in-use' | 'not-found' | 'other'
  media: Media
  error?: unknown
}

const PAGE_SIZE = 20
const MAX_UPLOAD_BYTES = 8 * 1024 * 1024
const ALLOWED_TYPES = new Set(['image/png', 'image/jpeg'])

const { t, locale, formatDateTime } = useI18n()
const auth = useAuthStore()
const folder = ref<Folder | ''>('')
const moveFailed = ref(false)
async function moveItem(media: Media, event: Event) {
  if (!auth.token) return
  const select = event.target as HTMLSelectElement
  moveFailed.value = false
  try {
    await moveMedia(media.id, select.value as Folder, auth.token)
    if (folder.value && items.value.length === 1 && page.value > 1) {
      await navigateTo({ page: page.value - 1, q: q.value })
    } else await loadMedia()
  } catch {
    select.value = media.folder
    moveFailed.value = true
  }
}
function openFolder(value: Folder | '') {
  folder.value = value
  void navigateTo({page:1,q:''})
}
const route = useRoute()
const router = useRouter()

const headingRef = ref<HTMLElement | null>(null)
const fileInput = ref<HTMLInputElement | null>(null)

const loading = ref(false)
const loadedOnce = ref(false)
const loadError = ref<unknown>(null)
const pageData = ref<MediaPage | null>(null)
const page = ref(1)
const q = ref('')
const filterForm = reactive<{ q: string }>({ q: '' })
let requestSeq = 0

const selectedFile = ref<File | null>(null)
const previewUrl = ref<string | null>(null)
const uploading = ref(false)
const uploadErrorKey = ref<MessageKey | null>(null)
const uploadErrorMeta = ref<{ code: string; requestId: string | null } | null>(null)
const uploadSuccess = ref('')

const pendingDelete = ref<Media | null>(null)
const deleting = ref(false)
const deleteSuccess = ref('')
const actionError = ref<ActionError | null>(null)

const copiedId = ref<string | null>(null)
const copyFeedback = ref('')
let copyTimer: number | null = null

const items = computed(() => pageData.value?.items ?? [])
const total = computed(() => pageData.value?.total ?? 0)
const pageSize = computed(() => pageData.value?.size ?? PAGE_SIZE)
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))
const pageOutOfRange = computed(
  () => loadedOnce.value && page.value > 1 && page.value > totalPages.value,
)
const hasActiveFilter = computed(() => q.value !== '')
const hasFilterInput = computed(() => filterForm.q.trim() !== '' || hasActiveFilter.value)

const pageNumbers = computed<number[]>(() => {
  const pages = totalPages.value
  if (pages <= 7) return Array.from({ length: pages }, (_, index) => index + 1)
  const current = Math.min(page.value, pages)
  const start = Math.max(1, Math.min(current - 2, pages - 4))
  const numbers: number[] = []
  for (let offset = 0; offset < 5; offset += 1) numbers.push(start + offset)
  return numbers
})

const uploadErrorText = computed(() => (uploadErrorKey.value ? t(uploadErrorKey.value) : null))

const deleteDialogVisible = computed({
  get: () => pendingDelete.value !== null,
  set: (value: boolean) => {
    if (!value && !deleting.value) pendingDelete.value = null
  },
})

function parseQuery(raw: LocationQuery): AppliedFilters {
  const pageRaw = Array.isArray(raw.page) ? raw.page[0] : raw.page
  const pageValue = typeof pageRaw === 'string' && /^\d+$/.test(pageRaw) ? Number(pageRaw) : 1
  const safePage = Number.isSafeInteger(pageValue) && pageValue >= 1 ? pageValue : 1

  const qRaw = Array.isArray(raw.q) ? raw.q[0] : raw.q
  const safeQ = typeof qRaw === 'string' ? qRaw.trim().slice(0, 100) : ''
  return { page: safePage, q: safeQ }
}

function buildQuery(next: AppliedFilters): Record<string, string> {
  const query: Record<string, string> = {}
  if (next.q) query.q = next.q
  if (next.page > 1) query.page = String(next.page)
  return query
}

function normalizeQuery(raw: LocationQuery): string {
  const pairs: Array<[string, string]> = []
  for (const key of ['q', 'page']) {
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
  filterForm.q = parsed.q
}

async function loadMedia(): Promise<void> {
  const token = auth.token
  if (!token) return
  const seq = ++requestSeq
  loading.value = true
  loadError.value = null
  try {
    const result = await listMedia(
      { page: page.value, size: PAGE_SIZE, folder: folder.value, q: q.value || undefined },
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
  () => (route.name === 'media' ? JSON.stringify(buildQuery(parseQuery(route.query))) : null),
  (key) => {
    if (key === null) return
    applyAppliedState()
    void loadMedia()
  },
  { immediate: true },
)

async function navigateTo(next: AppliedFilters): Promise<void> {
  const query = buildQuery(next)
  if (normalizeQuery(route.query) === normalizeQuery(query)) {
    applyAppliedState()
    await loadMedia()
    return
  }
  await router.replace({ name: 'media', query })
}

function submitFilters(): void {
  void navigateTo({ page: 1, q: filterForm.q.trim().slice(0, 100) })
}

function handleKeywordClear(): void {
  filterForm.q = ''
  submitFilters()
}

function resetFilters(): void {
  filterForm.q = ''
  void navigateTo({ page: 1, q: '' })
}

function changePage(target: number): void {
  if (loading.value || target < 1 || target > totalPages.value || target === page.value) return
  window.scrollTo({ top: 0 })
  void navigateTo({ page: target, q: q.value })
}

function revokePreview(): void {
  if (previewUrl.value) {
    URL.revokeObjectURL(previewUrl.value)
    previewUrl.value = null
  }
}

function clearSelectedFile(): void {
  selectedFile.value = null
  uploadErrorKey.value = null
  uploadErrorMeta.value = null
  revokePreview()
  if (fileInput.value) fileInput.value.value = ''
}

function handleFileChange(event: Event): void {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0] ?? null
  uploadErrorKey.value = null
  uploadErrorMeta.value = null
  uploadSuccess.value = ''
  revokePreview()
  if (!file) {
    selectedFile.value = null
    return
  }
  const looksLikePngOrJpeg =
    ALLOWED_TYPES.has(file.type) ||
    (file.type === '' && /\.(png|jpe?g)$/i.test(file.name))
  if (!looksLikePngOrJpeg) {
    selectedFile.value = null
    input.value = ''
    uploadErrorKey.value = 'media.upload.errors.invalidType'
    return
  }
  if (file.size > MAX_UPLOAD_BYTES) {
    selectedFile.value = null
    input.value = ''
    uploadErrorKey.value = 'media.upload.errors.tooLarge'
    return
  }
  selectedFile.value = file
  previewUrl.value = URL.createObjectURL(file)
}

function mapUploadError(error: unknown): void {
  if (error instanceof ApiError) {
    uploadErrorMeta.value = { code: error.code, requestId: error.requestId }
    if (error.code === 'INVALID_IMAGE') {
      uploadErrorKey.value = 'media.upload.errors.invalidImage'
      return
    }
    if (error.code === 'FILE_TOO_LARGE') {
      uploadErrorKey.value = 'media.upload.errors.fileTooLarge'
      return
    }
    if (error.code === 'NETWORK_ERROR') {
      uploadErrorKey.value = 'errors.network'
      return
    }
    if (error.code === 'TIMEOUT') {
      uploadErrorKey.value = 'errors.timeout'
      return
    }
  }
  uploadErrorKey.value = 'media.upload.errors.uploadFailed'
}

async function uploadSelected(): Promise<void> {
  const token = auth.token
  const file = selectedFile.value
  if (!token || !file || uploading.value) return
  uploading.value = true
  uploadErrorKey.value = null
  uploadErrorMeta.value = null
  uploadSuccess.value = ''
  deleteSuccess.value = ''
  actionError.value = null
  try {
    const uploaded = await uploadMedia(file, token, folder.value || 'OTHER')
    uploadSuccess.value = t('media.upload.success', { name: uploaded.originalName })
    clearSelectedFile()
    filterForm.q = ''
    await navigateTo({ page: 1, q: '' })
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return
    mapUploadError(error)
  } finally {
    uploading.value = false
  }
}

function formatBytes(bytes: number): string {
  const formatter = new Intl.NumberFormat(locale.value, { maximumFractionDigits: 1 })
  if (bytes < 1024) return `${formatter.format(bytes)} B`
  const kb = bytes / 1024
  if (kb < 1024) return `${formatter.format(kb)} KiB`
  return `${formatter.format(kb / 1024)} MiB`
}

async function writeClipboard(text: string): Promise<boolean> {
  try {
    if (navigator.clipboard && window.isSecureContext) {
      await navigator.clipboard.writeText(text)
      return true
    }
  } catch {
    // Fall back to a temporary textarea below.
  }
  try {
    const textarea = document.createElement('textarea')
    textarea.value = text
    textarea.setAttribute('readonly', '')
    textarea.style.position = 'fixed'
    textarea.style.opacity = '0'
    document.body.appendChild(textarea)
    textarea.select()
    const ok = document.execCommand('copy')
    textarea.remove()
    return ok
  } catch {
    return false
  }
}

async function copyUrl(media: Media): Promise<void> {
  if (copyTimer !== null) {
    window.clearTimeout(copyTimer)
    copyTimer = null
  }
  const ok = await writeClipboard(media.url)
  if (ok) {
    copiedId.value = media.id
    copyFeedback.value = t('media.list.item.actions.copied')
    copyTimer = window.setTimeout(() => {
      copyTimer = null
      if (copiedId.value === media.id) copiedId.value = null
    }, 2500)
  } else {
    copiedId.value = null
    copyFeedback.value = t('media.list.item.actions.copyFailed')
  }
}

function requestDelete(media: Media): void {
  if (deleting.value) return
  actionError.value = null
  deleteSuccess.value = ''
  pendingDelete.value = media
}

async function performDelete(): Promise<void> {
  const media = pendingDelete.value
  const token = auth.token
  if (!media || !token || deleting.value) return
  deleting.value = true
  actionError.value = null
  deleteSuccess.value = ''
  try {
    await deleteMedia(media.id, token)
    deleteSuccess.value = t('media.delete.success', { name: media.originalName })
    pendingDelete.value = null
    if (items.value.length === 1 && page.value > 1) {
      await navigateTo({ page: page.value - 1, q: q.value })
    } else {
      await loadMedia()
    }
  } catch (error) {
    pendingDelete.value = null
    if (error instanceof ApiError && error.status === 401) return
    if (error instanceof ApiError && error.code === 'MEDIA_IN_USE') {
      actionError.value = { kind: 'in-use', media }
      return
    }
    if (error instanceof ApiError && (error.code === 'MEDIA_NOT_FOUND' || error.status === 404)) {
      actionError.value = { kind: 'not-found', media }
      await loadMedia()
      return
    }
    actionError.value = { kind: 'other', media, error }
  } finally {
    deleting.value = false
  }
}

function retryDelete(): void {
  const failed = actionError.value
  if (!failed || failed.kind !== 'other') return
  requestDelete(failed.media)
}

function dismissActionError(): void {
  actionError.value = null
}

onMounted(() => {
  void nextTick(() => {
    headingRef.value?.focus({ preventScroll: true })
  })
})

onBeforeUnmount(() => {
  revokePreview()
  if (copyTimer !== null) window.clearTimeout(copyTimer)
})
</script>

<template>
  <div class="media-page">
    <header class="page-head">
      <p class="page-eyebrow">{{ t('media.eyebrow') }}</p>
      <h1 ref="headingRef" class="page-title" tabindex="-1">{{ t('media.title') }}</h1>
      <p class="page-subtitle">{{ t('media.subtitle') }}</p>
    </header>

    <nav class="folders" :aria-label="t('folders.label')">
      <button type="button" :aria-pressed="!folder" @click="openFolder('')">{{ t('folders.all') }}</button>
      <button v-for="key in folders" :key="key" type="button" :aria-pressed="folder === key" @click="openFolder(key)">
        <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true"><path fill="currentColor" d="M2 5q0-2 2-2h5l3 3h8q2 0 2 2v1H2zm0 5h20v9q0 2-2 2H4q-2 0-2-2z" /></svg>
        {{ t(`folders.${key}`) }}
      </button>
    </nav>
    <p v-if="moveFailed" role="alert">{{ t('folders.failed') }}</p>
    <el-card class="glass-card upload-card" shadow="never">
      <section class="upload-section" aria-labelledby="media-upload-title">
        <div class="section-head">
          <h2 id="media-upload-title" class="section-title">{{ t('media.upload.title') }}</h2>
          <p class="section-hint">{{ t('media.upload.hint') }}</p>
        </div>

        <p class="public-notice">
          <el-icon :size="16" aria-hidden="true">
            <InfoFilled />
          </el-icon>
          <span>{{ t('media.upload.publicNotice') }}</span>
        </p>

        <div class="upload-form">
          <input
            id="media-file-input"
            ref="fileInput"
            class="sr-only"
            type="file"
            accept="image/png,image/jpeg"
            :aria-label="t('media.upload.chooseLabel')"
            :disabled="uploading"
            @change="handleFileChange"
          />

          <div class="upload-pick">
            <label class="upload-pick__button" for="media-file-input">
              {{ selectedFile ? t('media.upload.changeButton') : t('media.upload.chooseButton') }}
            </label>
            <p v-if="selectedFile" class="upload-pick__file">
              {{ t('media.upload.selectedFile', { name: selectedFile.name }) }}
              <span class="upload-pick__size">{{ formatBytes(selectedFile.size) }}</span>
            </p>
            <p v-else class="upload-pick__file upload-pick__file--empty">
              {{ t('media.upload.noFile') }}
            </p>
          </div>

          <div v-if="selectedFile" class="upload-preview">
            <img
              v-if="previewUrl"
              :src="previewUrl"
              :alt="selectedFile.name"
              class="upload-preview__image"
            />
            <button
              type="button"
              class="upload-remove"
              :disabled="uploading"
              :aria-label="t('media.upload.removeFile')"
              @click="clearSelectedFile"
            >
              {{ t('media.upload.removeFile') }}
            </button>
          </div>

          <el-button
            type="primary"
            class="upload-button"
            :loading="uploading"
            :disabled="!selectedFile || uploading"
            :aria-busy="uploading"
            @click="uploadSelected"
          >
            <el-icon v-if="!uploading" aria-hidden="true">
              <Upload />
            </el-icon>
            <span>{{ uploading ? t('media.upload.uploading') : t('media.upload.upload') }}</span>
          </el-button>
        </div>

        <div v-if="uploadErrorText" class="upload-alert upload-alert--error" role="alert">
          <p class="upload-alert__title">{{ uploadErrorText }}</p>
          <dl v-if="uploadErrorMeta" class="upload-alert__meta">
            <div v-if="uploadErrorMeta.requestId">
              <dt>{{ t('common.requestId') }}</dt>
              <dd>{{ uploadErrorMeta.requestId }}</dd>
            </div>
            <div>
              <dt>{{ t('common.errorCode') }}</dt>
              <dd>{{ uploadErrorMeta.code }}</dd>
            </div>
          </dl>
          <div v-if="selectedFile" class="upload-alert__actions">
            <el-button
              size="small"
              class="upload-button"
              :loading="uploading"
              :disabled="uploading"
              @click="uploadSelected"
            >
              {{ t('common.retry') }}
            </el-button>
          </div>
        </div>

        <p v-if="uploadSuccess" class="status-banner status-banner--success" role="status">
          <el-icon :size="18" aria-hidden="true">
            <CircleCheck />
          </el-icon>
          <span>{{ uploadSuccess }}</span>
        </p>
      </section>
    </el-card>

    <el-card class="glass-card filter-card" shadow="never">
      <form
        class="filter-form"
        role="search"
        :aria-label="t('media.list.filtersLabel')"
        @submit.prevent="submitFilters"
      >
        <div class="filter-field">
          <label class="filter-label" for="media-filter-q">
            {{ t('media.list.searchLabel') }}
          </label>
          <el-input
            id="media-filter-q"
            v-model="filterForm.q"
            class="filter-control"
            name="q"
            size="large"
            maxlength="100"
            clearable
            autocomplete="off"
            :prefix-icon="Search"
            :placeholder="t('media.list.searchPlaceholder')"
            @keydown.enter.prevent="submitFilters"
            @clear="handleKeywordClear"
          />
        </div>
        <div class="filter-actions">
          <el-button type="primary" native-type="submit" class="filter-action">
            <el-icon aria-hidden="true">
              <Search />
            </el-icon>
            <span>{{ t('media.list.search') }}</span>
          </el-button>
          <el-button class="filter-action" :disabled="!hasFilterInput" @click="resetFilters">
            <el-icon aria-hidden="true">
              <Refresh />
            </el-icon>
            <span>{{ t('media.list.reset') }}</span>
          </el-button>
        </div>
      </form>
    </el-card>

    <ErrorNotice
      v-if="loadError"
      variant="panel"
      :error="loadError"
      :title="t('media.list.error.title')"
      :description="t('media.list.error.description')"
      show-retry
      :retrying="loading"
      :retry-label="t('common.retry')"
      @retry="loadMedia"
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
      <p class="state-title">{{ t('media.list.loading') }}</p>
    </div>

    <template v-else-if="pageData">
      <div class="list-summary">
        <p class="list-count" role="status" aria-live="polite">
          {{ t('media.list.summary', { total }) }}
        </p>
        <p v-if="loading" class="list-refreshing" role="status" aria-live="polite">
          <el-icon class="spin" :size="16" aria-hidden="true">
            <Loading />
          </el-icon>
          <span>{{ t('media.list.refreshing') }}</span>
        </p>
        <p class="copy-feedback" role="status" aria-live="polite">{{ copyFeedback }}</p>
      </div>

      <p v-if="deleteSuccess" class="status-banner status-banner--success" role="status">
        <el-icon :size="18" aria-hidden="true">
          <CircleCheck />
        </el-icon>
        <span>{{ deleteSuccess }}</span>
      </p>

      <div
        v-if="actionError && actionError.kind === 'in-use'"
        class="action-alert"
        role="alert"
      >
        <p class="action-alert__title">{{ t('media.delete.inUseTitle') }}</p>
        <p class="action-alert__description">{{ t('media.delete.inUseDescription') }}</p>
        <p class="action-alert__item">{{ actionError.media.originalName }}</p>
        <div class="action-alert__actions">
          <el-button class="state-action" size="small" @click="dismissActionError">
            {{ t('media.picker.close') }}
          </el-button>
        </div>
      </div>

      <div
        v-else-if="actionError && actionError.kind === 'not-found'"
        class="action-alert"
        role="alert"
      >
        <p class="action-alert__title">{{ t('media.delete.notFoundTitle') }}</p>
        <p class="action-alert__description">{{ t('media.delete.notFoundDescription') }}</p>
        <div class="action-alert__actions">
          <el-button class="state-action" size="small" @click="dismissActionError">
            {{ t('media.picker.close') }}
          </el-button>
        </div>
      </div>

      <ErrorNotice
        v-else-if="actionError && actionError.kind === 'other'"
        variant="panel"
        :error="actionError.error"
        :title="t('media.delete.errorTitle')"
        :description="t('media.delete.errorDescription')"
        show-retry
        :retrying="deleting"
        :retry-label="t('common.retry')"
        @retry="retryDelete"
      />

      <div v-if="items.length === 0" class="state-panel glass-surface" role="status">
        <template v-if="pageOutOfRange">
          <h2 class="state-title">{{ t('media.list.outOfRange.title') }}</h2>
          <p class="state-description">{{ t('media.list.outOfRange.description') }}</p>
          <el-button type="primary" class="state-action" @click="changePage(1)">
            {{ t('media.list.outOfRange.action') }}
          </el-button>
        </template>
        <template v-else-if="hasActiveFilter">
          <h2 class="state-title">{{ t('media.list.emptyFiltered.title') }}</h2>
          <p class="state-description">{{ t('media.list.emptyFiltered.description') }}</p>
          <el-button type="primary" class="state-action" @click="resetFilters">
            {{ t('media.list.emptyFiltered.action') }}
          </el-button>
        </template>
        <template v-else>
          <h2 class="state-title">{{ t('media.list.empty.title') }}</h2>
          <p class="state-description">{{ t('media.list.empty.description') }}</p>
        </template>
      </div>

      <template v-else>
        <ul class="media-grid" :class="{ 'is-refreshing': loading }" :aria-busy="loading">
          <li v-for="media in items" :key="media.id" class="media-item glass-surface">
            <a
              class="media-item__thumb"
              :href="media.url"
              target="_blank"
              rel="noopener noreferrer"
              :aria-label="t('media.list.item.actions.viewAria', { name: media.originalName })"
            >
              <img
                :src="media.url"
                :alt="media.originalName"
                loading="lazy"
                decoding="async"
                :width="media.width"
                :height="media.height"
              />
            </a>
            <div class="media-item__body">
              <h2 class="media-item__name">{{ media.originalName }}</h2>
              <label class="move-folder">{{ t('folders.move') }}
                <select :value="media.folder" @change="moveItem(media,$event)">
                  <option v-for="key in folders" :key="key" :value="key">{{ t(`folders.${key}`) }}</option>
                </select>
              </label>
              <dl class="media-meta">
                <div class="media-meta__row">
                  <dt>{{ t('media.list.item.dimensions') }}</dt>
                  <dd class="numeric">
                    {{
                      t('media.list.item.pixelUnit', {
                        width: media.width,
                        height: media.height,
                      })
                    }}
                  </dd>
                </div>
                <div class="media-meta__row">
                  <dt>{{ t('media.list.item.size') }}</dt>
                  <dd class="numeric">{{ formatBytes(media.sizeBytes) }}</dd>
                </div>
                <div class="media-meta__row">
                  <dt>{{ t('media.list.item.createdAt') }}</dt>
                  <dd class="numeric">{{ formatDateTime(media.createdAt) }}</dd>
                </div>
                <div class="media-meta__row">
                  <dt>{{ t('media.list.item.url') }}</dt>
                  <dd class="mono media-url" :title="media.url">{{ media.url }}</dd>
                </div>
              </dl>
              <div class="media-item__actions">
                <el-button
                  type="primary"
                  plain
                  class="item-action"
                  :aria-label="t('media.list.item.actions.copyAria', { name: media.originalName })"
                  @click="copyUrl(media)"
                >
                  <el-icon v-if="copiedId !== media.id" aria-hidden="true">
                    <CopyDocument />
                  </el-icon>
                  <el-icon v-else aria-hidden="true">
                    <CircleCheck />
                  </el-icon>
                  <span>{{
                    copiedId === media.id
                      ? t('media.list.item.actions.copied')
                      : t('media.list.item.actions.copy')
                  }}</span>
                </el-button>
                <a
                  class="item-action item-link"
                  :href="media.url"
                  target="_blank"
                  rel="noopener noreferrer"
                  :aria-label="t('media.list.item.actions.viewAria', { name: media.originalName })"
                >
                  <el-icon aria-hidden="true">
                    <View />
                  </el-icon>
                  <span>{{ t('media.list.item.actions.view') }}</span>
                </a>
                <el-button
                  type="danger"
                  plain
                  class="item-action"
                  :disabled="deleting"
                  :aria-label="t('media.list.item.actions.deleteAria', { name: media.originalName })"
                  @click="requestDelete(media)"
                >
                  <el-icon aria-hidden="true">
                    <Delete />
                  </el-icon>
                  <span>{{ t('media.list.item.actions.delete') }}</span>
                </el-button>
              </div>
            </div>
          </li>
        </ul>

        <nav
          v-if="total > 0 && !pageOutOfRange"
          class="pagination"
          :aria-label="t('media.list.pagination.label')"
        >
          <div class="pagination__pager">
            <el-button
              class="page-button"
              :disabled="loading || page <= 1"
              @click="changePage(page - 1)"
            >
              {{ t('media.list.pagination.previous') }}
            </el-button>
            <el-button
              v-for="number in pageNumbers"
              :key="number"
              class="page-button page-number"
              :class="{ 'is-current': number === page }"
              :aria-current="number === page ? 'page' : undefined"
              :aria-label="t('media.list.pagination.pageInfo', { page: number, pages: totalPages })"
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
              {{ t('media.list.pagination.next') }}
            </el-button>
          </div>
          <p class="pagination__info">
            {{ t('media.list.pagination.pageInfo', { page, pages: totalPages }) }}
          </p>
        </nav>
      </template>
    </template>

    <ConfirmDialog
      v-model="deleteDialogVisible"
      :title="t('media.delete.confirmTitle')"
      :message="
        t('media.delete.confirmMessage', {
          name: pendingDelete?.originalName ?? '',
        })
      "
      :hint="t('media.delete.confirmHint')"
      :confirm-text="deleting ? t('media.list.item.actions.deleting') : t('media.delete.confirm')"
      :cancel-text="t('media.delete.cancel')"
      tone="danger"
      :loading="deleting"
      @confirm="performDelete"
    />
  </div>
</template>

<style scoped>
.folders {display:flex;gap:10px;flex-wrap:wrap}
.folders button,.move-folder select {display:inline-flex;align-items:center;gap:8px;background:var(--el-bg-color);color:var(--ink);border:1px solid var(--el-border-color);border-radius:8px;padding:10px 14px;font:inherit;cursor:pointer}
.folders button[aria-pressed=true],.folders button:hover {color:var(--el-color-primary);border-color:currentColor;background:var(--el-color-primary-light-9)}
.move-folder {display:flex;align-items:center;gap:8px;color:var(--muted);font-size:13px}
.move-folder select {padding:5px 8px}
.media-page {
  display: flex;
  flex-direction: column;
  gap: clamp(1rem, 2.5vw, 1.5rem);
}

.page-head {
  display: flex;
  flex-direction: column;
  gap: 0.45rem;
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

.upload-section {
  display: flex;
  flex-direction: column;
  gap: 0.875rem;
  min-width: 0;
}

.section-head {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
}

.section-title {
  font-size: 1.25rem;
  line-height: 1.35;
}

.section-hint {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.65;
}

.public-notice {
  display: flex;
  align-items: flex-start;
  gap: 0.5rem;
  padding: 0.625rem 0.875rem;
  border: 1px solid color-mix(in srgb, var(--accent) 30%, transparent);
  border-radius: 0.875rem;
  background-color: color-mix(in srgb, var(--accent) 8%, var(--paper));
  color: var(--ink);
  font-size: 0.875rem;
  line-height: 1.6;
}

.public-notice .el-icon {
  flex: none;
  margin-top: 0.15rem;
  color: var(--accent);
}

.upload-form {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.75rem 1rem;
}

.upload-pick {
  display: flex;
  flex: 1 1 16rem;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.5rem 0.75rem;
  min-width: 0;
}

.upload-pick__button {
  display: inline-flex;
  align-items: center;
  min-height: 2.75rem;
  padding: 0 1rem;
  border: 1px solid color-mix(in srgb, var(--accent) 45%, var(--edge));
  border-radius: 999px;
  background-color: color-mix(in srgb, var(--accent) 8%, transparent);
  color: var(--accent);
  font-size: 0.9375rem;
  font-weight: 600;
  cursor: pointer;
  transition:
    border-color var(--duration) ease,
    background-color var(--duration) ease;
}

.upload-pick__button:hover {
  border-color: var(--accent);
  background-color: color-mix(in srgb, var(--accent) 16%, transparent);
}

.upload-pick__file {
  flex: 1 1 8rem;
  min-width: 0;
  color: var(--ink);
  font-size: 0.875rem;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.upload-pick__file--empty {
  color: var(--muted);
}

.upload-pick__size {
  display: inline-block;
  margin-left: 0.375rem;
  color: var(--muted);
  font-variant-numeric: tabular-nums;
}

.upload-preview {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.5rem;
}

.upload-preview__image {
  width: 4.5rem;
  height: 4.5rem;
  border: 1px solid var(--edge);
  border-radius: 0.75rem;
  background-color: color-mix(in srgb, var(--ink) 4%, var(--paper));
  object-fit: contain;
}

.upload-remove {
  min-height: 2.75rem;
  padding: 0 0.875rem;
  border: 1px solid var(--edge);
  border-radius: 999px;
  background-color: transparent;
  color: var(--muted);
  font-size: 0.875rem;
  cursor: pointer;
}

.upload-remove:hover {
  border-color: var(--danger);
  color: var(--danger);
}

.upload-remove:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: 2px;
}

.upload-button {
  min-height: 2.75rem;
  margin-left: 0;
  padding: 0 1.125rem;
  border-radius: 999px;
}

.upload-button :deep(.el-icon) {
  margin-right: 0.35rem;
}

.upload-alert,
.action-alert {
  display: flex;
  flex-direction: column;
  gap: 0.375rem;
  padding: 0.875rem 1rem;
  border: 1px solid color-mix(in srgb, var(--danger) 35%, transparent);
  border-radius: 0.875rem;
  background-color: color-mix(in srgb, var(--danger) 8%, var(--paper));
  color: var(--ink);
}

.upload-alert__title,
.action-alert__title {
  color: var(--danger);
  font-size: 0.9375rem;
  font-weight: 600;
  line-height: 1.5;
}

.upload-alert__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 0.25rem 1.25rem;
  margin: 0;
  color: var(--muted);
  font-size: 0.875rem;
}

.upload-alert__meta div {
  display: flex;
  gap: 0.375rem;
  min-width: 0;
}

.upload-alert__meta dt {
  flex: none;
}

.upload-alert__meta dd {
  margin: 0;
  color: var(--ink);
  font-family: var(--mono);
  font-size: 0.8125rem;
  overflow-wrap: anywhere;
}

.upload-alert__actions,
.action-alert__actions {
  margin-top: 0.25rem;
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

.action-alert__description {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.6;
}

.action-alert__item {
  color: var(--ink);
  font-family: var(--mono);
  font-size: 0.8125rem;
  overflow-wrap: anywhere;
}

.filter-form {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 0.875rem 1rem;
}

.filter-field {
  display: flex;
  flex: 1 1 18rem;
  flex-direction: column;
  gap: 0.375rem;
  min-width: 0;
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

.filter-action,
.state-action,
.page-button {
  min-height: 2.75rem;
  border-radius: 999px;
}

.filter-action :deep(.el-icon),
.state-action :deep(.el-icon) {
  margin-right: 0.35rem;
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
.list-refreshing,
.copy-feedback {
  color: var(--muted);
  font-size: 0.9375rem;
  line-height: 1.5;
}

.list-refreshing {
  display: inline-flex;
  align-items: center;
  gap: 0.375rem;
}

.copy-feedback {
  margin-left: auto;
  font-size: 0.875rem;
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
  margin-top: 0.25rem;
}

.media-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 1rem;
  margin: 0;
  padding: 0;
  list-style: none;
  transition: opacity var(--duration) ease;
}

.media-grid.is-refreshing {
  opacity: 0.65;
}

@media (min-width: 48rem) {
  .media-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (min-width: 64rem) {
  .media-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

.media-item {
  display: flex;
  flex-direction: column;
  min-width: 0;
  overflow: hidden;
}

.media-item__thumb {
  display: grid;
  height: 11rem;
  overflow: hidden;
  place-items: center;
  border-bottom: 1px solid color-mix(in srgb, var(--edge) 70%, transparent);
  background-color: color-mix(in srgb, var(--ink) 4%, var(--paper));
}

.media-item__thumb:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: -3px;
}

.media-item__thumb img {
  width: 100%;
  height: 100%;
  object-fit: contain;
}

.media-item__body {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 0.625rem;
  padding: 0.875rem;
  min-width: 0;
}

.media-item__name {
  font-size: 1rem;
  line-height: 1.45;
  overflow-wrap: anywhere;
}

.media-meta {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 0.25rem;
  margin: 0;
}

.media-meta__row {
  display: grid;
  grid-template-columns: minmax(4.5rem, 6rem) minmax(0, 1fr);
  gap: 0.25rem 0.5rem;
  align-items: baseline;
}

.media-meta__row dt {
  color: var(--muted);
  font-size: 0.8125rem;
  line-height: 1.5;
}

.media-meta__row dd {
  margin: 0;
  color: var(--ink);
  font-size: 0.875rem;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.numeric {
  font-variant-numeric: tabular-nums;
}

.mono {
  font-family: var(--mono);
  font-size: 0.75rem;
}

.media-url {
  display: -webkit-box;
  overflow: hidden;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  line-clamp: 2;
}

.media-item__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  padding-top: 0.25rem;
}

.item-action {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 2.75rem;
  margin-left: 0;
  padding: 0 0.875rem;
  border-radius: 999px;
  font-size: 0.875rem;
}

.item-action :deep(.el-icon),
.item-action .el-icon {
  margin-right: 0.3rem;
}

.item-link {
  border: 1px solid color-mix(in srgb, var(--accent) 40%, var(--edge));
  background-color: color-mix(in srgb, var(--accent) 8%, transparent);
  color: var(--accent);
  font-weight: 600;
  text-decoration: none;
  transition:
    background-color var(--duration) ease,
    border-color var(--duration) ease;
}

.item-link:hover {
  border-color: var(--accent);
  background-color: color-mix(in srgb, var(--accent) 16%, transparent);
}

.item-link:focus-visible {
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
  animation: media-spin 1s linear infinite;
}

@keyframes media-spin {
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
  .filter-field {
    flex: 1 1 100%;
  }

  .filter-actions {
    width: 100%;
  }

  .filter-actions :deep(.el-button) {
    flex: 1 1 auto;
  }

  .upload-form {
    align-items: stretch;
  }

  .upload-button {
    width: 100%;
  }

  .media-item__actions :deep(.el-button),
  .media-item__actions .item-link {
    flex: 1 1 auto;
  }
}
</style>
