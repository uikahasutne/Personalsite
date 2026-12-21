<script setup lang="ts">
import { sections, studioDefaults } from '../../../../packages/studio-settings'
import { watch, computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { onBeforeRouteLeave, useRouter } from 'vue-router'
import { ElDialog, ElInputNumber, ElSlider, ElSwitch } from 'element-plus'
import {
  ArrowDown,
  ArrowUp,
  CircleCheck,
  Delete,
  Download,
  Plus,
  Refresh,
  Upload,
} from '@element-plus/icons-vue'

import { ApiError } from '@/api/http'
import {
  BACKGROUND_OPTIONS,
  FONT_OPTIONS,
  cloneSettings,
  createDefaultSettings,
  loadAdminSettings,
  saveAdminSettings,
  type BackgroundKey,
  type SiteSettings,
} from '@/api/settings'
import ErrorNotice from '@/components/common/ErrorNotice.vue'
import ConfirmDialog from '@/components/settings/ConfirmDialog.vue'
import ImportDialog from '@/components/settings/ImportDialog.vue'
import MediaPicker from '@/components/settings/MediaPicker.vue'
import {
  FONT_LABEL_KEYS,
  NAVIGATION_LABEL_KEYS,
} from '@/components/settings/optionLabels'
import {
  charCount,
  validateSettingsInput,
  type SettingsValidationError,
} from '@/components/settings/validateSettings'
import { useI18n, type MessageKey } from '@/i18n'
import { useAuthStore } from '@/stores/auth'

const ACCENT_PRESETS = ['#9381C9', '#604393', '#7C5CBF', '#2563A6', '#0F766E', '#9A4F1E']

interface ConflictState {
  localRevision: number
  latest: SiteSettings | null
  latestLoading: boolean
  latestError: unknown
  overwriting: boolean
}

const { t } = useI18n()
const auth = useAuthStore()
const router = useRouter()

const headingRef = ref<HTMLElement | null>(null)
const summaryRef = ref<HTMLElement | null>(null)

const loading = ref(false)
const loaded = ref(false)
const loadError = ref<unknown>(null)
const baseline = ref<SiteSettings | null>(null)
const form = ref<SiteSettings>(createDefaultSettings())
let loadSeq = 0

const saving = ref(false)
const saveError = ref<unknown>(null)
const saveSuccess = ref('')
const showErrors = ref(false)
const touched = reactive<Record<string, boolean>>({})

const conflict = ref<ConflictState | null>(null)
const importOpen = ref(false)
const leaveTarget = ref<{ fullPath: string } | null>(null)
const resetConfirmOpen = ref(false)
let bypassLeaveGuard = false

const actionStatus = ref('')

function resetTouched(): void {
  for (const key of Object.keys(touched)) delete touched[key]
}

function touch(path: string): void {
  touched[path] = true
}

function canonical(value: SiteSettings): string {
  const backgrounds: Record<string, string> = {}
  for (const key of Object.keys(value.backgrounds).sort()) {
    const entry = value.backgrounds[key as BackgroundKey]
    if (entry) backgrounds[key] = entry
  }
  return JSON.stringify({
    name: value.name,
    logo: value.logo,
    avatar: value.avatar,
    signature: value.signature,
    backgrounds,
    accent: value.accent,
    font: value.font,
    opacity: value.opacity,
    blur: value.blur,
    motion: value.motion,
    particles: value.particles,
    navigation: value.navigation,
    modules: value.modules,
    socials: value.socials,
    footer: value.footer,
    player: value.player,
    seo: value.seo,
    announcement: value.announcement,
    studio: value.studio,
  })
}

const isDirty = computed(
  () => baseline.value !== null && canonical(form.value) !== canonical(baseline.value),
)

const validation = computed(() => validateSettingsInput(form.value))

const errorsByPath = computed(() => {
  const map = new Map<string, SettingsValidationError>()
  for (const error of validation.value.errors) {
    if (!map.has(error.path)) map.set(error.path, error)
  }
  return map
})

function fieldError(path: string): string | null {
  if (!showErrors.value && !touched[path]) return null
  const error = errorsByPath.value.get(path)
  return error ? t(error.key, error.params) : null
}

function applyLoaded(settings: SiteSettings): void {
  baseline.value = cloneSettings(settings)
  form.value = cloneSettings(settings)
}

async function loadSettings(): Promise<void> {
  const token = auth.token
  if (!token) return
  const seq = ++loadSeq
  loading.value = true
  loadError.value = null
  try {
    const settings = await loadAdminSettings(token)
    if (seq !== loadSeq) return
    applyLoaded(settings)
    loaded.value = true
    saveError.value = null
    saveSuccess.value = ''
    actionStatus.value = ''
  } catch (error) {
    if (seq !== loadSeq) return
    if (error instanceof ApiError && error.status === 401) return
    loadError.value = error
  } finally {
    if (seq === loadSeq) loading.value = false
  }
}

const leaveDialogVisible = computed({
  get: () => leaveTarget.value !== null,
  set: (value: boolean) => {
    if (!value) leaveTarget.value = null
  },
})

const conflictDialogVisible = computed({
  get: () => conflict.value !== null,
  set: (value: boolean) => {
    if (!value && conflict.value && !conflict.value.overwriting) conflict.value = null
  },
})

const conflictServerRevision = computed(() => conflict.value?.latest?.revision ?? null)

async function loadConflictLatest(
  state: ConflictState,
  nextLocalRevision?: number,
): Promise<void> {
  const token = auth.token
  if (!token) return
  state.latestLoading = true
  state.latestError = null
  try {
    const settings = await loadAdminSettings(token)
    if (conflict.value !== state) return
    if (nextLocalRevision !== undefined) state.localRevision = nextLocalRevision
    state.latest = cloneSettings(settings)
  } catch (error) {
    if (conflict.value !== state) return
    if (error instanceof ApiError && error.status === 401) return
    if (nextLocalRevision !== undefined) state.localRevision = nextLocalRevision
    state.latestError = error
  } finally {
    if (conflict.value === state) state.latestLoading = false
  }
}

async function openConflict(error: unknown): Promise<void> {
  const localRevision = baseline.value?.revision ?? form.value.revision
  const state = reactive<ConflictState>({
    localRevision,
    latest: null,
    latestLoading: true,
    latestError: null,
    overwriting: false,
  })
  conflict.value = state
  if (!(error instanceof ApiError)) {
    saveError.value = error
  }
  await loadConflictLatest(state)
}

async function persist(revision: number, successKey: MessageKey): Promise<boolean> {
  if (saving.value || !baseline.value) return false
  const token = auth.token
  if (!token) return false
  saveError.value = null
  saveSuccess.value = ''
  actionStatus.value = ''
  showErrors.value = true
  const validated = validateSettingsInput(form.value)
  if (!validated.settings || validated.errors.length > 0) {
    await nextTick()
    summaryRef.value?.focus()
    return false
  }
  saving.value = true
  try {
    const saved = await saveAdminSettings(
      { ...validated.settings, revision },
      token,
    )
    applyLoaded(saved)
    saveSuccess.value = t(successKey, { revision: saved.revision })
    saveError.value = null
    showErrors.value = false
    resetTouched()
    return true
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return false
    if (error instanceof ApiError && error.code === 'SETTINGS_CONFLICT') {
      await openConflict(error)
      return false
    }
    saveError.value = error
    return false
  } finally {
    saving.value = false
  }
}

function saveSettings(): void {
  if (!baseline.value) return
  void persist(baseline.value.revision, 'settings.status.saved')
}

function retrySave(): void {
  if (conflict.value) return
  saveSettings()
}

async function overwriteConflict(): Promise<void> {
  const state = conflict.value
  const token = auth.token
  if (!state || !state.latest || state.overwriting || saving.value || !token) return
  const validated = validateSettingsInput(form.value)
  if (!validated.settings || validated.errors.length > 0) {
    conflict.value = null
    showErrors.value = true
    await nextTick()
    summaryRef.value?.focus()
    return
  }
  state.overwriting = true
  try {
    const saved = await saveAdminSettings(
      { ...validated.settings, revision: state.latest.revision },
      token,
    )
    applyLoaded(saved)
    saveSuccess.value = t('settings.conflict.overwriteSuccess', {
      revision: saved.revision,
    })
    saveError.value = null
    showErrors.value = false
    resetTouched()
    conflict.value = null
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return
    if (error instanceof ApiError && error.code === 'SETTINGS_CONFLICT') {
      const attemptedRevision = state.latest.revision
      state.overwriting = false
      state.latest = null
      state.localRevision = attemptedRevision
      await loadConflictLatest(state)
      return
    }
    state.overwriting = false
    conflict.value = null
    saveError.value = error
  } finally {
    state.overwriting = false
  }
}

function useServerVersion(): void {
  const state = conflict.value
  if (!state || !state.latest || state.overwriting) return
  applyLoaded(state.latest)
  saveSuccess.value = t('settings.status.loadedLatest', { revision: state.latest.revision })
  saveError.value = null
  showErrors.value = false
  resetTouched()
  conflict.value = null
}

function closeConflict(): void {
  if (conflict.value?.overwriting) return
  conflict.value = null
}

function retryConflictLatest(): void {
  const state = conflict.value
  if (!state || state.latestLoading) return
  state.latestError = null
  void loadConflictLatest(state)
}

function requestReset(): void {
  if (!isDirty.value || saving.value) return
  resetConfirmOpen.value = true
}

function confirmReset(): void {
  if (!baseline.value) return
  form.value = cloneSettings(baseline.value)
  resetConfirmOpen.value = false
  saveError.value = null
  showErrors.value = false
  resetTouched()
  saveSuccess.value = t('settings.status.reset')
}

function confirmLeave(): void {
  const target = leaveTarget.value
  leaveTarget.value = null
  if (!target) return
  bypassLeaveGuard = true
  void router.push(target.fullPath).finally(() => {
    bypassLeaveGuard = false
  })
}

function exportObject(): Record<string, unknown> {
  const value = form.value
  const backgrounds: Record<string, string> = {}
  for (const key of BACKGROUND_OPTIONS) {
    const entry = value.backgrounds[key]
    if (entry) backgrounds[key] = entry
  }
  return {
    revision: baseline.value?.revision ?? value.revision,
    name: value.name,
    logo: value.logo,
    avatar: value.avatar,
    signature: value.signature,
    backgrounds,
    accent: value.accent,
    font: value.font,
    opacity: value.opacity,
    blur: value.blur,
    motion: value.motion,
    particles: value.particles,
    navigation: [...value.navigation],
    modules: [...value.modules],
    socials: value.socials.map((social) => ({ ...social })),
    footer: value.footer,
    player: { ...value.player },
    seo: { ...value.seo },
    announcement: value.announcement,
    studio: value.studio,
  }
}

function buildExportJson(): string {
  return JSON.stringify(exportObject(), null, 2)
}

function exportJson(): void {
  const content = buildExportJson()
  const blob = new Blob([content], { type: 'application/json;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = `site-settings-r${baseline.value?.revision ?? form.value.revision}.json`
  document.body.appendChild(anchor)
  anchor.click()
  anchor.remove()
  window.setTimeout(() => URL.revokeObjectURL(url), 0)
  actionStatus.value = t('settings.status.exported')
}

async function copyJson(): Promise<void> {
  try {
    await navigator.clipboard.writeText(buildExportJson())
    actionStatus.value = t('settings.status.copied')
  } catch {
    actionStatus.value = t('settings.status.copyFailed')
  }
}

function handleImportConfirm(imported: SiteSettings): void {
  importOpen.value = false
  if (!baseline.value) return
  const next = cloneSettings(imported)
  next.revision = baseline.value.revision
  form.value = next
  showErrors.value = false
  resetTouched()
  void persist(baseline.value.revision, 'settings.status.imported')
}

function setBackground(key: BackgroundKey, value: string): void {
  if (value) form.value.backgrounds[key] = value
  else delete form.value.backgrounds[key]
}

function backgroundLabel(key: BackgroundKey): string {
  if (key === 'notes') return t('settings.studio.notes')
  if (key === 'articleDetail') return t('settings.fields.backgrounds.articleDetail')
  return `${t(NAVIGATION_LABEL_KEYS[key])}${t('settings.fields.backgrounds.labelSuffix')}`
}

function moveSection(index:number, delta:number) {
  const nav=form.value.studio.nav
  const target=index+delta
  if(target<0 || target>=nav.length) return
  const [entry]=nav.splice(index,1)
  if(entry) nav.splice(target,0,entry)
}
function jumpSetting(event:Event) {
  const select=event.target as HTMLSelectElement
  const item=document.getElementById('settings-'+select.value+'-title')
  if(item) {
    const previewBottom=frame.value ? frame.value.clientHeight + 165 : 165
    const top=window.innerWidth<1024 ? 150 : previewBottom
    window.scrollBy({top:item.getBoundingClientRect().top-top})
  }
  select.value=''
}
const previewOpen=ref(false)
const frame=ref<HTMLIFrameElement>()
const visitor=new URL('/d?settingsPreview=1', location.origin)
visitor.port='5173'
function sendPreview(){
  const value=validation.value.settings
  if (value && previewOpen.value) frame.value?.contentWindow?.postMessage({
    type:'settings-preview', value:JSON.parse(JSON.stringify(value)),
  },visitor.origin)
}
watch(validation,sendPreview)
function ready(event:MessageEvent){
  if(event.origin===visitor.origin && event.source===frame.value?.contentWindow && event.data?.type==='settings-ready')sendPreview()
}
onMounted(()=>window.addEventListener('message',ready))
onBeforeUnmount(()=>window.removeEventListener('message',ready))

function addSocial(): void {
  if (form.value.socials.length >= 10) return
  form.value.socials.push({ label: '', url: '' })
}

function removeSocial(index: number): void {
  form.value.socials.splice(index, 1)
}

function socialLabel(index: number): string {
  const social = form.value.socials[index]
  const raw = social?.label?.trim()
  return raw ? raw : String(index + 1)
}

function handleBeforeUnload(event: BeforeUnloadEvent): void {
  if (!isDirty.value) return
  event.preventDefault()
  event.returnValue = ''
}

onMounted(() => {
  window.addEventListener('beforeunload', handleBeforeUnload)
  void loadSettings()
  void nextTick(() => {
    headingRef.value?.focus({ preventScroll: true })
  })
})

onBeforeUnmount(() => {
  window.removeEventListener('beforeunload', handleBeforeUnload)
  loadSeq += 1
})

onBeforeRouteLeave((to) => {
  if (bypassLeaveGuard) {
    bypassLeaveGuard = false
    return true
  }
  if (!isDirty.value || !auth.hasSession) return true
  leaveTarget.value = { fullPath: to.fullPath }
  return false
})
</script>

<template>
  <div class="settings-page">
    <header class="page-head">
      <div class="page-head__top">
        <div>
          <p class="page-eyebrow">{{ t('settings.eyebrow') }}</p>
          <h1 ref="headingRef" class="page-title" tabindex="-1">{{ t('settings.title') }}</h1>
        </div>
        <div class="page-head__actions">
          <el-button
            class="head-button"
            :disabled="!isDirty || saving"
            @click="requestReset"
          >
            <el-icon aria-hidden="true">
              <Refresh />
            </el-icon>
            <span>{{ t('settings.actions.reset') }}</span>
          </el-button>

        </div>
      </div>
      <p class="page-subtitle">{{ t('settings.subtitle') }}</p>
      <p v-if="loaded" class="revision-badge">
        {{ t('settings.revision.label', { revision: baseline?.revision ?? form.revision }) }}
      </p>
    </header>

    <ErrorNotice
      v-if="loadError"
      variant="panel"
      :error="loadError"
      :title="t('settings.loadError.title')"
      :description="t('settings.loadError.description')"
      show-retry
      :retrying="loading"
      :retry-label="t('common.retry')"
      @retry="loadSettings"
    />

    <div
      v-else-if="!loaded && loading"
      class="state-panel glass-surface"
      role="status"
      aria-live="polite"
    >
      <el-icon class="spin" :size="22" aria-hidden="true">
        <Refresh />
      </el-icon>
      <p class="state-title">{{ t('settings.loading') }}</p>
    </div>

    <template v-else-if="loaded">
      <div class="studio-status">
        <select class="jump-setting" :aria-label="t('settings.title')" @change="jumpSetting">
          <option value="">{{ t('settings.title') }}</option>
          <option value="home">{{ t('settings.studio.home') }}</option>
          <option value="reading">{{ t('settings.studio.reading') }}</option>
          <option v-for="key in ['basic','appearance','backgrounds','nav','socials','player','seo','importExport']" :key="key" :value="key==='importExport'?'import-export':key">
            {{ key==='nav'?t('settings.studio.nav'):t(('settings.sections.'+key) as MessageKey) }}
          </option>
        </select>
        <strong>{{ t(isDirty?'settings.studio.draft':'settings.studio.saved') }} · r{{ baseline?.revision }}</strong>
        <small>{{ t('settings.studio.hint') }}</small>
        <el-button :aria-pressed="previewOpen" @click="previewOpen=!previewOpen">{{ t('settings.studio.preview') }}</el-button>
          <el-button
            type="primary"
            class="head-button"
            :loading="saving"
            :disabled="!loaded || saving || !isDirty"
            :aria-busy="saving"
            @click="saveSettings"
          >
            <el-icon v-if="!saving" aria-hidden="true">
              <CircleCheck />
            </el-icon>
            <span>{{ saving ? t('settings.actions.saving') : t('settings.actions.save') }}</span>
          </el-button>
      </div>
      <iframe v-if="previewOpen" ref="frame" class="live-preview" :src="visitor.href" :title="t('settings.studio.preview')" @load="sendPreview" />
      <el-card class="glass-card settings-card" shadow="never">
        <section class="settings-section">
          <div class="section-line">
            <h2 id="settings-home-title" class="section-title">{{ t('settings.studio.home') }}</h2>
            <el-button @click="form.studio={...studioDefaults(),nav:form.studio.nav}">{{ t('settings.studio.reset') }}</el-button>
          </div>
          <p class="section-hint">{{ t('settings.studio.homeHint') }}</p>
          <div class="studio-fields">
            <label v-for="key in (['title','button','url'] as const)" :key="key">{{ t(('settings.studio.'+key) as MessageKey) }}
              <el-input v-model="form.studio[key]" :maxlength="key==='title'?60:key==='url'?500:40" :placeholder="key==='title'?form.name:key==='url'?'/d/notes':''" />
            </label>
            <label>{{ t('settings.studio.theme') }}
              <el-select v-model="form.studio.theme">
                <el-option v-for="key in ['system','dark','light','time']" :key="key" :value="key" :label="t(('settings.studio.'+key) as MessageKey)" />
              </el-select>
            </label>
          </div>
          <h2 id="settings-reading-title" class="section-title">{{ t('settings.studio.reading') }}</h2>
          <p class="section-hint">{{ t('settings.studio.readingHint') }}</p>
          <div class="studio-fields">
            <label v-for="item in ([['size',15,23],['width',560,900],['leading',150,240]] as const)" :key="item[0]">{{ t(('settings.studio.'+item[0]) as MessageKey) }}
              <el-input-number v-model="form.studio[item[0]]" :min="item[1]" :max="item[2]" :precision="0" />
            </label>
            <label v-for="key in (['sparkle','numbers','progress'] as const)" :key="key">{{ t(('settings.studio.'+key) as MessageKey) }}
              <el-switch v-model="form.studio[key]" />
            </label>
          </div>
        </section>
      </el-card>
      <div
        v-if="saveSuccess"
        class="status-banner status-banner--success"
        role="status"
        aria-live="polite"
      >
        <el-icon :size="18" aria-hidden="true">
          <CircleCheck />
        </el-icon>
        <span>{{ saveSuccess }}</span>
      </div>

      <ErrorNotice
        v-if="saveError"
        variant="panel"
        :error="saveError"
        :title="t('settings.saveError.title')"
        :description="t('settings.saveError.description')"
        show-retry
        :retrying="saving"
        :retry-label="t('common.retry')"
        @retry="retrySave"
      />

      <div
        v-if="showErrors && validation.errors.length > 0"
        ref="summaryRef"
        class="validation-summary"
        role="alert"
        tabindex="-1"
      >
        <p class="validation-summary__title">
          {{ t('settings.validationSummary', { count: validation.errors.length }) }}
        </p>
        <ul class="validation-summary__list">
          <li v-for="(error, index) in validation.errors" :key="`${error.path}-${error.key}-${index}`">
            <code v-if="error.path" class="error-path">{{ error.path }}</code>
            <span>{{ t(error.key, error.params) }}</span>
          </li>
        </ul>
      </div>

      <el-card class="glass-card settings-card" shadow="never">
        <section class="settings-section" aria-labelledby="settings-basic-title">
          <div class="section-head">
            <h2 id="settings-basic-title" class="section-title">
              {{ t('settings.sections.basic') }}
            </h2>
            <p class="section-hint">{{ t('settings.sections.basicHint') }}</p>
          </div>

          <div class="field-grid">
            <div class="field field--full" :class="{ 'has-error': !!fieldError('name') }">
              <label class="field-label" for="settings-name">
                {{ t('settings.fields.name.label') }}
              </label>
              <el-input
                id="settings-name"
                v-model="form.name"
                size="large"
                autocomplete="off"
                :placeholder="t('settings.fields.name.placeholder')"
                :aria-invalid="fieldError('name') ? 'true' : undefined"
                :aria-describedby="fieldError('name') ? 'settings-name-error' : 'settings-name-hint'"
                @blur="touch('name')"
              />
              <p v-if="fieldError('name')" id="settings-name-error" class="field-error">
                {{ fieldError('name') }}
              </p>
              <p v-else id="settings-name-hint" class="field-hint">
                {{ t('settings.fields.name.hint') }}
                <span class="char-count">{{ charCount(form.name.trim()) }} / 40</span>
              </p>
            </div>

            <div class="field" :class="{ 'has-error': !!fieldError('logo') }">
              <span class="field-label">{{ t('settings.fields.logo.label') }}</span>
              <MediaPicker
                v-model="form.logo"
                :field-label="t('settings.fields.logo.label')"
              />
              <p v-if="fieldError('logo')" class="field-error">{{ fieldError('logo') }}</p>
              <p v-else class="field-hint">{{ t('settings.fields.logo.hint') }}</p>
            </div>

            <div class="field" :class="{ 'has-error': !!fieldError('avatar') }">
              <span class="field-label">{{ t('settings.fields.avatar.label') }}</span>
              <MediaPicker
                v-model="form.avatar"
                :field-label="t('settings.fields.avatar.label')"
              />
              <p v-if="fieldError('avatar')" class="field-error">{{ fieldError('avatar') }}</p>
              <p v-else class="field-hint">{{ t('settings.fields.avatar.hint') }}</p>
            </div>

            <div class="field field--full" :class="{ 'has-error': !!fieldError('signature') }">
              <label class="field-label" for="settings-signature">
                {{ t('settings.fields.signature.label') }}
              </label>
              <el-input
                id="settings-signature"
                v-model="form.signature"
                type="textarea"
                :rows="2"
                resize="vertical"
                :placeholder="t('settings.fields.signature.placeholder')"
                :aria-invalid="fieldError('signature') ? 'true' : undefined"
                :aria-describedby="
                  fieldError('signature') ? 'settings-signature-error' : 'settings-signature-hint'
                "
                @blur="touch('signature')"
              />
              <p v-if="fieldError('signature')" id="settings-signature-error" class="field-error">
                {{ fieldError('signature') }}
              </p>
              <p v-else id="settings-signature-hint" class="field-hint">
                {{ t('settings.fields.signature.hint') }}
                <span class="char-count">{{ charCount(form.signature) }} / 200</span>
              </p>
            </div>

            <div class="field field--full" :class="{ 'has-error': !!fieldError('announcement') }">
              <label class="field-label" for="settings-announcement">
                {{ t('settings.fields.announcement.label') }}
              </label>
              <el-input
                id="settings-announcement"
                v-model="form.announcement"
                type="textarea"
                :rows="2"
                resize="vertical"
                :placeholder="t('settings.fields.announcement.placeholder')"
                :aria-invalid="fieldError('announcement') ? 'true' : undefined"
                :aria-describedby="
                  fieldError('announcement')
                    ? 'settings-announcement-error'
                    : 'settings-announcement-hint'
                "
                @blur="touch('announcement')"
              />
              <p
                v-if="fieldError('announcement')"
                id="settings-announcement-error"
                class="field-error"
              >
                {{ fieldError('announcement') }}
              </p>
              <p v-else id="settings-announcement-hint" class="field-hint">
                {{ t('settings.fields.announcement.hint') }}
                <span class="char-count">{{ charCount(form.announcement) }} / 500</span>
              </p>
            </div>

            <div class="field field--full" :class="{ 'has-error': !!fieldError('footer') }">
              <label class="field-label" for="settings-footer">
                {{ t('settings.fields.footer.label') }}
              </label>
              <el-input
                id="settings-footer"
                v-model="form.footer"
                type="textarea"
                :rows="2"
                resize="vertical"
                :placeholder="t('settings.fields.footer.placeholder')"
                :aria-invalid="fieldError('footer') ? 'true' : undefined"
                :aria-describedby="fieldError('footer') ? 'settings-footer-error' : 'settings-footer-hint'"
                @blur="touch('footer')"
              />
              <p v-if="fieldError('footer')" id="settings-footer-error" class="field-error">
                {{ fieldError('footer') }}
              </p>
              <p v-else id="settings-footer-hint" class="field-hint">
                {{ t('settings.fields.footer.hint') }}
                <span class="char-count">{{ charCount(form.footer) }} / 200</span>
              </p>
            </div>
          </div>
        </section>
      </el-card>

      <el-card class="glass-card settings-card" shadow="never">
        <section class="settings-section" aria-labelledby="settings-appearance-title">
          <div class="section-head">
            <h2 id="settings-appearance-title" class="section-title">
              {{ t('settings.sections.appearance') }}
            </h2>
            <p class="section-hint">{{ t('settings.sections.appearanceHint') }}</p>
          </div>

          <div class="field-grid">
            <div class="field" :class="{ 'has-error': !!fieldError('accent') }">
              <label class="field-label" for="settings-accent">
                {{ t('settings.fields.accent.label') }}
              </label>
              <div class="accent-row">
                <input
                  id="settings-accent-color"
                  v-model="form.accent"
                  type="color"
                  class="accent-color"
                  :aria-label="t('settings.fields.accent.label')"
                  @blur="touch('accent')"
                />
                <el-input
                  id="settings-accent"
                  v-model="form.accent"
                  size="large"
                  class="accent-text"
                  maxlength="7"
                  autocomplete="off"
                  :placeholder="t('settings.fields.accent.placeholder')"
                  :aria-invalid="fieldError('accent') ? 'true' : undefined"
                  :aria-describedby="
                    fieldError('accent') ? 'settings-accent-error' : 'settings-accent-hint'
                  "
                  @blur="touch('accent')"
                />
              </div>
              <div
                class="accent-presets"
                role="group"
                :aria-label="t('settings.fields.accent.presetsLabel')"
              >
                <button
                  v-for="preset in ACCENT_PRESETS"
                  :key="preset"
                  type="button"
                  class="accent-preset"
                  :class="{ 'is-active': form.accent.toLowerCase() === preset.toLowerCase() }"
                  :style="{ backgroundColor: preset }"
                  :aria-label="t('settings.fields.accent.presetAria', { color: preset })"
                  :title="preset"
                  @click="form.accent = preset"
                >
                  <el-icon
                    v-if="form.accent.toLowerCase() === preset.toLowerCase()"
                    :size="14"
                    aria-hidden="true"
                  >
                    <CircleCheck />
                  </el-icon>
                </button>
              </div>
              <p v-if="fieldError('accent')" id="settings-accent-error" class="field-error">
                {{ fieldError('accent') }}
              </p>
              <p v-else id="settings-accent-hint" class="field-hint">
                {{ t('settings.fields.accent.hint') }}
              </p>
            </div>

            <div class="field" :class="{ 'has-error': !!fieldError('font') }">
              <label class="field-label" for="settings-font">
                {{ t('settings.fields.font.label') }}
              </label>
              <el-select
                id="settings-font"
                v-model="form.font"
                size="large"
                class="full-width"
                :aria-label="t('settings.fields.font.label')"
                @change="touch('font')"
              >
                <el-option
                  v-for="font in FONT_OPTIONS"
                  :key="font"
                  :label="t(FONT_LABEL_KEYS[font])"
                  :value="font"
                />
              </el-select>
              <p v-if="fieldError('font')" class="field-error">{{ fieldError('font') }}</p>
            </div>

            <div class="field" :class="{ 'has-error': !!fieldError('opacity') }">
              <label class="field-label" for="settings-opacity-number">
                {{ t('settings.fields.opacity.label') }}
              </label>
              <div class="slider-row">
                <el-slider
                  v-model="form.opacity"
                  class="slider-control"
                  :min="40"
                  :max="100"
                  :step="1"
                  :aria-label="t('settings.fields.opacity.label')"
                  @change="touch('opacity')"
                />
                <el-input-number
                  id="settings-opacity-number"
                  v-model="form.opacity"
                  class="number-control"
                  :min="40"
                  :max="100"
                  :step="1"
                  :precision="0"
                  step-strictly
                  controls-position="right"
                  :aria-label="t('settings.fields.opacity.label')"
                  @change="touch('opacity')"
                />
              </div>
              <p v-if="fieldError('opacity')" class="field-error">{{ fieldError('opacity') }}</p>
              <p v-else class="field-hint">{{ t('settings.fields.opacity.hint') }}</p>
            </div>

            <div class="field" :class="{ 'has-error': !!fieldError('blur') }">
              <label class="field-label" for="settings-blur-number">
                {{ t('settings.fields.blur.label') }}
              </label>
              <div class="slider-row">
                <el-slider
                  v-model="form.blur"
                  class="slider-control"
                  :min="0"
                  :max="32"
                  :step="1"
                  :aria-label="t('settings.fields.blur.label')"
                  @change="touch('blur')"
                />
                <el-input-number
                  id="settings-blur-number"
                  v-model="form.blur"
                  class="number-control"
                  :min="0"
                  :max="32"
                  :step="1"
                  :precision="0"
                  step-strictly
                  controls-position="right"
                  :aria-label="t('settings.fields.blur.label')"
                  @change="touch('blur')"
                />
              </div>
              <p v-if="fieldError('blur')" class="field-error">{{ fieldError('blur') }}</p>
              <p v-else class="field-hint">{{ t('settings.fields.blur.hint') }}</p>
            </div>

            <div class="field field--full switch-field">
              <div class="switch-copy">
                <span class="field-label">{{ t('settings.fields.motion.label') }}</span>
                <p class="field-hint">{{ t('settings.fields.motion.hint') }}</p>
              </div>
              <el-switch
                v-model="form.motion"
                :aria-label="t('settings.fields.motion.label')"
              />
            </div>

            <div class="field field--full switch-field">
              <div class="switch-copy">
                <span class="field-label">{{ t('settings.fields.particles.label') }}</span>
                <p class="field-hint">{{ t('settings.fields.particles.hint') }}</p>
              </div>
              <el-switch
                v-model="form.particles"
                :aria-label="t('settings.fields.particles.label')"
              />
            </div>
          </div>
        </section>
      </el-card>

      <el-card class="glass-card settings-card" shadow="never">
        <section class="settings-section" aria-labelledby="settings-backgrounds-title">
          <div class="section-head">
            <h2 id="settings-backgrounds-title" class="section-title">
              {{ t('settings.sections.backgrounds') }}
            </h2>
            <p class="section-hint">{{ t('settings.sections.backgroundsHint') }}</p>
          </div>

          <p v-if="fieldError('backgrounds')" class="field-error">{{ fieldError('backgrounds') }}</p>

          <div class="background-grid">
            <div
              v-for="option in BACKGROUND_OPTIONS"
              :key="option"
              class="field"
              :class="{ 'has-error': !!fieldError(`backgrounds.${option}`) }"
            >
              <span class="field-label">{{ backgroundLabel(option) }}</span>
              <MediaPicker
                :model-value="form.backgrounds[option] ?? ''"
                :field-label="backgroundLabel(option)"
                @update:model-value="(value: string) => setBackground(option, value)"
              />
              <p v-if="fieldError(`backgrounds.${option}`)" class="field-error">
                {{ fieldError(`backgrounds.${option}`) }}
              </p>
            </div>
          </div>
        </section>
      </el-card>

      <el-card class="glass-card settings-card" shadow="never">
        <section class="settings-section">
          <h2 id="settings-nav-title" class="section-title">{{ t('settings.studio.nav') }}</h2>
          <p class="section-hint">{{ t('settings.studio.navHint') }}</p>
          <div v-for="(key,i) in form.studio.nav" :key="key" class="section-line">
            <span>{{ t(('settings.studio.'+key) as MessageKey) }}</span>
            <el-button :icon="ArrowUp" :disabled="!i" :aria-label="t('settings.fields.navigation.moveUp')" @click="moveSection(i,-1)" />
            <el-button :icon="ArrowDown" :disabled="i===form.studio.nav.length-1" :aria-label="t('settings.fields.navigation.moveDown')" @click="moveSection(i,1)" />
            <el-button :disabled="key==='home'" @click="form.studio.nav.splice(i,1)">{{ t('settings.fields.navigation.remove') }}</el-button>
          </div>
          <div>
            <el-button v-for="key in sections.filter(k=>!form.studio.nav.includes(k))" :key="key" :icon="Plus" @click="form.studio.nav.push(key)">{{ t(('settings.studio.'+key) as MessageKey) }}</el-button>
          </div>
        </section>
      </el-card>

      <el-card class="glass-card settings-card" shadow="never">
        <section class="settings-section" aria-labelledby="settings-socials-title">
          <div class="section-head">
            <h2 id="settings-socials-title" class="section-title">
              {{ t('settings.sections.socials') }}
            </h2>
            <p class="section-hint">{{ t('settings.sections.socialsHint') }}</p>
          </div>

          <p class="socials-count">
            {{ t('settings.fields.socials.count', { count: form.socials.length, max: 10 }) }}
          </p>
          <p v-if="fieldError('socials')" class="field-error" role="alert">
            {{ fieldError('socials') }}
          </p>

          <ul v-if="form.socials.length > 0" class="social-list">
            <li v-for="(social, index) in form.socials" :key="index" class="social-row">
              <div class="social-row__head">
                <h3 class="block-title">
                  {{ t('settings.fields.socials.rowLabel', { index: index + 1 }) }}
                </h3>
                <el-button
                  class="order-button"
                  :aria-label="
                    t('settings.fields.socials.removeAria', { label: socialLabel(index) })
                  "
                  @click="removeSocial(index)"
                >
                  <el-icon aria-hidden="true">
                    <Delete />
                  </el-icon>
                  <span>{{ t('settings.fields.socials.remove') }}</span>
                </el-button>
              </div>
              <div class="social-fields">
                <div
                  class="field"
                  :class="{ 'has-error': !!fieldError(`socials.${index}.label`) }"
                >
                  <label class="field-label" :for="`settings-social-label-${index}`">
                    {{ t('settings.fields.socials.label') }}
                  </label>
                  <el-input
                    :id="`settings-social-label-${index}`"
                    v-model="social.label"
                    size="large"
                    autocomplete="off"
                    :placeholder="t('settings.fields.socials.labelPlaceholder')"
                    :aria-invalid="
                      fieldError(`socials.${index}.label`) ? 'true' : undefined
                    "
                    :aria-describedby="
                      fieldError(`socials.${index}.label`)
                        ? `settings-social-label-${index}-error`
                        : undefined
                    "
                    @blur="touch('socials.' + index + '.label')"
                  />
                  <p
                    v-if="fieldError(`socials.${index}.label`)"
                    :id="`settings-social-label-${index}-error`"
                    class="field-error"
                  >
                    {{ fieldError(`socials.${index}.label`) }}
                  </p>
                </div>
                <div
                  class="field"
                  :class="{ 'has-error': !!fieldError(`socials.${index}.url`) }"
                >
                  <label class="field-label" :for="`settings-social-url-${index}`">
                    {{ t('settings.fields.socials.url') }}
                  </label>
                  <el-input
                    :id="`settings-social-url-${index}`"
                    v-model="social.url"
                    size="large"
                    autocomplete="off"
                    inputmode="url"
                    :placeholder="t('settings.fields.socials.urlPlaceholder')"
                    :aria-invalid="fieldError(`socials.${index}.url`) ? 'true' : undefined"
                    :aria-describedby="
                      fieldError(`socials.${index}.url`)
                        ? `settings-social-url-${index}-error`
                        : undefined
                    "
                    @blur="touch('socials.' + index + '.url')"
                  />
                  <p
                    v-if="fieldError(`socials.${index}.url`)"
                    :id="`settings-social-url-${index}-error`"
                    class="field-error"
                  >
                    {{ fieldError(`socials.${index}.url`) }}
                  </p>
                </div>
              </div>
            </li>
          </ul>
          <p v-else class="empty-inline">{{ t('settings.fields.socials.empty') }}</p>

          <div class="section-actions">
            <el-button
              type="primary"
              plain
              class="order-button"
              :disabled="form.socials.length >= 10"
              @click="addSocial"
            >
              <el-icon aria-hidden="true">
                <Plus />
              </el-icon>
              <span>{{ t('settings.fields.socials.add') }}</span>
            </el-button>
          </div>
        </section>
      </el-card>

      <div class="two-column-cards">
        <el-card class="glass-card settings-card" shadow="never">
          <section class="settings-section" aria-labelledby="settings-player-title">
            <div class="section-head">
              <h2 id="settings-player-title" class="section-title">
                {{ t('settings.sections.player') }}
              </h2>
              <p class="section-hint">{{ t('settings.sections.playerHint') }}</p>
            </div>

            <div class="field-grid">
              <div class="field field--full switch-field">
                <div class="switch-copy">
                  <span class="field-label">{{ t('settings.fields.player.enabled.label') }}</span>
                  <p class="field-hint">{{ t('settings.fields.player.enabled.hint') }}</p>
                </div>
                <el-switch
                  v-model="form.player.enabled"
                  :aria-label="t('settings.fields.player.enabled.label')"
                />
              </div>

              <div class="field field--full" :class="{ 'has-error': !!fieldError('player.volume') }">
                <label class="field-label" for="settings-player-volume">
                  {{ t('settings.fields.player.volume.label') }}
                </label>
                <div class="slider-row">
                  <el-slider
                    v-model="form.player.volume"
                    class="slider-control"
                    :min="0"
                    :max="100"
                    :step="1"
                    :aria-label="t('settings.fields.player.volume.label')"
                    @change="touch('player.volume')"
                  />
                  <el-input-number
                    id="settings-player-volume"
                    v-model="form.player.volume"
                    class="number-control"
                    :min="0"
                    :max="100"
                    :step="1"
                    :precision="0"
                    step-strictly
                    controls-position="right"
                    :aria-label="t('settings.fields.player.volume.label')"
                    @change="touch('player.volume')"
                  />
                </div>
                <p v-if="fieldError('player.volume')" class="field-error">
                  {{ fieldError('player.volume') }}
                </p>
                <p v-else class="field-hint">{{ t('settings.fields.player.volume.hint') }}</p>
              </div>
            </div>
          </section>
        </el-card>

        <el-card class="glass-card settings-card" shadow="never">
          <section class="settings-section" aria-labelledby="settings-seo-title">
            <div class="section-head">
              <h2 id="settings-seo-title" class="section-title">
                {{ t('settings.sections.seo') }}
              </h2>
              <p class="section-hint">{{ t('settings.sections.seoHint') }}</p>
            </div>

            <div class="field-grid">
              <div class="field field--full" :class="{ 'has-error': !!fieldError('seo.title') }">
                <label class="field-label" for="settings-seo-title-input">
                  {{ t('settings.fields.seo.title.label') }}
                </label>
                <el-input
                  id="settings-seo-title-input"
                  v-model="form.seo.title"
                  size="large"
                  autocomplete="off"
                  :placeholder="t('settings.fields.seo.title.placeholder')"
                  :aria-invalid="fieldError('seo.title') ? 'true' : undefined"
                  :aria-describedby="
                    fieldError('seo.title') ? 'settings-seo-title-error' : 'settings-seo-title-hint'
                  "
                  @blur="touch('seo.title')"
                />
                <p v-if="fieldError('seo.title')" id="settings-seo-title-error" class="field-error">
                  {{ fieldError('seo.title') }}
                </p>
                <p v-else id="settings-seo-title-hint" class="field-hint">
                  {{ t('settings.fields.seo.title.hint') }}
                  <span class="char-count">{{ charCount(form.seo.title) }} / 100</span>
                </p>
              </div>

              <div
                class="field field--full"
                :class="{ 'has-error': !!fieldError('seo.description') }"
              >
                <label class="field-label" for="settings-seo-description">
                  {{ t('settings.fields.seo.description.label') }}
                </label>
                <el-input
                  id="settings-seo-description"
                  v-model="form.seo.description"
                  type="textarea"
                  :rows="3"
                  resize="vertical"
                  :placeholder="t('settings.fields.seo.description.placeholder')"
                  :aria-invalid="fieldError('seo.description') ? 'true' : undefined"
                  :aria-describedby="
                    fieldError('seo.description')
                      ? 'settings-seo-description-error'
                      : 'settings-seo-description-hint'
                  "
                  @blur="touch('seo.description')"
                />
                <p
                  v-if="fieldError('seo.description')"
                  id="settings-seo-description-error"
                  class="field-error"
                >
                  {{ fieldError('seo.description') }}
                </p>
                <p v-else id="settings-seo-description-hint" class="field-hint">
                  {{ t('settings.fields.seo.description.hint') }}
                  <span class="char-count">{{ charCount(form.seo.description) }} / 300</span>
                </p>
              </div>
            </div>
          </section>
        </el-card>
      </div>

      <el-card class="glass-card settings-card" shadow="never">
        <section class="settings-section" aria-labelledby="settings-import-export-title">
          <div class="section-head">
            <h2 id="settings-import-export-title" class="section-title">
              {{ t('settings.sections.importExport') }}
            </h2>
            <p class="section-hint">{{ t('settings.sections.importExportHint') }}</p>
          </div>

          <div class="io-actions">
            <div class="io-action">
              <el-button type="primary" plain class="head-button" @click="exportJson">
                <el-icon aria-hidden="true">
                  <Download />
                </el-icon>
                <span>{{ t('settings.actions.export') }}</span>
              </el-button>
              <p class="field-hint">{{ t('settings.fields.importExport.exportHint') }}</p>
            </div>
            <div class="io-action">
              <el-button class="head-button" @click="copyJson">
                <el-icon aria-hidden="true">
                  <Download />
                </el-icon>
                <span>{{ t('settings.actions.copyJson') }}</span>
              </el-button>
              <p class="field-hint">{{ t('settings.fields.importExport.copyHint') }}</p>
            </div>
            <div class="io-action">
              <el-button class="head-button" @click="importOpen = true">
                <el-icon aria-hidden="true">
                  <Upload />
                </el-icon>
                <span>{{ t('settings.actions.import') }}</span>
              </el-button>
              <p class="field-hint">{{ t('settings.fields.importExport.importHint') }}</p>
            </div>
          </div>
          <p v-if="actionStatus" class="action-status" role="status" aria-live="polite">
            {{ actionStatus }}
          </p>
        </section>
      </el-card>
    </template>

    <ImportDialog
      v-model="importOpen"
      :current-revision="baseline?.revision ?? 0"
      @confirm="handleImportConfirm"
    />

    <el-dialog
      v-model="conflictDialogVisible"
      :title="t('settings.conflict.title')"
      width="min(36rem, calc(100vw - 2rem))"
      align-center
      :close-on-click-modal="false"
      :close-on-press-escape="!conflict?.overwriting"
      :show-close="!conflict?.overwriting"
      class="conflict-dialog"
    >
      <div v-if="conflict" class="conflict-body">
        <p class="conflict-description">
          {{
            t('settings.conflict.description', {
              localRevision: conflict.localRevision,
              serverRevision: conflictServerRevision ?? '…',
            })
          }}
        </p>

        <p v-if="conflict.latestLoading" class="conflict-status" role="status">
          <el-icon class="spin" :size="16" aria-hidden="true">
            <Refresh />
          </el-icon>
          <span>{{ t('settings.conflict.loadingLatest') }}</span>
        </p>

        <ErrorNotice
          v-else-if="conflict.latestError"
          :error="conflict.latestError"
          title=""
          :description="t('settings.conflict.loadLatestError')"
          show-retry
          :retry-label="t('settings.conflict.retry')"
          @retry="retryConflictLatest"
        />

        <template v-else-if="conflict.latest">
          <p class="conflict-summary">
            {{
              t('settings.conflict.latestSummary', {
                name: conflict.latest.name,
                revision: conflict.latest.revision,
              })
            }}
          </p>

          <div class="conflict-options">
            <div class="conflict-option">
              <el-button
                class="head-button"
                :disabled="conflict.overwriting || saving"
                @click="useServerVersion"
              >
                {{ t('settings.conflict.useServer') }}
              </el-button>
              <p class="field-hint">{{ t('settings.conflict.useServerHint') }}</p>
            </div>

            <div class="conflict-option">
              <el-button
                type="danger"
                plain
                class="head-button"
                :loading="conflict.overwriting"
                :disabled="conflict.overwriting || saving"
                :aria-busy="conflict.overwriting"
                @click="overwriteConflict"
              >
                {{ t('settings.conflict.overwrite') }}
              </el-button>
              <p class="field-hint">{{ t('settings.conflict.overwriteHint') }}</p>
            </div>
          </div>
        </template>
      </div>

      <template #footer>
        <div class="conflict-footer">
          <el-button
            class="head-button"
            :disabled="conflict?.overwriting"
            @click="closeConflict"
          >
            {{ t('settings.conflict.keepEditing') }}
          </el-button>
        </div>
      </template>
    </el-dialog>

    <ConfirmDialog
      v-model="leaveDialogVisible"
      :title="t('settings.leave.title')"
      :message="t('settings.leave.message')"
      :confirm-text="t('settings.leave.confirm')"
      :cancel-text="t('settings.leave.cancel')"
      tone="danger"
      @confirm="confirmLeave"
    />

    <ConfirmDialog
      v-model="resetConfirmOpen"
      :title="t('settings.resetConfirm.title')"
      :message="t('settings.resetConfirm.message')"
      :confirm-text="t('settings.resetConfirm.confirm')"
      :cancel-text="t('settings.resetConfirm.cancel')"
      tone="danger"
      @confirm="confirmReset"
    />
  </div>
</template>

<style scoped>
.jump-setting {color:var(--accent);background:var(--glass);font:inherit;font-size:14px;max-width:9rem}
.studio-status,.section-line {display:flex;align-items:center;gap:8px;flex-wrap:wrap}
.studio-status {position:sticky;top:69px;background:var(--glass);border-bottom:1px solid var(--edge);padding:12px 16px;z-index:6}
.studio-status small {flex:1;min-width:150px;color:var(--muted)}
.section-line>:first-child {flex:1}
.studio-fields {display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,210px),1fr));gap:18px}
.studio-fields label {display:grid;gap:6px;font-size:14px}
.live-preview {position:sticky;top:132px;z-index:5;width:100%;height:38vh;border:1px solid var(--edge);border-radius:12px;background:var(--glass)}
@media(max-width:1023px){.studio-status,.live-preview {position:static}}

