<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElDialog, ElMessage, ElSwitch } from 'element-plus'
import { ArrowLeft, Loading, Plus } from '@element-plus/icons-vue'

import {
  createFeatureItem,
  getFeatureItem,
  listFeatureItems,
  updateFeatureItem,
  type FeatureCollection,
  type FeatureItemMap,
} from '@/api/features'
import { ApiError } from '@/api/http'
import ErrorNotice from '@/components/common/ErrorNotice.vue'
import ActionConfirmDialog from '@/components/taxonomy/ActionConfirmDialog.vue'
import MediaPicker from '@/components/settings/MediaPicker.vue'
import MarkdownWorkbench from '@/components/editor/MarkdownWorkbench.vue'
import FeatureTextarea from '@/components/features/FeatureTextarea.vue'
import {
  MAX_ALBUM_CHARS,
  MAX_CAPTION_CHARS,
  MAX_LONG_TEXT_CHARS,
  MAX_MOMENT_IMAGES,
  MAX_TITLE_CHARS,
  MAX_TECH_ITEM_CHARS,
  MAX_TECH_STACK,
  PLAY_STATUS_OPTIONS,
  PROJECT_STATUS_OPTIONS,
  classifyFeatureError,
  collectionFormFromItem,
  emptyCollectionForm,
  normalizeTechStack,
  validateCollectionForm,
  type CollectionFormState,
  type FormIssue,
} from '@/components/features/featureForm'
import { isFeatureCollection } from '@/components/features/featureList'
import { useUnsavedGuard } from '@/components/features/useUnsavedGuard'
import { useI18n } from '@/i18n'
import { useFeatureI18n, type FeatureMessageKey } from '@/i18n/features'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const { t, formatDateTime } = useI18n()
const { tf } = useFeatureI18n()
const auth = useAuthStore()

const kind = computed<FeatureCollection>(() => {
  const meta = route.meta.featureKind
  return isFeatureCollection(meta) ? meta : 'moments'
})
const kindLabel = computed(() => tf(`kind.${kind.value}` as FeatureMessageKey))
const itemId = computed(() => {
  const raw = route.params.id
  const value = Array.isArray(raw) ? raw[0] : raw
  return typeof value === 'string' && /^\d+$/.test(value) ? value : ''
})
const isEdit = computed(() => itemId.value !== '')
const invalidId = computed(() => isEdit.value === false && route.name !== `${kind.value}-new`)

const headingRef = ref<HTMLElement | null>(null)
const form = reactive<CollectionFormState>(emptyCollectionForm('moments'))
const serverItem = ref<FeatureItemMap[FeatureCollection] | null>(null)
const baselineSerialized = ref('')

const loading = ref(false)
const loaded = ref(false)
const loadError = ref<unknown>(null)
const notFound = ref(false)
let loadSeq = 0

const saving = ref(false)
const saveError = ref<unknown>(null)
const saveSuccess = ref('')
const showErrors = ref(false)
const fieldErrors = ref<Record<string, FormIssue>>({})

const conflictOpen = ref(false)
const conflictLatest = ref<FeatureItemMap[FeatureCollection] | null>(null)
const conflictLoading = ref(false)
const conflictError = ref<unknown>(null)
const conflictOverwriting = ref(false)
const conflictServerUpdatedAt = ref('')

const deletedOpen = ref(false)
let skipNextLoad = false

/* Albums for the photo selector */
const albums = ref<FeatureItemMap['albums'][]>([])
const albumsLoading = ref(false)
const albumsError = ref(false)
let albumsSeq = 0

/* Tech stack input (projects) */
const techInput = ref('')
const techInputError = ref<FeatureMessageKey | null>(null)

const isPhotoKind = computed(() => kind.value === 'photos')

function serialize(state: CollectionFormState): string {
  return JSON.stringify({
    ...state,
    techStack: normalizeTechStack(state.techStack),
  })
}

const isDirty = computed(() => loaded.value && baselineSerialized.value !== '' && serialize(form) !== baselineSerialized.value)

const busy = computed(() => saving.value || conflictOverwriting.value)

const { runBypassed } = useUnsavedGuard({
  isDirty: () => isDirty.value,
  isBusy: () => busy.value,
  isActive: () => auth.hasSession && !auth.isExpired(),
  busyMessage: () => tf('edit.busyNavigation'),
  title: () => tf('edit.unsaved.title'),
  message: () => tf('edit.unsaved.message'),
  confirmText: () => tf('edit.unsaved.confirm'),
  cancelText: () => tf('edit.unsaved.cancel'),
})

function resetForm(nextKind: FeatureCollection): void {
  Object.assign(form, emptyCollectionForm(nextKind))
}

function setBaseline(): void {
  baselineSerialized.value = serialize(form)
}

function errorText(issue: FormIssue | undefined | null): string | null {
  if (!issue) return null
  // label keys passed as field parameter are translated here
  const params: Record<string, string | number> = {}
  if (issue.params) {
    for (const [key, value] of Object.entries(issue.params)) {
      if (key === 'field' && typeof value === 'string' && value.includes('.')) {
        params[key] = tf(value as FeatureMessageKey)
      } else {
        params[key] = value
      }
    }
  }
  return tf(issue.key, params)
}

const field = (name: string) => errorText(fieldErrors.value[name])

const effectiveErrors = computed(() => (showErrors.value ? fieldErrors.value : {}))

function albumExistsCheck(): ((id: string) => boolean) | undefined {
  if (!isPhotoKind.value) return undefined
  // Only enforce album membership when the album list actually loaded; otherwise let the server decide.
  if (albumsLoading.value || albumsError.value || albums.value.length === 0) return undefined
  return (id: string) => albums.value.some((album) => album.id === id)
}

function validateNow(): boolean {
  const { input, errors } = validateCollectionForm(form, albumExistsCheck())
  fieldErrors.value = errors
  return input !== null
}

