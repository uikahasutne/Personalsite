<script setup lang="ts">
import { computed, onBeforeUnmount, ref, useId, watch } from 'vue'
import { ElDialog } from 'element-plus'
import { Check, Refresh, Search, Upload } from '@element-plus/icons-vue'

import { ApiError } from '@/api/http'
import {
  folders, type Folder,
  listMedia,
  uploadMedia,
  type Media,
  type MediaPage,
} from '@/api/media'
import ErrorNotice from '@/components/common/ErrorNotice.vue'
import { useI18n, type MessageKey } from '@/i18n'
import { useAuthStore } from '@/stores/auth'

const props = withDefaults(
  defineProps<{
    modelValue: string
    fieldLabel?: string
    inline?: boolean
    uploadFolder?: Folder
  }>(),
  {
    fieldLabel: '',
  },
)

const emit = defineEmits<{
  open: []
  'update:modelValue': [value: string]
  /** Emitted with the picked media metadata so callers can read dimensions. */
  select: [media: Media]
}>()

const PAGE_SIZE = 12
const MAX_UPLOAD_BYTES = 8 * 1024 * 1024
const ALLOWED_TYPES = new Set(['image/png', 'image/jpeg'])

const { t, formatDateTime } = useI18n()
const auth = useAuthStore()
const uid = useId()
const searchInputId = `picker-search-${uid}`
const uploadInputId = `picker-upload-${uid}`

const dialogOpen = ref(false)
const loading = ref(false)
const loadedOnce = ref(false)
const loadError = ref<unknown>(null)
const pageData = ref<MediaPage | null>(null)
const page = ref(1)
const appliedQ = ref('')
const searchInput = ref('')
let requestSeq = 0

const fileInput = ref<HTMLInputElement | null>(null)
const selectedFile = ref<File | null>(null)
const uploadPreviewUrl = ref<string | null>(null)
const uploading = ref(false)
const uploadErrorKey = ref<MessageKey | null>(null)
const uploadSuccess = ref('')

const items = computed(() => pageData.value?.items ?? [])
const total = computed(() => pageData.value?.total ?? 0)
const pageSize = computed(() => pageData.value?.size ?? PAGE_SIZE)
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))

const openAria = computed(() =>
  props.fieldLabel ? `${props.fieldLabel} · ${t('media.picker.open')}` : t('media.picker.open'),
)
const changeAria = computed(() =>
  props.fieldLabel ? `${props.fieldLabel} · ${t('media.picker.change')}` : t('media.picker.change'),
)
const clearAria = computed(() =>
  props.fieldLabel ? `${props.fieldLabel} · ${t('media.picker.clear')}` : t('media.picker.clearAria'),
)

const folder = ref<Folder | ''>('')
function openDialog(): void {
  emit('open')
  dialogOpen.value = true
}

function revokePreview(): void {
  if (uploadPreviewUrl.value) {
    URL.revokeObjectURL(uploadPreviewUrl.value)
    uploadPreviewUrl.value = null
  }
}