.settings-page {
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

.page-head__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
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

.revision-badge {
  align-self: flex-start;
  padding: 0.2rem 0.625rem;
  border: 1px solid color-mix(in srgb, var(--accent) 35%, var(--edge));
  border-radius: 999px;
  background-color: color-mix(in srgb, var(--accent) 8%, transparent);
  color: var(--accent);
  font-family: var(--mono);
  font-size: 0.8125rem;
  line-height: 1.5;
}

.head-button {
  min-height: 2.75rem;
  margin-left: 0;
  padding: 0 1.125rem;
  border-radius: 999px;
}

.head-button :deep(.el-icon) {
  margin-right: 0.35rem;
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
  font-size: 1.125rem;
  line-height: 1.4;
}

.status-banner {
  display: flex;
  align-items: flex-start;
  gap: 0.5rem;
  padding: 0.75rem 1rem;
  border-radius: 0.875rem;
  font-size: 0.9375rem;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.status-banner--success {
  border: 1px solid color-mix(in srgb, var(--accent) 35%, transparent);
  background-color: color-mix(in srgb, var(--accent) 10%, var(--paper));
  color: var(--ink);
}

.status-banner .el-icon {
  flex: none;
  margin-top: 0.15rem;
  color: var(--accent);
}

.validation-summary {
  padding: 0.875rem 1rem;
  border: 1px solid color-mix(in srgb, var(--danger) 35%, transparent);
  border-radius: 0.875rem;
  background-color: color-mix(in srgb, var(--danger) 8%, var(--paper));
}

.validation-summary:focus {
  outline: 2px solid var(--danger);
  outline-offset: 2px;
}

.validation-summary__title {
  margin-bottom: 0.375rem;
  color: var(--danger);
  font-size: 0.9375rem;
  font-weight: 600;
  line-height: 1.5;
}

.validation-summary__list {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  margin: 0;
  padding-left: 1.25rem;
  color: var(--danger);
  font-size: 0.875rem;
  line-height: 1.55;
  overflow-wrap: anywhere;
}

.error-path {
  margin-right: 0.375rem;
  padding: 0.0625rem 0.375rem;
  border-radius: 0.375rem;
  background-color: color-mix(in srgb, var(--danger) 12%, transparent);
  font-family: var(--mono);
  font-size: 0.8125rem;
}

.settings-card {
  overflow: visible;
}

.settings-section {
  display: flex;
  flex-direction: column;
  gap: 1rem;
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

.field-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 1.125rem 1.25rem;
}

.two-column-cards {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: clamp(1rem, 2.5vw, 1.5rem);
}

@media (min-width: 64rem) {
  .two-column-cards {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    align-items: start;
  }

  .field-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .field--full {
    grid-column: 1 / -1;
  }
}

.field {
  display: flex;
  flex-direction: column;
  gap: 0.375rem;
  min-width: 0;
}

.field-label {
  color: var(--ink);
  font-size: 0.9375rem;
  font-weight: 600;
  line-height: 1.45;
}

.field-hint {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.field-error {
  color: var(--danger);
  font-size: 0.875rem;
  line-height: 1.55;
  overflow-wrap: anywhere;
}

.char-count {
  display: inline-block;
  margin-left: 0.375rem;
  color: var(--muted);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.full-width {
  width: 100%;
}

.accent-row {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}

.accent-color {
  flex: none;
  width: 2.75rem;
  height: 2.75rem;
  padding: 0.125rem;
  border: 1px solid var(--edge);
  border-radius: 0.75rem;
  background-color: var(--paper);
  cursor: pointer;
}

.accent-color:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: 2px;
}

.accent-text {
  flex: 1 1 auto;
  min-width: 0;
}

.accent-presets {
  display: flex;
  flex-wrap: wrap;
  gap: 0.375rem;
}

.accent-preset {
  display: inline-grid;
  width: 2.75rem;
  height: 2.75rem;
  padding: 0;
  place-items: center;
  border: 2px solid transparent;
  border-radius: 999px;
  box-shadow: 0 0 0 1px color-mix(in srgb, var(--ink) 20%, transparent);
  color: #fff;
  cursor: pointer;
}

.accent-preset.is-active {
  border-color: var(--paper);
  box-shadow: 0 0 0 2px var(--accent);
}

.accent-preset:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: 2px;
}

.slider-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.75rem 1rem;
}

.slider-control {
  flex: 1 1 10rem;
  min-width: 0;
}

.number-control {
  flex: none;
  width: 7rem;
}

.switch-field {
  flex-direction: row;
  align-items: flex-start;
  justify-content: space-between;
  gap: 1rem;
  padding: 0.875rem 1rem;
  border: 1px solid var(--edge);
  border-radius: 0.875rem;
  background-color: color-mix(in srgb, var(--ink) 2%, var(--paper));
}

.switch-copy {
  display: flex;
  flex: 1 1 auto;
  flex-direction: column;
  gap: 0.125rem;
  min-width: 0;
}

.background-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 1rem 1.25rem;
}