/* Re-validate live once the user has attempted a save */
watch(
  () => serialize(form),
  () => {
    if (showErrors.value) {
      validateNow()
    }
  },
)

function addTechItem(): void {
  const item = techInput.value.trim()
  techInputError.value = null
  if (item === '') return
  const count = Array.from(item).length
  if (count > MAX_TECH_ITEM_CHARS) {
    techInputError.value = 'validation.techItemLength'
    return
  }
  const next = normalizeTechStack([...form.techStack, item])
  if (next.length > MAX_TECH_STACK) {
    techInputError.value = 'validation.techMax'
    return
  }
  form.techStack = next
  techInput.value = ''
}

function removeTechItem(name: string): void {
  form.techStack = form.techStack.filter((entry) => entry !== name)
}

function addImageSlot(): void {
  if (form.images.length >= MAX_MOMENT_IMAGES) return
  form.images.push('')
}

function updateImageSlot(index: number, value: string): void {
  form.images[index] = value
}

function removeImageSlot(index: number): void {
  form.images.splice(index, 1)
}

function applyServerItem(item: FeatureItemMap[FeatureCollection]): void {
  serverItem.value = item
  Object.assign(form, collectionFormFromItem(item))
  setBaseline()
}

async function loadAlbums(): Promise<void> {
  const token = auth.token
  if (!token || !isPhotoKind.value) return
  const seq = ++albumsSeq
  albumsLoading.value = true
  albumsError.value = false
  try {
    const first = await listFeatureItems('albums', { page: 1, size: 100 }, token)
    const items = [...first.items]
    const totalPages = Math.ceil(first.total / first.size)
    for (let page = 2; page <= totalPages; page += 1) {
      const next = await listFeatureItems('albums', { page, size: 100 }, token)
      items.push(...next.items)
    }
    if (seq !== albumsSeq) return
    albums.value = items
  } catch (error) {
    if (seq !== albumsSeq) return
    if (error instanceof ApiError && error.status === 401) return
    albumsError.value = true
  } finally {
    if (seq === albumsSeq) albumsLoading.value = false
  }
}

async function loadItem(): Promise<void> {
  const token = auth.token
  if (!token) return
  loadError.value = null
  notFound.value = false
  loaded.value = false
  serverItem.value = null
  saveSuccess.value = ''
  saveError.value = null
  showErrors.value = false
  fieldErrors.value = {}
  conflictOpen.value = false
  deletedOpen.value = false

  if (isPhotoKind.value) void loadAlbums()

  if (!isEdit.value) {
    resetForm(kind.value)
    setBaseline()
    loaded.value = true
    return
  }
  if (invalidId.value) {
    notFound.value = true
    loaded.value = true
    return
  }
  const seq = ++loadSeq
  loading.value = true
  try {
    const item = await getFeatureItem(kind.value, itemId.value, token)
    if (seq !== loadSeq) return
    applyServerItem(item)
    loaded.value = true
    void nextTick(() => headingRef.value?.focus({ preventScroll: true }))
  } catch (error) {
    if (seq !== loadSeq) return
    if (error instanceof ApiError && error.status === 401) return
    if (error instanceof ApiError && error.status === 404) {
      notFound.value = true
      loaded.value = true
      return
    }
    loadError.value = error
  } finally {
    if (seq === loadSeq) loading.value = false
  }
}

watch(
  () => `${String(route.name ?? '')}:${String(route.params.id ?? '')}`,
  (key, previous) => {
    if (key === previous) return
    if (skipNextLoad) {
      skipNextLoad = false
      return
    }
    void loadItem()
  },
  { immediate: true },
)

function openDeletedDialog(): void {
  conflictOpen.value = false
  deletedOpen.value = true
}

async function loadLatestForConflict(): Promise<void> {
  const token = auth.token
  if (!token || !isEdit.value) return
  conflictLoading.value = true
  conflictError.value = null
  try {
    const item = await getFeatureItem(kind.value, itemId.value, token)
    conflictLatest.value = item
    conflictServerUpdatedAt.value = item.updatedAt
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return
    if (error instanceof ApiError && error.status === 404) {
      openDeletedDialog()
      return
    }
    conflictError.value = error
  } finally {
    conflictLoading.value = false
  }
}

const conflictLatestUpdatedAt = computed(() =>
  conflictServerUpdatedAt.value ? formatDateTime(conflictServerUpdatedAt.value) : '',
)

async function persist(overwrite: boolean): Promise<void> {
  const token = auth.token
  if (!token || busy.value) return
  showErrors.value = true
  if (!validateNow()) {
    const firstKey = Object.keys(fieldErrors.value)[0]
    focusField(firstKey)
    return
  }
  const { input } = validateCollectionForm(form, albumExistsCheck())
  if (!input) return

  saveError.value = null
  saveSuccess.value = ''
  if (overwrite) conflictOverwriting.value = true
  else saving.value = true
  try {
    if (!isEdit.value) {
      const created = await createFeatureItem(kind.value, input, token)
      applyServerItem(created)
      showErrors.value = false
      const label = displayTitle(created) || kindLabel.value
      saveSuccess.value = tf('edit.saveSuccess.created', { title: label })
      ElMessage.success(saveSuccess.value)
      skipNextLoad = true
      await runBypassed(() => router.replace({ name: `${kind.value}-edit`, params: { id: created.id } }))
      return
    }
    const updated = await updateFeatureItem(kind.value, itemId.value, input, token)
    const wasPublished = serverItem.value?.published ?? false
    applyServerItem(updated)
    showErrors.value = false
    saveSuccess.value = tf('edit.saveSuccess.updated', { title: displayTitle(updated) || kindLabel.value })
    if (updated.published && !wasPublished) ElMessage.success(tf('edit.saveSuccess.published'))
    else if (!updated.published && wasPublished) ElMessage.success(tf('edit.saveSuccess.withdrawn'))
    else ElMessage.success(saveSuccess.value)
    conflictOpen.value = false
    conflictLatest.value = null
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return
    if (overwrite) {
      conflictOpen.value = false
      conflictOverwriting.value = false
    }
    if (error instanceof ApiError && error.status === 404) {
      openDeletedDialog()
      return
    }
    if (error instanceof ApiError && error.status === 409 && isEdit.value) {
      conflictLatest.value = null
      conflictServerUpdatedAt.value = ''
      conflictOpen.value = true
      await loadLatestForConflict()
      return
    }
    saveError.value = error
  } finally {
    saving.value = false
    conflictOverwriting.value = false
  }
}

