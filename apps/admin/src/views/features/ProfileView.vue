<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { ElDialog, ElMessage } from 'element-plus'
import { CircleCheck, Loading, Plus, View } from '@element-plus/icons-vue'

import { getAdminProfile, updateAdminProfile, type ProfileData } from '@/api/features'
import { ApiError } from '@/api/http'
import ErrorNotice from '@/components/common/ErrorNotice.vue'
import MediaPicker from '@/components/settings/MediaPicker.vue'
import MarkdownPreview from '@/components/editor/MarkdownPreview.vue'
import MarkdownWorkbench from '@/components/editor/MarkdownWorkbench.vue'
import {
  MAX_LONG_TEXT_CHARS,
  MAX_SOCIAL_LABEL_CHARS,
  MAX_SOCIALS,
  MAX_TECH_ITEM_CHARS,
  MAX_TECH_STACK,
  classifyFeatureError,
  emptyProfileForm,
  normalizeTechStack,
  profileFormFromData,
  validateProfileForm,
  type FormIssue,
  type ProfileFormState,
} from '@/components/features/featureForm'
import { publicUrl } from '@/components/features/featureList'
import { useUnsavedGuard } from '@/components/features/useUnsavedGuard'
import { useI18n } from '@/i18n'
import { useEditorI18n } from '@/i18n/editor'
import { useFeatureI18n, type FeatureMessageKey } from '@/i18n/features'
import { useAuthStore } from '@/stores/auth'

const { t } = useI18n()
const { tf } = useFeatureI18n()
const { te } = useEditorI18n()
const auth = useAuthStore()

const headingRef = ref<HTMLElement | null>(null)
const form = reactive<ProfileFormState>(emptyProfileForm())
const baselineSerialized = ref('')

const loading = ref(false)
const loaded = ref(false)
const loadError = ref<unknown>(null)
let loadSeq = 0

const saving = ref(false)
const saveError = ref<unknown>(null)
const saveSuccess = ref('')
const showErrors = ref(false)
const fieldErrors = ref<Record<string, FormIssue>>({})

const conflictOpen = ref(false)
const conflictLatest = ref<ProfileData | null>(null)
const conflictLoading = ref(false)
const conflictError = ref<unknown>(null)
const conflictOverwriting = ref(false)

const techInput = ref('')
const techInputError = ref<FeatureMessageKey | null>(null)
const previewOpen = ref(false)

function serialize(state: ProfileFormState): string {
  return JSON.stringify({
    intro: state.intro,
    photo: state.photo,
    avatar: state.avatar,
    socials: state.socials.map((item) => ({ label: item.label, url: item.url })),
    techStack: normalizeTechStack(state.techStack),
  })
}

const isDirty = computed(
  () => loaded.value && baselineSerialized.value !== '' && serialize(form) !== baselineSerialized.value,
)
const busy = computed(() => saving.value || conflictOverwriting.value)

useUnsavedGuard({
  isDirty: () => isDirty.value,
  isBusy: () => busy.value,
  isActive: () => auth.hasSession && !auth.isExpired(),
  busyMessage: () => tf('profile.busyNavigation'),
  title: () => tf('profile.unsaved.title'),
  message: () => tf('profile.unsaved.message'),
  confirmText: () => tf('edit.unsaved.confirm'),
  cancelText: () => tf('edit.unsaved.cancel'),
})

function setBaseline(): void {
  baselineSerialized.value = serialize(form)
}