async function loadPage(): Promise<void> {
  const token = auth.token
  if (!token) return
  const seq = ++requestSeq
  loading.value = true
  loadError.value = null
  try {
    const result = await listMedia(
      { page: page.value, size: PAGE_SIZE, folder:folder.value, q: appliedQ.value || undefined },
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

function submitSearch(): void {
  appliedQ.value = searchInput.value.trim().slice(0, 100)
  page.value = 1
  void loadPage()
}

function changePage(target: number): void {
  if (loading.value || target < 1 || target > totalPages.value || target === page.value) return
  page.value = target
  void loadPage()
}

function choose(media: Media): void {
  emit('update:modelValue', media.url)
  emit('select', media)
  dialogOpen.value = false
}

function clearValue(): void {
  emit('update:modelValue', '')
}

function resetUploadState(): void {
  selectedFile.value = null
  uploadErrorKey.value = null
  revokePreview()
  if (fileInput.value) fileInput.value.value = ''
}

watch(dialogOpen, (open) => {
  if (!open) {
    resetUploadState()
    uploadSuccess.value = ''
    return
  }
  resetUploadState()
  uploadSuccess.value = ''
  searchInput.value = ''
  appliedQ.value = ''
  page.value = 1
  pageData.value = null
  loadedOnce.value = false
  void loadPage()
})

function handleFileChange(event: Event): void {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0] ?? null
  uploadErrorKey.value = null
  uploadSuccess.value = ''
  revokePreview()
  if (!file) {
    selectedFile.value = null
    return
  }
  if (!ALLOWED_TYPES.has(file.type)) {
    selectedFile.value = null
    input.value = ''
    uploadErrorKey.value = 'media.picker.upload.invalidType'
    return
  }
  if (file.size > MAX_UPLOAD_BYTES) {
    selectedFile.value = null
    input.value = ''
    uploadErrorKey.value = 'media.picker.upload.tooLarge'
    return
  }
  selectedFile.value = file
  uploadPreviewUrl.value = URL.createObjectURL(file)
}

function mapUploadError(error: unknown): MessageKey {
  if (error instanceof ApiError) {
    if (error.code === 'INVALID_IMAGE') return 'media.upload.errors.invalidImage'
    if (error.code === 'FILE_TOO_LARGE') return 'media.upload.errors.fileTooLarge'
  }
  return 'media.picker.upload.failed'
}

async function uploadSelected(): Promise<void> {
  const token = auth.token
  const file = selectedFile.value
  if (!token || !file || uploading.value) return
  uploading.value = true
  uploadErrorKey.value = null
  uploadSuccess.value = ''
  try {
    const uploaded = await uploadMedia(file, token, folder.value || props.uploadFolder || 'OTHER')
    folder.value = uploaded.folder
    uploadSuccess.value = t('media.picker.upload.success', { name: uploaded.originalName })
    resetUploadState()
    appliedQ.value = ''
    searchInput.value = ''
    page.value = 1
    await loadPage()
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return
    uploadErrorKey.value = mapUploadError(error)
  } finally {
    uploading.value = false
  }
}

onBeforeUnmount(revokePreview)
</script>

<template>
  <div class="media-picker">
    <el-button v-if="inline" plain @click="openDialog">{{ t('folders.insert') }}</el-button>
    <div v-else class="media-picker__value" :class="{ 'has-image': modelValue !== '' }">
      <div class="media-picker__preview">
        <img
          v-if="modelValue"
          :src="modelValue"
          :alt="fieldLabel || t('media.picker.current')"
          class="media-picker__image"
        />
        <span v-else class="media-picker__empty">{{ t('media.picker.emptyValue') }}</span>
      </div>
      <div class="media-picker__details">
        <p v-if="modelValue" class="media-picker__url">{{ modelValue }}</p>
        <p v-else class="media-picker__hint">{{ t('media.picker.emptyValue') }}</p>
        <div class="media-picker__actions">
          <el-button
            type="primary"
            plain
            class="media-picker__button"
            :aria-label="modelValue ? changeAria : openAria"
            @click="openDialog"
          >
            {{ modelValue ? t('media.picker.change') : t('media.picker.open') }}
          </el-button>
          <el-button
            v-if="modelValue"
            class="media-picker__button"
            :aria-label="clearAria"
            @click="clearValue"
          >
            {{ t('media.picker.clear') }}
          </el-button>
        </div>
      </div>
    </div>

    <el-dialog append-to-body
      v-model="dialogOpen"
      :title="t('media.picker.dialogTitle')"
      width="min(58rem, calc(100vw - 2rem))"
      align-center
      class="media-picker-dialog"
    >
      <div class="picker-body">
        <p class="picker-description">{{ t('media.picker.dialogDescription') }}</p>
        <div class="picker-toolbar">
          <select v-model="folder" :aria-label="t('folders.label')" @change="submitSearch">
            <option value="">{{ t('folders.all') }}</option>
            <option v-for="key in folders" :key="key" :value="key">{{ t(`folders.${key}`) }}</option>
          </select>
          <form class="picker-search" role="search" @submit.prevent="submitSearch">
            <label class="sr-only" :for="searchInputId">
              {{ t('media.picker.searchLabel') }}
            </label>
            <el-input
              :id="searchInputId"
              v-model="searchInput"
              size="large"
              maxlength="100"
              clearable
              :prefix-icon="Search"
              :placeholder="t('media.picker.searchPlaceholder')"
              @keydown.enter.prevent="submitSearch"
            />
            <el-button type="primary" native-type="submit" class="picker-button">
              <el-icon aria-hidden="true">
                <Search />
              </el-icon>
              <span>{{ t('media.picker.search') }}</span>
            </el-button>
          </form>

          <div class="picker-upload">
            <input
              ref="fileInput"
              :id="uploadInputId"
              class="sr-only"
              type="file"
              accept="image/png,image/jpeg"
              :aria-label="t('media.picker.upload.choose')"
              @change="handleFileChange"
            />
            <label class="picker-upload__label" :for="uploadInputId">
              {{ t('media.picker.upload.choose') }}
            </label>
            <p v-if="selectedFile" class="picker-upload__file">{{ selectedFile.name }}</p>
            <el-button
              type="primary"
              class="picker-button"
              :loading="uploading"
              :disabled="!selectedFile || uploading"
              :aria-busy="uploading"
              @click="uploadSelected"
            >
              <el-icon v-if="!uploading" aria-hidden="true">
                <Upload />
              </el-icon>
              <span>{{
                uploading ? t('media.picker.upload.uploading') : t('media.picker.upload.upload')
              }}</span>
            </el-button>
          </div>
        </div>

        <p v-if="uploadErrorKey" class="picker-alert picker-alert--error" role="alert">
          {{ t(uploadErrorKey) }}
        </p>
        <p v-if="uploadSuccess" class="picker-alert picker-alert--success" role="status">
          {{ uploadSuccess }}
        </p>

        <ErrorNotice
          v-if="loadError"
          :error="loadError"
          :title="t('media.picker.error.title')"
          :description="t('media.picker.error.description')"
          show-retry
          :retrying="loading"
          :retry-label="t('common.retry')"
          @retry="loadPage"
        />

        <div
          v-else-if="!loadedOnce && loading"
          class="picker-state"
          role="status"
          aria-live="polite"
        >
          <el-icon class="spin" :size="20" aria-hidden="true">
            <Refresh />
          </el-icon>
          <span>{{ t('media.picker.loading') }}</span>
        </div>

        <div v-else-if="loadedOnce && items.length === 0" class="picker-state" role="status">
          <p class="picker-state__title">{{ t('media.picker.empty.title') }}</p>
          <p class="picker-state__description">{{ t('media.picker.empty.description') }}</p>
        </div>

        <template v-else-if="pageData">
          <ul class="picker-grid" :class="{ 'is-loading': loading }" :aria-busy="loading">
            <li v-for="media in items" :key="media.id">
              <button
                type="button"
                class="picker-item"
                :class="{ 'is-selected': media.url === modelValue }"
                :aria-pressed="media.url === modelValue"
                :aria-label="t('media.picker.selectAria', { name: media.originalName })"
                @click="choose(media)"
              >
                <span class="picker-item__thumb">
                  <img
                    :src="media.url"
                    :alt="media.originalName"
                    loading="lazy"
                    decoding="async"
                  />
                  <span v-if="media.url === modelValue" class="picker-item__selected">
                    <el-icon :size="14" aria-hidden="true">
                      <Check />
                    </el-icon>
                    <span>{{ t('media.picker.selectedBadge') }}</span>
                  </span>
                </span>
                <span class="picker-item__name">{{ media.originalName }}</span>
                <span class="picker-item__meta">
                  {{ media.width }} × {{ media.height }} · {{ formatDateTime(media.createdAt) }}
                </span>
              </button>
            </li>
          </ul>

          <nav
            v-if="total > pageSize"
            class="picker-pagination"
            :aria-label="t('media.picker.dialogTitle')"
          >
            <el-button
              class="picker-button"
              :disabled="loading || page <= 1"
              @click="changePage(page - 1)"
            >
              {{ t('media.picker.previous') }}
            </el-button>
            <span class="picker-pagination__info">
              {{ t('media.picker.pageInfo', { page, pages: totalPages }) }}
            </span>
            <el-button
              class="picker-button"
              :disabled="loading || page >= totalPages"
              @click="changePage(page + 1)"
            >
              {{ t('media.picker.next') }}
            </el-button>
          </nav>
        </template>
      </div>

      <template #footer>
        <el-button class="picker-button" @click="dialogOpen = false">
          {{ t('media.picker.close') }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.media-picker {
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
  min-width: 0;
}

.media-picker__value {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.75rem;
  padding: 0.75rem;
  border: 1px solid var(--edge);
  border-radius: 0.875rem;
  background-color: color-mix(in srgb, var(--ink) 3%, var(--paper));
}

.media-picker__preview {
  display: grid;
  flex: none;
  width: 5rem;
  height: 5rem;
  overflow: hidden;
  place-items: center;
  border: 1px dashed var(--edge);
  border-radius: 0.75rem;
  background-color: color-mix(in srgb, var(--accent) 6%, var(--paper));
}

.media-picker__image {
  width: 100%;
  height: 100%;
  object-fit: contain;
}

.media-picker__empty {
  padding: 0.25rem;
  color: var(--muted);
  font-size: 0.8125rem;
  line-height: 1.4;
  text-align: center;
}

.media-picker__details {
  display: flex;
  flex: 1 1 12rem;
  flex-direction: column;
  gap: 0.5rem;
  min-width: 0;
}

.media-picker__url,
.media-picker__hint {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.media-picker__url {
  color: var(--ink);
  font-family: var(--mono);
  font-size: 0.8125rem;
}

.media-picker__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}

.media-picker__actions :deep(.el-button) {
  min-height: 2.75rem;
  margin-left: 0;
  padding: 0 1rem;
  border-radius: 999px;
}

.media-picker__button {
  min-height: 2.75rem;
  border-radius: 999px;
}

.picker-body {
  display: flex;
  flex-direction: column;
  gap: 1rem;
}

.picker-description {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.6;
}

.picker-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 0.75rem 1rem;
}

.picker-search {
  display: flex;
  flex: 1 1 18rem;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.5rem;
  min-width: 0;
}

.picker-search :deep(.el-input) {
  flex: 1 1 12rem;
  min-width: 0;
}

.picker-button {
  min-height: 2.75rem;
  margin-left: 0;
  border-radius: 999px;
}

.picker-button :deep(.el-icon) {
  margin-right: 0.35rem;
}

.picker-upload {
  display: flex;
  flex: 1 1 16rem;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.5rem;
  min-width: 0;
}

.picker-upload__label {
  display: inline-flex;
  align-items: center;
  min-height: 2.75rem;
  padding: 0 0.875rem;
  border: 1px solid var(--edge);
  border-radius: 999px;
  background-color: color-mix(in srgb, var(--ink) 3%, var(--paper));
  color: var(--ink);
  font-size: 0.9375rem;
  cursor: pointer;
}

.picker-upload__label:hover {
  border-color: var(--accent);
  color: var(--accent);
}

.sr-only:focus-visible + .picker-upload__label,
.picker-upload__label:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: 2px;
}

.picker-upload__file {
  flex: 1 1 6rem;
  min-width: 0;
  color: var(--muted);
  font-size: 0.875rem;
  overflow-wrap: anywhere;
}

.picker-alert {
  padding: 0.625rem 0.875rem;
  border-radius: 0.75rem;
  font-size: 0.875rem;
  line-height: 1.6;
}

.picker-alert--error {
  border: 1px solid color-mix(in srgb, var(--danger) 35%, transparent);
  background-color: color-mix(in srgb, var(--danger) 8%, var(--paper));
  color: var(--danger);
}

.picker-alert--success {
  border: 1px solid color-mix(in srgb, var(--accent) 35%, transparent);
  background-color: color-mix(in srgb, var(--accent) 10%, var(--paper));
  color: var(--ink);
}

.picker-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0.375rem;
  padding: 2rem 1rem;
  color: var(--muted);
  font-size: 0.9375rem;
  text-align: center;
}