function displayTitle(item: FeatureItemMap[FeatureCollection] | null): string {
  if (!item) return ''
  if ('title' in item) return item.title
  if ('text' in item) {
    const text = item.text.trim()
    return text ? (Array.from(text).length > 30 ? Array.from(text).slice(0, 30).join('') + '…' : text) : tf('kind.moments')
  }
  if ('caption' in item) return item.caption.trim() || tf('kind.photos')
  return ''
}

function submit(): void {
  void persist(false)
}

async function overwriteConflict(): Promise<void> {
  conflictOpen.value = false
  await persist(true)
}

function reloadConflictLatest(): void {
  const latest = conflictLatest.value
  if (!latest) return
  applyServerItem(latest)
  showErrors.value = false
  saveSuccess.value = tf('edit.saveSuccess.updated', { title: displayTitle(latest) || kindLabel.value })
  saveError.value = null
  conflictOpen.value = false
  conflictLatest.value = null
  conflictServerUpdatedAt.value = ''
}

function closeConflict(): void {
  if (conflictOverwriting.value) return
  conflictOpen.value = false
}

function backToList(): void {
  void router.push({ name: kind.value })
}

function focusField(key: string | undefined): void {
  if (!key) return
  void nextTick(() => {
    const root = document.querySelector<HTMLElement>(`[data-field="${key}"]`)
    const target = root?.querySelector<HTMLElement>('input, textarea, .el-select__wrapper, button') ?? null
    target?.focus()
  })
}

function fieldClass(name: string): string {
  return errorText(effectiveErrors.value[name]) ? 'feature-field has-error' : 'feature-field'
}

function onPhotoSelected(media: { url: string; width: number; height: number }): void {
  form.image = media.url
  form.width = media.width
  form.height = media.height
}

function onImageSelected(index: number, media: { url: string }): void {
  updateImageSlot(index, media.url)
}

const photoMeta = computed(() => {
  if (form.image === '') return tf('edit.field.imageHintEmpty')
  return tf('edit.field.imageHint', { width: form.width, height: form.height })
})

const showPhotoAlbumMissing = computed(
  () => isPhotoKind.value && !albumsLoading.value && !albumsError.value && albums.value.length === 0,
)

function handleAlbumRetry(): void {
  void loadAlbums()
}

function handleTechKeydown(event: Event | KeyboardEvent): void {
  if (event instanceof KeyboardEvent && event.key === 'Enter' && !event.isComposing) {
    event.preventDefault()
    addTechItem()
  }
}

onMounted(() => {
  void nextTick(() => headingRef.value?.focus({ preventScroll: true }))
})

</script>