function errorText(issue: FormIssue | undefined | null): string | null {
  if (!issue) return null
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

const field = (name: string) => (showErrors.value ? errorText(fieldErrors.value[name]) : null)

const effectiveErrors = computed(() => (showErrors.value ? fieldErrors.value : {}))

function validateNow(): boolean {
  const { input, errors } = validateProfileForm(form)
  fieldErrors.value = errors
  return input !== null
}

watch(
  () => serialize(form),
  () => {
    if (showErrors.value) validateNow()
  },
)

function applyData(data: ProfileData): void {
  const next = profileFormFromData(data)
  form.intro = next.intro
  form.photo = next.photo
  form.avatar = next.avatar
  form.socials = [...next.socials]
  form.techStack = [...next.techStack]
  setBaseline()
}

async function loadProfile(): Promise<void> {
  const token = auth.token
  if (!token) return
  const seq = ++loadSeq
  loading.value = true
  loadError.value = null
  loaded.value = false
  saveSuccess.value = ''
  saveError.value = null
  showErrors.value = false
  fieldErrors.value = {}
  try {
    const data = await getAdminProfile(token)
    if (seq !== loadSeq) return
    applyData(data)
    loaded.value = true
  } catch (error) {
    if (seq !== loadSeq) return
    if (error instanceof ApiError && error.status === 401) return
    loadError.value = error
  } finally {
    if (seq === loadSeq) loading.value = false
  }
}

function addSocial(): void {
  if (form.socials.length >= MAX_SOCIALS) return
  form.socials.push({ label: '', url: '' })
}

function removeSocial(index: number): void {
  form.socials.splice(index, 1)
}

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

function handleTechKeydown(event: Event | KeyboardEvent): void {
  if (event instanceof KeyboardEvent && event.key === 'Enter' && !event.isComposing) {
    event.preventDefault()
    addTechItem()
  }
}

async function persist(overwrite: boolean): Promise<void> {
  const token = auth.token
  if (!token || busy.value) return
  showErrors.value = true
  const validated = validateProfileForm(form)
  fieldErrors.value = validated.errors
  if (!validated.input) {
    const firstKey = Object.keys(validated.errors)[0]
    void nextTick(() => {
      const root = document.querySelector<HTMLElement>(`[data-field="${firstKey}"]`)
      root?.querySelector<HTMLElement>('input, textarea, button')?.focus()
    })
    return
  }
  saveError.value = null
  saveSuccess.value = ''
  if (overwrite) conflictOverwriting.value = true
  else saving.value = true
  try {
    const saved = await updateAdminProfile(validated.input, token)
    applyData(saved)
    showErrors.value = false
    saveSuccess.value = tf('profile.saved')
    ElMessage.success(saveSuccess.value)
    conflictOpen.value = false
    conflictLatest.value = null
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return
    if (overwrite) {
      conflictOpen.value = false
      conflictOverwriting.value = false
    }
    if (error instanceof ApiError && error.status === 409) {
      conflictLatest.value = null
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

function submit(): void {
  void persist(false)
}

async function loadLatestForConflict(): Promise<void> {
  const token = auth.token
  if (!token) return
  conflictLoading.value = true
  conflictError.value = null
  try {
    const latest = await getAdminProfile(token)
    conflictLatest.value = latest
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return
    conflictError.value = error
  } finally {
    conflictLoading.value = false
  }
}

function overwriteConflict(): void {
  conflictOpen.value = false
  void persist(true)
}

function reloadConflictLatest(): void {
  const latest = conflictLatest.value
  if (!latest) return
  applyData(latest)
  showErrors.value = false
  saveError.value = null
  saveSuccess.value = tf('profile.saved')
  conflictOpen.value = false
  conflictLatest.value = null
}

function closeConflict(): void {
  if (conflictOverwriting.value) return
  conflictOpen.value = false
}

function openPublic(): void {
  window.open(publicUrl('/d/about'), '_blank', 'noopener,noreferrer')
}

function fieldClass(name: string): string {
  return errorText(effectiveErrors.value[name]) ? 'feature-field has-error' : 'feature-field'
}

onMounted(() => {
  void loadProfile()
  void nextTick(() => headingRef.value?.focus({ preventScroll: true }))
})
</script>

<template>
  <div class="profile-page">
    <header class="page-head">
      <div class="page-head__top">
        <div>
          <p class="page-eyebrow">{{ tf('profile.eyebrow') }}</p>
          <h1 ref="headingRef" class="page-title" tabindex="-1">{{ tf('profile.title') }}</h1>
        </div>
        <el-button class="back-button" @click="openPublic">
          <el-icon aria-hidden="true">
            <View />
          </el-icon>
          <span>{{ tf('profile.viewPublic') }}</span>
        </el-button>
      </div>
      <p class="page-subtitle">{{ tf('profile.subtitle') }}</p>
    </header>

    <div v-if="loading && !loaded" class="state-panel glass-surface" role="status" aria-live="polite">
      <el-icon class="spin" :size="22" aria-hidden="true">
        <Loading />
      </el-icon>
      <p class="state-title">{{ tf('profile.loading') }}</p>
    </div>

    <ErrorNotice
      v-else-if="loadError"
      variant="panel"
      :error="loadError"
      :title="tf('profile.loadError.title')"
      :description="tf('profile.loadError.description')"
      show-retry
      :retrying="loading"
      :retry-label="t('common.retry')"
      @retry="loadProfile"
    />

    <template v-else-if="loaded">
      <p v-if="saveSuccess" class="status-banner" role="status">
        <el-icon :size="18" aria-hidden="true">
          <CircleCheck />
        </el-icon>
        <span>{{ saveSuccess }}</span>
      </p>

      <form class="profile-form" novalidate @submit.prevent="submit">
        <el-card class="glass-card form-card" shadow="never">
          <h2 class="section-title">{{ t('folders.photo') }}</h2>
          <MediaPicker v-model="form.photo" upload-folder="COVER" :field-label="t('folders.photo')" />
          <h2 class="section-title">{{ tf('edit.field.intro') }}</h2>
          <div data-field="intro">
            <MarkdownWorkbench v-model="form.intro" folder="OTHER" :limit="MAX_LONG_TEXT_CHARS" :disabled="busy" />
            <p v-if="field('intro')" class="feature-error" role="alert">{{ field('intro') }}</p>
            <p class="feature-hint">{{ tf('edit.field.introHint') }}</p>
            <div class="preview-toggle">
              <el-button class="back-button" :disabled="busy" @click="previewOpen = true">
                {{ te('workbench.modePreview') }}
              </el-button>
            </div>
          </div>
        </el-card>

        <el-card class="glass-card form-card" shadow="never">
          <h2 class="section-title">{{ tf('edit.field.avatar') }}</h2>
          <div data-field="avatar">
            <MediaPicker
              :model-value="form.avatar"
              :field-label="tf('edit.field.avatar')"
              @update:model-value="(value: string) => (form.avatar = value)"
            />
            <p class="feature-hint">{{ tf('edit.field.avatarHint') }}</p>
            <p v-if="field('avatar')" class="feature-error" role="alert">{{ field('avatar') }}</p>
          </div>
        </el-card>

        <el-card class="glass-card form-card" shadow="never">
          <div class="section-head">
            <h2 class="section-title">{{ tf('edit.field.socials') }}</h2>
            <el-button
              class="add-button"
              :disabled="busy || form.socials.length >= MAX_SOCIALS"
              @click="addSocial"
            >
              <el-icon aria-hidden="true">
                <Plus />
              </el-icon>
              <span>{{ tf('edit.field.addSocial') }}</span>
            </el-button>
          </div>
          <p class="feature-hint">{{ tf('edit.field.socialsHint') }}</p>
          <p v-if="field('socials')" class="feature-error" role="alert">{{ field('socials') }}</p>
          <p v-if="form.socials.length === 0" class="feature-hint">{{ tf('edit.field.socialsHint') }}</p>
          <ul v-else class="social-list">
            <li v-for="(social, index) in form.socials" :key="index" class="social-row">
              <div :class="fieldClass(`socials.${index}.label`)" :data-field="`socials.${index}.label`">
                <label class="feature-label" :for="`social-label-${index}`">
                  {{ tf('edit.field.socialLabel') }}
                </label>
                <el-input
                  :id="`social-label-${index}`"
                  v-model="social.label"
                  class="field-control"
                  :maxlength="MAX_SOCIAL_LABEL_CHARS"
                  :placeholder="tf('edit.field.socialLabelPlaceholder')"
                  :disabled="busy"
                  :aria-invalid="field(`socials.${index}.label`) ? 'true' : undefined"
                />
                <p v-if="field(`socials.${index}.label`)" class="feature-error" role="alert">
                  {{ field(`socials.${index}.label`) }}
                </p>
              </div>
              <div :class="fieldClass(`socials.${index}.url`)" :data-field="`socials.${index}.url`">
                <label class="feature-label" :for="`social-url-${index}`">
                  {{ tf('edit.field.socialUrl') }}
                </label>
                <el-input
                  :id="`social-url-${index}`"
                  v-model="social.url"
                  class="field-control"
                  maxlength="500"
                  inputmode="url"
                  autocomplete="off"
                  :placeholder="tf('edit.field.socialUrlPlaceholder')"
                  :disabled="busy"
                  :aria-invalid="field(`socials.${index}.url`) ? 'true' : undefined"
                />
                <p v-if="field(`socials.${index}.url`)" class="feature-error" role="alert">
                  {{ field(`socials.${index}.url`) }}
                </p>
              </div>
              <el-button
                class="remove-button"
                :aria-label="tf('edit.field.removeSocial', { index: index + 1 })"
                :disabled="busy"
                @click="removeSocial(index)"
              >
                {{ tf('edit.field.removeSocial', { index: index + 1 }) }}
              </el-button>
            </li>
          </ul>
        </el-card>

        <el-card class="glass-card form-card" shadow="never">
          <div class="section-head">
            <h2 class="section-title">{{ tf('edit.field.techStack') }}</h2>
          </div>
          <div class="tech-row" data-field="techStack">
            <label class="sr-only" for="profile-tech-input">{{ tf('edit.field.techStack') }}</label>
            <el-input
              id="profile-tech-input"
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
        </el-card>

        <div v-if="saveError" class="save-error-wrap">
          <ErrorNotice
            :error="saveError"
            :title="tf('profile.saveError.title')"
            :description="`${tf('profile.saveError.description')} ${tf(classifyFeatureError(saveError))}`"
            show-retry
            :retrying="busy"
            :retry-label="tf('profile.retry')"
            @retry="submit"
          />
        </div>

        <div class="form-actions">
          <el-button
            type="primary"
            native-type="submit"
            class="action-button"
            :loading="saving"
            :disabled="busy"
            :aria-busy="saving"
          >
            {{ saving ? tf('profile.saving') : tf('profile.save') }}
          </el-button>
        </div>
      </form>
    </template>

    <el-dialog
      v-model="previewOpen"
      :title="te('workbench.previewLabel')"
      width="min(52rem, calc(100vw - 2rem))"
      align-center
    >
      <div class="preview-body glass-surface">
        <img v-if="form.photo" :src="form.photo" class="photo-preview" :alt="t('folders.photo')" />
        <MarkdownPreview :source="form.intro" />
      </div>
      <template #footer>
        <div class="dialog-actions">
          <el-button class="action-button" @click="previewOpen = false">
            {{ tf('error.close') }}
          </el-button>
        </div>
      </template>
    </el-dialog>

    <el-dialog
      v-model="conflictOpen"
      :title="tf('profile.conflict.title')"
      width="min(32rem, calc(100vw - 2rem))"
      align-center
      :close-on-click-modal="!conflictOverwriting"
      :close-on-press-escape="!conflictOverwriting"
      :show-close="!conflictOverwriting"
    >
      <div class="dialog-body">
        <p class="dialog-message">{{ tf('profile.conflict.message') }}</p>
        <div v-if="conflictLoading" class="dialog-status" role="status">
          <el-icon class="spin" aria-hidden="true">
            <Loading />
          </el-icon>
          <span>{{ tf('profile.conflict.reloading') }}</span>
        </div>
        <ErrorNotice
          v-else-if="conflictError"
          :error="conflictError"
          :title="tf('profile.loadError.title')"
          :description="tf('profile.loadError.description')"
          show-retry
          :retrying="conflictLoading"
          :retry-label="t('common.retry')"
          @retry="loadLatestForConflict"
        />
      </div>
      <template #footer>
        <div class="dialog-actions">
          <el-button class="action-button" :disabled="conflictOverwriting" @click="closeConflict">
            {{ tf('profile.conflict.keepEditing') }}
          </el-button>
          <el-button
            class="action-button"
            :disabled="conflictOverwriting || conflictLoading || !conflictLatest"
            @click="reloadConflictLatest"
          >
            {{ tf('profile.conflict.reload') }}
          </el-button>
          <el-button
            type="primary"
            class="action-button"
            :loading="conflictOverwriting"
            :disabled="conflictOverwriting || conflictLoading"
            @click="overwriteConflict"
          >
            {{ tf('profile.conflict.overwrite') }}
          </el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.profile-page {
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

.profile-form {
  display: flex;
  flex-direction: column;
  gap: clamp(1rem, 2.5vw, 1.5rem);
}

.form-card :deep(.el-card__body) {
  display: flex;
  flex-direction: column;
  gap: 1rem;
}

.section-title {
  font-size: 1.25rem;
}

.section-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem 1rem;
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

.feature-field.has-error :deep(.el-input__wrapper) {
  box-shadow: 0 0 0 1px var(--danger) inset;
}

.preview-toggle {
  margin-top: 0.5rem;
}

.social-list {
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.social-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 0.5rem 0.75rem;
  padding: 0.875rem;
  border: 1px dashed var(--edge);
  border-radius: 0.875rem;
}

@media (min-width: 48rem) {
  .social-row {
    grid-template-columns: minmax(0, 1fr) minmax(0, 1.6fr);
  }

  .social-row .remove-button {
    grid-column: 1 / -1;
    justify-self: start;
  }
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
  margin: 0;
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

.photo-preview {display:block;width:100%;max-height:320px;object-fit:contain;margin-bottom:20px}
.preview-body {
  max-height: min(60vh, 32rem);
  padding: 0.25rem;
  overflow-y: auto;
}

.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  overflow: hidden;
  clip: rect(0 0 0 0);
  white-space: nowrap;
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