@media (min-width: 48rem) {
  .background-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (min-width: 64rem) {
  .background-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

.nav-columns {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 1.25rem;
}

@media (min-width: 64rem) {
  .nav-columns {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    align-items: start;
  }
}

.nav-block {
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
  min-width: 0;
  padding: 1rem;
  border: 1px solid var(--edge);
  border-radius: 1rem;
  background-color: color-mix(in srgb, var(--ink) 2%, var(--paper));
}

.block-title {
  font-size: 1rem;
  line-height: 1.4;
}

.order-list {
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.order-item {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem;
  padding: 0.5rem 0.625rem;
  border: 1px solid color-mix(in srgb, var(--edge) 75%, transparent);
  border-radius: 0.75rem;
  background-color: var(--glass);
}

.order-item__label {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 0.375rem;
  min-width: 0;
  color: var(--ink);
  font-size: 0.9375rem;
  font-weight: 500;
}

.order-item__code {
  color: var(--muted);
  font-family: var(--mono);
  font-size: 0.75rem;
}

.order-item__actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.375rem;
}

.order-empty {
  padding: 0.75rem;
  border: 1px dashed var(--edge);
  border-radius: 0.75rem;
  color: var(--muted);
  font-size: 0.875rem;
  text-align: center;
}

.order-button {
  min-height: 2.75rem;
  margin-left: 0;
  padding: 0 0.875rem;
  border-radius: 999px;
}

.order-button--icon {
  width: 2.75rem;
  padding: 0;
}

.order-button :deep(.el-icon) {
  margin-right: 0.25rem;
}

.order-button--icon :deep(.el-icon) {
  margin-right: 0;
}

.add-row {
  display: flex;
  flex-direction: column;
  gap: 0.375rem;
  padding-top: 0.75rem;
  border-top: 1px dashed color-mix(in srgb, var(--edge) 70%, transparent);
}

.add-controls {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}

.add-select {
  flex: 1 1 12rem;
  min-width: 0;
}

.socials-count {
  color: var(--muted);
  font-size: 0.875rem;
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
  display: flex;
  flex-direction: column;
  gap: 0.625rem;
  padding: 0.875rem;
  border: 1px solid var(--edge);
  border-radius: 0.875rem;
  background-color: color-mix(in srgb, var(--ink) 2%, var(--paper));
}

.social-row__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem;
}

.social-fields {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 0.75rem 1rem;
}

@media (min-width: 48rem) {
  .social-fields {
    grid-template-columns: minmax(0, 1fr) minmax(0, 1.6fr);
  }
}

.empty-inline {
  padding: 0.875rem;
  border: 1px dashed var(--edge);
  border-radius: 0.875rem;
  color: var(--muted);
  font-size: 0.875rem;
  text-align: center;
}

.section-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}