<template>
  <div class="feature-edit-page">
    <header class="page-head">
      <div class="page-head__top">
        <div>
          <p class="page-eyebrow">{{ tf('edit.eyebrow') }}</p>
          <h1 ref="headingRef" class="page-title" tabindex="-1">
            {{ isEdit ? tf('edit.editTitle', { kind: kindLabel }) : tf('edit.newTitle', { kind: kindLabel }) }}
          </h1>
        </div>
        <el-button class="back-button" @click="backToList">
          <el-icon aria-hidden="true">
            <ArrowLeft />
          </el-icon>
          <span>{{ tf('edit.backToList') }}</span>
        </el-button>
      </div>
      <p class="page-subtitle">{{ tf('edit.subtitle', { kind: kindLabel }) }}</p>
    </header>

    <div v-if="loading" class="state-panel glass-surface" role="status" aria-live="polite">
      <el-icon class="spin" :size="22" aria-hidden="true">
        <Loading />
      </el-icon>
      <p class="state-title">{{ tf('edit.loading') }}</p>
    </div>

    <ErrorNotice
      v-else-if="loadError"
      variant="panel"
      :error="loadError"
      :title="tf('edit.loadError.title', { kind: kindLabel })"
      :description="tf('edit.loadError.description')"
      show-retry
      :retrying="loading"
      :retry-label="t('common.retry')"
      @retry="loadItem"
    />

    <div v-else-if="notFound || invalidId" class="state-panel glass-surface" role="status">
      <h2 class="state-title">{{ tf('edit.notFound.title') }}</h2>
      <p class="state-description">{{ tf('edit.notFound.description', { kind: kindLabel }) }}</p>
      <el-button type="primary" class="state-action" @click="backToList">
        {{ tf('edit.notFound.back') }}
      </el-button>
    </div>

    <template v-else-if="loaded">
      <div v-if="isEdit && serverItem" class="meta-strip glass-surface">
        <p class="meta-strip__hint">
          {{ serverItem.published ? tf('list.status.published') : tf('list.status.hidden') }}
        </p>
        <dl class="meta-strip__list">
          <div>
            <dt>{{ tf('edit.base.published') }}</dt>
            <dd>{{ serverItem.published ? tf('list.status.published') : tf('list.status.hidden') }}</dd>
          </div>
          <div>
            <dt>{{ tf('edit.meta.createdAt') }}</dt>
            <dd class="numeric">{{ formatDateTime(serverItem.createdAt) }}</dd>
          </div>
          <div>
            <dt>{{ tf('edit.meta.updatedAt') }}</dt>
            <dd class="numeric">{{ formatDateTime(serverItem.updatedAt) }}</dd>
          </div>
          <div v-if="'publishedAt' in serverItem && serverItem.publishedAt">
            <dt>{{ tf('edit.meta.publishedAt') }}</dt>
            <dd class="numeric">{{ formatDateTime(serverItem.publishedAt) }}</dd>
          </div>
        </dl>
      </div>

      <p v-if="saveSuccess" class="status-banner" role="status">{{ saveSuccess }}</p>

      <form class="feature-form" novalidate @submit.prevent="submit">
        <el-card class="glass-card form-card" shadow="never">
          <h2 class="section-title">{{ tf('edit.base.title') }}</h2>
          <div class="switch-row" data-field="published">
            <div class="switch-row__text">
              <label class="feature-label" for="feature-published">{{ tf('edit.base.published') }}</label>
              <p class="feature-hint">{{ tf('edit.base.publishedHint') }}</p>
            </div>
            <el-switch
              id="feature-published"
              v-model="form.published"
              :disabled="busy"
              :aria-label="tf('edit.base.published')"
            />
          </div>
          <div class="feature-field sort-field" data-field="sortOrder">
            <label class="feature-label" for="feature-sort-order">{{ tf('edit.base.sortOrder') }}</label>
            <el-input
              id="feature-sort-order"
              v-model="form.sortOrder"
              type="number"
              inputmode="numeric"
              min="0"
              step="1"
              class="field-control"
              :disabled="busy"
              :aria-invalid="field('sortOrder') ? 'true' : undefined"
            />
            <p class="feature-hint">{{ tf('edit.base.sortOrderHint') }}</p>
            <p v-if="field('sortOrder')" class="feature-error" role="alert">{{ field('sortOrder') }}</p>
          </div>
        </el-card>

        <!-- ============================ MOMENTS ============================ -->
        <el-card v-if="kind === 'moments'" class="glass-card form-card" shadow="never">
          <h2 class="section-title">{{ tf('edit.section.content') }}</h2>
          <div class="moment-channel">
            <span>{{ t('lifeChannel.label') }}</span>
            <el-radio-group v-model="form.channel" :aria-label="t('lifeChannel.label')" :disabled="busy">
              <el-radio-button value="timeline">{{ t('lifeChannel.timeline') }}</el-radio-button>
              <el-radio-button value="screen">{{ t('lifeChannel.screen') }}</el-radio-button>
              <el-radio-button value="trips">{{ t('lifeChannel.trips') }}</el-radio-button>
            </el-radio-group>
          </div>
          <div data-field="text">
            <MarkdownWorkbench v-model="form.text" folder="MOMENT" :limit="MAX_LONG_TEXT_CHARS" :disabled="busy" />
            <p v-if="field('text')" class="feature-error" role="alert">{{ field('text') }}</p>
            <p class="feature-hint">{{ tf('edit.field.textHint') }}</p>
          </div>
          <div class="section-block">
            <div class="section-head">
              <h3 class="section-subtitle">{{ tf('edit.field.images') }}</h3>
              <el-button
                class="add-button"
                :disabled="form.images.length >= MAX_MOMENT_IMAGES || busy"
                @click="addImageSlot"
              >
                <el-icon aria-hidden="true">
                  <Plus />
                </el-icon>
                <span>{{ tf('edit.field.addImage') }}</span>
              </el-button>
            </div>
            <p v-if="field('images')" class="feature-error" role="alert">{{ field('images') }}</p>
            <p v-if="form.images.length === 0" class="feature-hint">{{ tf('edit.field.imageHintEmpty') }}</p>
            <ul v-else class="image-slots">
              <li v-for="(image, index) in form.images" :key="index" class="image-slot" data-field="images">
                <MediaPicker upload-folder="MOMENT"
                  :model-value="image"
                  :field-label="tf('edit.field.image')"
                  @update:model-value="(value: string) => updateImageSlot(index, value)"
                  @select="(media) => onImageSelected(index, media)"
                />
                <el-button
                  class="remove-button"
                  :aria-label="tf('edit.field.removeImage', { index: index + 1 })"
                  :disabled="busy"
                  @click="removeImageSlot(index)"
                >
                  {{ tf('edit.field.removeImage', { index: index + 1 }) }}
                </el-button>
              </li>
            </ul>
          </div>
        </el-card>

        <!-- ============================ MUSIC ============================ -->
        <template v-else-if="kind === 'music'">
          <el-card class="glass-card form-card" shadow="never">
            <h2 class="section-title">{{ tf('edit.section.content') }}</h2>
            <div :class="fieldClass('title')" data-field="title">
              <label class="feature-label" for="feature-title">{{ tf('edit.field.title') }}</label>
              <el-input
                id="feature-title"
                v-model="form.title"
                class="field-control"
                :maxlength="MAX_TITLE_CHARS"
                :placeholder="tf('edit.field.titlePlaceholder')"
                :disabled="busy"
                :aria-invalid="field('title') ? 'true' : undefined"
              />
              <p v-if="field('title')" class="feature-error" role="alert">{{ field('title') }}</p>
            </div>
            <div :class="fieldClass('artist')" data-field="artist">
              <label class="feature-label" for="feature-artist">{{ tf('edit.field.artist') }}</label>
              <el-input
                id="feature-artist"
                v-model="form.artist"
                class="field-control"
                :maxlength="MAX_TITLE_CHARS"
                :placeholder="tf('edit.field.artistPlaceholder')"
                :disabled="busy"
                :aria-invalid="field('artist') ? 'true' : undefined"
              />
              <p v-if="field('artist')" class="feature-error" role="alert">{{ field('artist') }}</p>
            </div>
            <div :class="fieldClass('album')" data-field="album">
              <label class="feature-label" for="feature-album">{{ tf('edit.field.album') }}</label>
              <el-input
                id="feature-album"
                v-model="form.album"
                class="field-control"
                :maxlength="MAX_ALBUM_CHARS"
                :placeholder="tf('edit.field.albumPlaceholder')"
                :disabled="busy"
                :aria-invalid="field('album') ? 'true' : undefined"
              />
              <p v-if="field('album')" class="feature-error" role="alert">{{ field('album') }}</p>
            </div>
          </el-card>
          <el-card class="glass-card form-card" shadow="never">
            <h2 class="section-title">{{ tf('edit.section.media') }}</h2>
            <div data-field="cover">
              <label class="feature-label">{{ tf('edit.field.cover') }}</label>
              <MediaPicker upload-folder="COVER" v-model="form.cover" :field-label="tf('edit.field.cover')" />
              <p v-if="field('cover')" class="feature-error" role="alert">{{ field('cover') }}</p>
            </div>
            <div :class="fieldClass('audioUrl')" data-field="audioUrl">
              <label class="feature-label" for="feature-audio-url">{{ tf('edit.field.audioUrl') }}</label>
              <el-input
                id="feature-audio-url"
                v-model="form.audioUrl"
                class="field-control"
                maxlength="500"
                inputmode="url"
                autocomplete="off"
                :placeholder="tf('edit.field.audioUrlPlaceholder')"
                :disabled="busy"
                :aria-invalid="field('audioUrl') ? 'true' : undefined"
              />
              <p class="feature-hint">{{ tf('edit.field.audioUrlHint') }}</p>
              <p v-if="field('audioUrl')" class="feature-error" role="alert">{{ field('audioUrl') }}</p>
            </div>
            <div :class="fieldClass('externalUrl')" data-field="externalUrl">
              <label class="feature-label" for="feature-external-url">{{ tf('edit.field.externalUrl') }}</label>
              <el-input
                id="feature-external-url"
                v-model="form.externalUrl"
                class="field-control"
                maxlength="500"
                inputmode="url"
                autocomplete="off"
                :placeholder="tf('edit.field.externalUrlPlaceholder')"
                :disabled="busy"
                :aria-invalid="field('externalUrl') ? 'true' : undefined"
              />
              <p class="feature-hint">{{ tf('edit.field.externalUrlHint') }}</p>
              <p v-if="field('externalUrl')" class="feature-error" role="alert">{{ field('externalUrl') }}</p>
            </div>
          </el-card>
        </template>

        <!-- ============================ GAMES ============================ -->
        <template v-else-if="kind === 'games'">
          <el-card class="glass-card form-card" shadow="never">
            <h2 class="section-title">{{ tf('edit.section.content') }}</h2>
            <div :class="fieldClass('title')" data-field="title">
              <label class="feature-label" for="feature-title">{{ tf('edit.field.title') }}</label>
              <el-input
                id="feature-title"
                v-model="form.title"
                class="field-control"
                :maxlength="MAX_TITLE_CHARS"
                :placeholder="tf('edit.field.titlePlaceholder')"
                :disabled="busy"
                :aria-invalid="field('title') ? 'true' : undefined"
              />
              <p v-if="field('title')" class="feature-error" role="alert">{{ field('title') }}</p>
            </div>
            <div data-field="cover">
              <label class="feature-label">{{ tf('edit.field.cover') }}</label>
              <MediaPicker upload-folder="COVER" v-model="form.cover" :field-label="tf('edit.field.cover')" />
              <p v-if="field('cover')" class="feature-error" role="alert">{{ field('cover') }}</p>
            </div>
            <div data-field="description">
              <FeatureTextarea
                v-model="form.description"
                :field-label="tf('edit.field.description')"
                :placeholder="tf('edit.field.descriptionPlaceholder')"
                :maxlength="MAX_LONG_TEXT_CHARS"
                :error="field('description')"
              />
            </div>
            <div data-field="review">
              <FeatureTextarea
                v-model="form.review"
                :field-label="tf('edit.field.review')"
                :placeholder="tf('edit.field.reviewPlaceholder')"
                :maxlength="MAX_LONG_TEXT_CHARS"
                :error="field('review')"
              />
            </div>
          </el-card>
          <el-card class="glass-card form-card" shadow="never">
            <h2 class="section-title">{{ tf('edit.section.status') }}</h2>
            <div class="field-grid">
              <div :class="fieldClass('playStatus')" data-field="playStatus">
                <label class="feature-label" for="feature-play-status">{{ tf('edit.field.playStatus') }}</label>
                <el-select
                  id="feature-play-status"
                  v-model="form.playStatus"
                  class="field-control"
                  :disabled="busy"
                  :aria-label="tf('edit.field.playStatus')"
                >
                  <el-option
                    v-for="option in PLAY_STATUS_OPTIONS"
                    :key="option.value"
                    :label="tf(option.labelKey)"
                    :value="option.value"
                  />
                </el-select>
                <p v-if="field('playStatus')" class="feature-error" role="alert">{{ field('playStatus') }}</p>
              </div>
              <div :class="fieldClass('rating')" data-field="rating">
                <label class="feature-label" for="feature-rating">{{ tf('edit.field.rating') }}</label>
                <el-input
                  id="feature-rating"
                  v-model="form.rating"
                  class="field-control"
                  inputmode="decimal"
                  :placeholder="tf('edit.field.ratingPlaceholder')"
                  :disabled="busy"
                  :aria-invalid="field('rating') ? 'true' : undefined"
                />
                <p v-if="field('rating')" class="feature-error" role="alert">{{ field('rating') }}</p>
              </div>
              <div :class="fieldClass('hours')" data-field="hours">
                <label class="feature-label" for="feature-hours">{{ tf('edit.field.hours') }}</label>
                <el-input
                  id="feature-hours"
                  v-model="form.hours"
                  class="field-control"
                  inputmode="decimal"
                  :placeholder="tf('edit.field.hoursPlaceholder')"
                  :disabled="busy"
                  :aria-invalid="field('hours') ? 'true' : undefined"
                />
                <p v-if="field('hours')" class="feature-error" role="alert">{{ field('hours') }}</p>
              </div>
              <div :class="fieldClass('steamAppId')" data-field="steamAppId">
                <label class="feature-label" for="feature-steam">{{ tf('edit.field.steamAppId') }}</label>
                <el-input
                  id="feature-steam"
                  v-model="form.steamAppId"
                  class="field-control"
                  inputmode="numeric"
                  :placeholder="tf('edit.field.steamAppIdPlaceholder')"
                  :disabled="busy"
                  :aria-invalid="field('steamAppId') ? 'true' : undefined"
                />
                <p v-if="field('steamAppId')" class="feature-error" role="alert">{{ field('steamAppId') }}</p>
              </div>
            </div>
          </el-card>
        </template>

        <!-- ============================ ALBUMS ============================ -->
        <el-card v-else-if="kind === 'albums'" class="glass-card form-card" shadow="never">
          <h2 class="section-title">{{ tf('edit.section.content') }}</h2>
          <div :class="fieldClass('title')" data-field="title">
            <label class="feature-label" for="feature-title">{{ tf('edit.field.title') }}</label>
            <el-input
              id="feature-title"
              v-model="form.title"
              class="field-control"
              :maxlength="MAX_TITLE_CHARS"
              :placeholder="tf('edit.field.titlePlaceholder')"
              :disabled="busy"
              :aria-invalid="field('title') ? 'true' : undefined"
            />
            <p v-if="field('title')" class="feature-error" role="alert">{{ field('title') }}</p>
          </div>
          <div data-field="cover">
            <label class="feature-label">{{ tf('edit.field.cover') }}</label>
            <MediaPicker upload-folder="COVER" v-model="form.cover" :field-label="tf('edit.field.cover')" />
            <p v-if="field('cover')" class="feature-error" role="alert">{{ field('cover') }}</p>
          </div>
          <div data-field="description">
            <FeatureTextarea
              v-model="form.description"
              :field-label="tf('edit.field.description')"
              :placeholder="tf('edit.field.descriptionPlaceholder')"
              :maxlength="MAX_LONG_TEXT_CHARS"
              :error="field('description')"
            />
          </div>
        </el-card>

        <!-- ============================ PHOTOS ============================ -->
        <el-card v-else-if="kind === 'photos'" class="glass-card form-card" shadow="never">
          <h2 class="section-title">{{ tf('edit.section.content') }}</h2>
          <div :class="fieldClass('albumId')" data-field="albumId">
            <label class="feature-label" for="feature-album">{{ tf('edit.field.albumId') }}</label>
            <el-select
              id="feature-album"
              v-model="form.albumId"
              class="field-control"
              :loading="albumsLoading"
              :disabled="busy || albumsLoading"
              :placeholder="tf('edit.field.photoAlbumPlaceholder')"
              :aria-label="tf('edit.field.albumId')"
            >
              <el-option
                v-for="album in albums"
                :key="album.id"
                :label="album.title"
                :value="album.id"
              />
            </el-select>
            <p class="feature-hint">{{ tf('edit.field.albumHint') }}</p>
            <p v-if="albumsError" class="feature-error" role="alert">
              {{ tf('edit.field.albumLoadError') }}
              <el-button link type="primary" @click="handleAlbumRetry">{{ t('common.retry') }}</el-button>
            </p>
            <p v-else-if="showPhotoAlbumMissing" class="feature-hint">{{ tf('edit.field.albumEmpty') }}</p>
            <p v-if="field('albumId')" class="feature-error" role="alert">{{ field('albumId') }}</p>
          </div>
          <div data-field="image">
            <label class="feature-label">{{ tf('edit.field.image') }}</label>
            <MediaPicker
              :model-value="form.image"
              :field-label="tf('edit.field.image')"
              @update:model-value="(value: string) => (form.image = value)"
              @select="onPhotoSelected"
            />
            <p class="feature-hint">{{ photoMeta }}</p>
            <p v-if="field('image')" class="feature-error" role="alert">{{ field('image') }}</p>
          </div>
          <div :class="fieldClass('caption')" data-field="caption">
            <label class="feature-label" for="feature-caption">{{ tf('edit.field.caption') }}</label>
            <el-input
              id="feature-caption"
              v-model="form.caption"
              class="field-control"
              :maxlength="MAX_CAPTION_CHARS"
              :placeholder="tf('edit.field.captionPlaceholder')"
              :disabled="busy"
              :aria-invalid="field('caption') ? 'true' : undefined"
            />
            <p v-if="field('caption')" class="feature-error" role="alert">{{ field('caption') }}</p>
          </div>
        </el-card>

        <!-- ============================ PROJECTS ============================ -->
        <template v-else>
          <el-card class="glass-card form-card" shadow="never">
            <h2 class="section-title">{{ tf('edit.section.content') }}</h2>
            <div :class="fieldClass('title')" data-field="title">
              <label class="feature-label" for="feature-title">{{ tf('edit.field.title') }}</label>
              <el-input
                id="feature-title"
                v-model="form.title"
                class="field-control"
                :maxlength="MAX_TITLE_CHARS"
                :placeholder="tf('edit.field.titlePlaceholder')"
                :disabled="busy"
                :aria-invalid="field('title') ? 'true' : undefined"
              />
              <p v-if="field('title')" class="feature-error" role="alert">{{ field('title') }}</p>
            </div>
            <div data-field="cover">
              <label class="feature-label">{{ tf('edit.field.cover') }}</label>
              <MediaPicker upload-folder="COVER" v-model="form.cover" :field-label="tf('edit.field.cover')" />
              <p v-if="field('cover')" class="feature-error" role="alert">{{ field('cover') }}</p>
            </div>
            <div data-field="description">
              <FeatureTextarea
                v-model="form.description"
                :field-label="tf('edit.field.description')"
                :placeholder="tf('edit.field.descriptionPlaceholder')"
                :maxlength="MAX_LONG_TEXT_CHARS"
                :error="field('description')"
              />
            </div>
            <div :class="fieldClass('status')" data-field="status">
              <label class="feature-label" for="feature-project-status">{{ tf('edit.field.projectStatus') }}</label>
              <el-select
                id="feature-project-status"
                v-model="form.status"
                class="field-control"
                :disabled="busy"
                :aria-label="tf('edit.field.projectStatus')"
              >
                <el-option
                  v-for="option in PROJECT_STATUS_OPTIONS"
                  :key="option.value"
                  :label="tf(option.labelKey)"
                  :value="option.value"
                />
              </el-select>
              <p v-if="field('status')" class="feature-error" role="alert">{{ field('status') }}</p>
            </div>
          </el-card>
          <el-card class="glass-card form-card" shadow="never">
            <h2 class="section-title">{{ tf('edit.section.links') }}</h2>
            <div :class="fieldClass('repoUrl')" data-field="repoUrl">
              <label class="feature-label" for="feature-repo">{{ tf('edit.field.repoUrl') }}</label>
              <el-input
                id="feature-repo"
                v-model="form.repoUrl"
                class="field-control"
                maxlength="500"
                inputmode="url"
                autocomplete="off"
                :placeholder="tf('edit.field.repoUrlPlaceholder')"
                :disabled="busy"
                :aria-invalid="field('repoUrl') ? 'true' : undefined"
              />
              <p class="feature-hint">{{ tf('edit.field.urlHint') }}</p>
              <p v-if="field('repoUrl')" class="feature-error" role="alert">{{ field('repoUrl') }}</p>
            </div>
            <div :class="fieldClass('demoUrl')" data-field="demoUrl">
              <label class="feature-label" for="feature-demo">{{ tf('edit.field.demoUrl') }}</label>
              <el-input
                id="feature-demo"
                v-model="form.demoUrl"
                class="field-control"
                maxlength="500"
                inputmode="url"
                autocomplete="off"
                :placeholder="tf('edit.field.demoUrlPlaceholder')"
                :disabled="busy"
                :aria-invalid="field('demoUrl') ? 'true' : undefined"
              />
              <p v-if="field('demoUrl')" class="feature-error" role="alert">{{ field('demoUrl') }}</p>
            </div>
            <div class="section-block" data-field="techStack">
              <label class="feature-label" for="feature-tech">{{ tf('edit.field.techStack') }}</label>
              <div class="tech-row">
                <el-input
                  id="feature-tech"
                  v-model="techInput"
                  class="field-control tech-input"
                  :maxlength="MAX_TECH_ITEM_CHARS + 10"
                  :placeholder="tf('edit.field.techStackPlaceholder')"
                  :disabled="busy || form.techStack.length >= MAX_TECH_STACK"
                  @keydown="handleTechKeydown"
                />
                <el-button
                  class="add-button"
                  :disabled="busy || techInput.trim() === '' || form.techStack.length >= MAX_TECH_STACK"
                  @click="addTechItem"
                >
                  <el-icon aria-hidden="true">
                    <Plus />
                  </el-icon>
                  <span>{{ tf('edit.field.techStackAdd') }}</span>
                </el-button>
              </div>
              <p class="feature-hint">{{ tf('edit.field.techStackHint') }}</p>
              <p v-if="techInputError" class="feature-error" role="alert">{{ tf(techInputError) }}</p>
              <p v-if="field('techStack')" class="feature-error" role="alert">{{ field('techStack') }}</p>
              <ul v-if="form.techStack.length > 0" class="chip-list">
                <li v-for="item in form.techStack" :key="item" class="chip">
                  <span>{{ item }}</span>
                  <button
                    type="button"
                    class="chip__remove"
                    :aria-label="tf('edit.field.techStackRemove', { name: item })"
                    :disabled="busy"
                    @click="removeTechItem(item)"
                  >
                    ×
                  </button>
                </li>
              </ul>
            </div>
          </el-card>
        </template>

        <div v-if="saveError" class="save-error-wrap">
          <ErrorNotice
            :error="saveError"
            :title="tf('edit.saveError.title')"
            :description="`${tf('edit.saveError.description')} ${tf(classifyFeatureError(saveError))}`"
            show-retry
            :retrying="busy"
            :retry-label="tf('edit.retry')"
            @retry="submit"
          />
        </div>

        <div class="form-actions">
          <el-button class="action-button" :disabled="busy" @click="backToList">
            {{ tf('edit.backToList') }}
          </el-button>
          <el-button
            type="primary"
            native-type="submit"
            class="action-button"
            :loading="saving"
            :disabled="busy || loading"
            :aria-busy="saving"
          >
            {{ saving ? tf('edit.saving') : isEdit ? tf('edit.save') : tf('edit.saveCreate') }}
          </el-button>
        </div>
      </form>
    </template>

    <el-dialog
      v-model="conflictOpen"
      :title="tf('edit.conflict.title')"
      width="min(32rem, calc(100vw - 2rem))"
      align-center
      :close-on-click-modal="!conflictOverwriting"
      :close-on-press-escape="!conflictOverwriting"
      :show-close="!conflictOverwriting"
    >
      <div class="dialog-body">
        <p class="dialog-message">
          {{ tf('edit.conflict.message', { updatedAt: conflictLatestUpdatedAt || '—' }) }}
        </p>
        <div v-if="conflictLoading" class="dialog-status" role="status">
          <el-icon class="spin" aria-hidden="true">
            <Loading />
          </el-icon>
          <span>{{ tf('edit.conflict.reloading') }}</span>
        </div>
        <ErrorNotice
          v-else-if="conflictError"
          :error="conflictError"
          :title="tf('edit.loadError.title', { kind: kindLabel })"
          :description="tf('edit.loadError.description')"
          show-retry
          :retrying="conflictLoading"
          :retry-label="t('common.retry')"
          @retry="loadLatestForConflict()"
        />
      </div>
      <template #footer>
        <div class="dialog-actions">
          <el-button class="action-button" :disabled="conflictOverwriting" @click="closeConflict">
            {{ tf('edit.conflict.keepEditing') }}
          </el-button>
          <el-button
            class="action-button"
            :disabled="conflictOverwriting || conflictLoading || !conflictLatest"
            @click="reloadConflictLatest"
          >
            {{ tf('edit.conflict.reload') }}
          </el-button>
          <el-button
            type="primary"
            class="action-button"
            :loading="conflictOverwriting"
            :disabled="conflictOverwriting || conflictLoading"
            @click="overwriteConflict"
          >
            {{ tf('edit.conflict.overwrite') }}
          </el-button>
        </div>
      </template>
    </el-dialog>

    <ActionConfirmDialog
      v-model="deletedOpen"
      :title="tf('edit.notFoundDialog.title')"
      :message="tf('edit.notFoundDialog.message')"
      :confirm-text="tf('edit.backToList')"
      :cancel-text="tf('edit.conflict.keepEditing')"
      tone="primary"
      @confirm="backToList"
    />
  </div>