.picker-state__title {
  color: var(--ink);
  font-family: var(--title);
  font-size: 1.125rem;
  font-weight: 600;
}

.picker-state__description {
  max-width: 28rem;
  font-size: 0.875rem;
  line-height: 1.6;
}

.picker-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(9.5rem, 1fr));
  gap: 0.75rem;
  max-height: min(52vh, 26rem);
  margin: 0;
  padding: 0.125rem;
  overflow-y: auto;
  list-style: none;
}

.picker-grid.is-loading {
  opacity: 0.65;
}

.picker-item {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  width: 100%;
  padding: 0.5rem;
  border: 1px solid var(--edge);
  border-radius: 0.875rem;
  background-color: color-mix(in srgb, var(--paper) 92%, var(--ink));
  color: var(--ink);
  font: inherit;
  text-align: left;
  cursor: pointer;
  transition:
    border-color var(--duration) ease,
    background-color var(--duration) ease;
}

.picker-item:hover {
  border-color: var(--accent);
}

.picker-item:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: 2px;
}

.picker-item.is-selected {
  border-color: var(--accent);
  background-color: color-mix(in srgb, var(--accent) 12%, var(--paper));
}

.picker-item__thumb {
  position: relative;
  display: grid;
  width: 100%;
  aspect-ratio: 4 / 3;
  overflow: hidden;
  place-items: center;
  border-radius: 0.625rem;
  background-color: color-mix(in srgb, var(--ink) 5%, var(--paper));
}

.picker-item__thumb img {
  width: 100%;
  height: 100%;
  object-fit: contain;
}

.picker-item__selected {
  position: absolute;
  right: 0.25rem;
  bottom: 0.25rem;
  display: inline-flex;
  align-items: center;
  gap: 0.25rem;
  padding: 0.125rem 0.5rem;
  border-radius: 999px;
  background-color: var(--accent);
  color: var(--on-accent);
  font-size: 0.75rem;
  font-weight: 600;
}

.picker-item__name {
  overflow: hidden;
  font-size: 0.875rem;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.picker-item__meta {
  color: var(--muted);
  font-size: 0.75rem;
  line-height: 1.4;
  overflow-wrap: anywhere;
}

.picker-pagination {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  gap: 0.5rem 0.75rem;
}

.picker-pagination__info {
  color: var(--muted);
  font-size: 0.875rem;
}

.spin {
  animation: picker-spin 1s linear infinite;
}

@keyframes picker-spin {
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
</style>