.io-actions {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 1rem;
}

@media (min-width: 48rem) {
  .io-actions {
    grid-template-columns: repeat(3, minmax(0, 1fr));
    align-items: start;
  }
}

.io-action {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 0.375rem;
  min-width: 0;
}

.action-status {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.6;
}

.conflict-body {
  display: flex;
  flex-direction: column;
  gap: 0.875rem;
}

.conflict-description {
  color: var(--ink);
  font-size: 0.9375rem;
  line-height: 1.7;
  overflow-wrap: anywhere;
}

.conflict-status {
  display: inline-flex;
  align-items: center;
  gap: 0.375rem;
  color: var(--muted);
  font-size: 0.875rem;
}

.conflict-summary {
  padding: 0.625rem 0.875rem;
  border: 1px solid var(--edge);
  border-radius: 0.75rem;
  background-color: color-mix(in srgb, var(--accent) 6%, var(--paper));
  color: var(--ink);
  font-size: 0.9375rem;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.conflict-options {
  display: flex;
  flex-direction: column;
  gap: 0.875rem;
}

.conflict-option {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 0.375rem;
}

.conflict-footer {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
}

.spin {
  animation: settings-spin 1s linear infinite;
}

@keyframes settings-spin {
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
  .page-head__actions {
    width: 100%;
  }

  .page-head__actions :deep(.el-button) {
    flex: 1 1 auto;
  }

  .slider-row {
    flex-direction: column;
    align-items: stretch;
  }

  .slider-control {
    flex: 1 1 auto;
    width: 100%;
  }

  .number-control {
    width: 100%;
  }

  .order-item {
    align-items: flex-start;
  }
}
</style>