</template>

<style scoped>
.moment-channel {display:flex;align-items:center;gap:12px;flex-wrap:wrap;margin:12px 0 20px}
.feature-edit-page {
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
  align-items: center;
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

.back-button,
.state-action,
.action-button,
.add-button,
.remove-button {
  min-height: 2.75rem;
  border-radius: 999px;
}

.back-button :deep(.el-icon),
.add-button :deep(.el-icon) {
  margin-right: 0.35rem;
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

.meta-strip {
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
  padding: 0.875rem 1.125rem;
}

.meta-strip__hint {
  color: var(--muted);
  font-size: 0.875rem;
}

.meta-strip__list {
  display: flex;
  flex-wrap: wrap;
  gap: 0.375rem 1.5rem;
  margin: 0;
}

.meta-strip__list div {
  display: flex;
  flex-wrap: wrap;
  gap: 0.25rem 0.5rem;
  align-items: baseline;
}

.meta-strip__list dt {
  color: var(--muted);
  font-size: 0.8125rem;
}

.meta-strip__list dd {
  margin: 0;
  color: var(--ink);
  font-size: 0.875rem;
}

.numeric {
  font-variant-numeric: tabular-nums;
}

.status-banner {
  padding: 0.75rem 1rem;
  border: 1px solid color-mix(in srgb, var(--accent) 35%, transparent);
  border-radius: 0.875rem;
  background-color: color-mix(in srgb, var(--accent) 10%, var(--paper));
  color: var(--ink);
  font-size: 0.9375rem;
}

.feature-form {
  display: flex;
  flex-direction: column;
  gap: clamp(1rem, 2.5vw, 1.5rem);
}

.form-card {
  display: block;
}

.section-title {
  margin-bottom: 1rem;
  font-size: 1.25rem;
}

.section-subtitle {
  font-size: 1.0625rem;
}

.section-block {
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
  margin-top: 1.125rem;
}

.section-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem 1rem;
}

.feature-form :deep(.form-card .el-card__body),
.form-card :deep(.el-card__body) {
  display: flex;
  flex-direction: column;
  gap: 1.125rem;
}

.feature-label {
  display: block;
  margin-bottom: 0.375rem;
  color: var(--ink);
  font-size: 0.9375rem;
  font-weight: 600;
}

.feature-hint {
  margin-top: 0.375rem;
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.55;
}

.feature-error {
  margin-top: 0.375rem;
  color: var(--danger);
  font-size: 0.875rem;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.field-control {
  width: 100%;
}

.feature-field.has-error :deep(.el-input__wrapper),
.feature-field.has-error :deep(.el-select__wrapper) {
  box-shadow: 0 0 0 1px var(--danger) inset;
}

.switch-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem 1rem;
  padding: 0.75rem 0.875rem;
  border: 1px solid var(--edge);
  border-radius: 0.875rem;
  background-color: color-mix(in srgb, var(--ink) 3%, var(--paper));
}

.switch-row__text .feature-label {
  margin-bottom: 0;
}

.switch-row__text .feature-hint {
  margin-top: 0.125rem;
}

.sort-field {
  max-width: 18rem;
}

.field-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(13rem, 1fr));
  gap: 1rem;
}

.image-slots {
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.image-slot {
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
  padding: 0.75rem;
  border: 1px dashed var(--edge);
  border-radius: 0.875rem;
}

.image-slot .remove-button {
  align-self: flex-start;
}

.tech-row {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}

.tech-input {
  flex: 1 1 14rem;
  width: auto;
}

.chip-list {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  margin: 0.25rem 0 0;
  padding: 0;
  list-style: none;
}

.chip {
  display: inline-flex;
  align-items: center;
  gap: 0.25rem;
  padding: 0.25rem 0.375rem 0.25rem 0.75rem;
  border: 1px solid color-mix(in srgb, var(--accent) 40%, transparent);
  border-radius: 999px;
  background-color: color-mix(in srgb, var(--accent) 10%, var(--paper));
  color: var(--ink);
  font-size: 0.875rem;
  line-height: 1.4;
}

.chip__remove {
  display: inline-grid;
  width: 1.75rem;
  height: 1.75rem;
  place-items: center;
  border: none;
  border-radius: 999px;
  background: transparent;
  color: var(--muted);
  font-size: 1rem;
  line-height: 1;
  cursor: pointer;
}

.chip__remove:hover {
  background-color: color-mix(in srgb, var(--danger) 14%, transparent);
  color: var(--danger);
}

.chip__remove:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: 1px;
}

.save-error-wrap {
  width: 100%;
}

.form-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 0.625rem;
}

.form-actions :deep(.el-button),
.dialog-actions :deep(.el-button) {
  margin-left: 0;
}

.dialog-body {
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
}

.dialog-message {
  color: var(--ink);
  font-size: 0.9375rem;
  line-height: 1.7;
}

.dialog-status {
  display: inline-flex;
  align-items: center;
  gap: 0.375rem;
  color: var(--muted);
  font-size: 0.875rem;
}

.dialog-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 0.5rem;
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
  .form-actions,
  .dialog-actions {
    flex-direction: column-reverse;
  }

  .form-actions :deep(.el-button),
  .dialog-actions :deep(.el-button) {
    width: 100%;
  }

  .tech-row .add-button {
    width: 100%;
  }
}
</style>
