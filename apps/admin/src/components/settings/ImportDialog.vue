<script setup lang="ts">
import { computed, ref, useId, watch } from 'vue'
import { ElDialog, ElInput } from 'element-plus'
import { Close, Upload } from '@element-plus/icons-vue'

import { listMedia } from '@/api/media'
import type { SiteSettings } from '@/api/settings'
import { useI18n } from '@/i18n'
import { useAuthStore } from '@/stores/auth'
import {
  BACKGROUND_LABEL_KEYS,
  MODULE_LABEL_KEYS,
  NAVIGATION_LABEL_KEYS,
} from './optionLabels'
import {
  referencedMediaUrls,
  validateSettingsInput,
  type SettingsValidationError,
} from './validateSettings'

const props = defineProps<{
  modelValue: boolean
  currentRevision: number
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  confirm: [settings: SiteSettings]
}>()

const { t } = useI18n()
const auth = useAuthStore()
const uid = useId()

const fileInput = ref<HTMLInputElement | null>(null)
const rawText = ref('')
const selectedFileName = ref('')
const fileReadError = ref(false)
const parseError = ref<string | null>(null)
const preview = ref<SiteSettings | null>(null)
const previewFileRevision = ref<number | null>(null)
const validationErrors = ref<SettingsValidationError[]>([])
const mediaMissing = ref<string[]>([])
const mediaCheckFailed = ref(false)
const checkingMedia = ref(false)
let checkSeq = 0

const fileInputId = computed(() => `settings-import-file-${uid}`)
const pasteInputId = computed(() => `settings-import-paste-${uid}`)

const canParse = computed(() => rawText.value.trim() !== '' && !checkingMedia.value)

const hasBlockingErrors = computed(
  () =>
    parseError.value !== null ||
    validationErrors.value.length > 0 ||
    mediaMissing.value.length > 0 ||
    mediaCheckFailed.value ||
    checkingMedia.value ||
    preview.value === null,
)

const canConfirm = computed(() => !hasBlockingErrors.value && preview.value !== null)

const previewNavText = computed(() => {
  if (!preview.value) return ''
  return preview.value.navigation.map((item) => t(NAVIGATION_LABEL_KEYS[item])).join(' · ')
})

const previewModuleText = computed(() => {
  if (!preview.value) return ''
  return preview.value.modules.map((item) => t(MODULE_LABEL_KEYS[item])).join(' · ')
})

const previewSocialText = computed(() => {
  if (!preview.value) return ''
  return preview.value.socials.map((social) => `${social.label} (${social.url})`).join(' · ')
})

const previewMediaRefs = computed(() => {
  if (!preview.value) return []
  const entries: Array<{ key: string; label: string; url: string }> = []
  if (preview.value.logo) {
    entries.push({
      key: 'logo',
      label: t('settings.fields.logo.label'),
      url: preview.value.logo,
    })
  }
  if (preview.value.avatar) {
    entries.push({
      key: 'avatar',
      label: t('settings.fields.avatar.label'),
      url: preview.value.avatar,
    })
  }
  for (const [key, url] of Object.entries(preview.value.backgrounds)) {
    if (!url) continue
    const labelKey = BACKGROUND_LABEL_KEYS[key as keyof typeof BACKGROUND_LABEL_KEYS]
    entries.push({
      key: `backgrounds.${key}`,
      label: `${t(labelKey)} ${t('settings.fields.backgrounds.labelSuffix')}`,
      url,
    })
  }
  return entries
})

function resetState(): void {
  checkSeq += 1
  rawText.value = ''
  selectedFileName.value = ''
  fileReadError.value = false
  parseError.value = null
  preview.value = null
  previewFileRevision.value = null
  validationErrors.value = []
  mediaMissing.value = []
  mediaCheckFailed.value = false
  checkingMedia.value = false
  if (fileInput.value) fileInput.value.value = ''
}

watch(
  () => props.modelValue,
  (open) => {
    if (open) resetState()
    else checkSeq += 1
  },
)

async function handleFileChange(event: Event): Promise<void> {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  selectedFileName.value = file.name
  fileReadError.value = false
  preview.value = null
  validationErrors.value = []
  mediaMissing.value = []
  mediaCheckFailed.value = false
  parseError.value = null
  try {
    rawText.value = await file.text()
  } catch {
    fileReadError.value = true
    rawText.value = ''
    if (fileInput.value) fileInput.value.value = ''
  }
}

async function verifyMediaReferences(settings: SiteSettings, seq: number): Promise<void> {
  const urls = referencedMediaUrls(settings)
  if (urls.length === 0) return
  const token = auth.token
  if (!token) {
    mediaCheckFailed.value = true
    return
  }
  checkingMedia.value = true
  try {
    const available = new Set<string>()
    const SIZE = 100
    for (let page = 1; page <= 100; page += 1) {
      const result = await listMedia({ page, size: SIZE }, token)
      if (seq !== checkSeq) return
      for (const item of result.items) available.add(item.url)
      const totalPages = Math.max(1, Math.ceil(result.total / result.size))
      if (page >= totalPages || result.items.length === 0) break
    }
    if (seq !== checkSeq) return
    mediaMissing.value = urls.filter((url) => !available.has(url))
  } catch {
    if (seq !== checkSeq) return
    mediaCheckFailed.value = true
  } finally {
    if (seq === checkSeq) checkingMedia.value = false
  }
}

async function runPreview(): Promise<void> {
  if (!canParse.value) return
  checkSeq += 1
  const seq = checkSeq
  parseError.value = null
  preview.value = null
  previewFileRevision.value = null
  validationErrors.value = []
  mediaMissing.value = []
  mediaCheckFailed.value = false
  checkingMedia.value = false

  let parsed: unknown
  try {
    parsed = JSON.parse(rawText.value) as unknown
  } catch (error) {
    const message = error instanceof Error ? error.message : String(error)
    parseError.value = t('settings.import.parseError', { message })
    return
  }

  if (
    typeof parsed === 'object' &&
    parsed !== null &&
    !Array.isArray(parsed) &&
    typeof (parsed as Record<string, unknown>).revision === 'number' &&
    Number.isInteger((parsed as Record<string, unknown>).revision)
  ) {
    previewFileRevision.value = (parsed as Record<string, unknown>).revision as number
  }

  const result = validateSettingsInput(parsed)
  if (!result.settings || result.errors.length > 0) {
    validationErrors.value = result.errors
    return
  }

  preview.value = result.settings
  await verifyMediaReferences(result.settings, seq)
}

function confirm(): void {
  if (!canConfirm.value || !preview.value) return
  emit('confirm', preview.value)
}

function close(): void {
  emit('update:modelValue', false)
}
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    :title="t('settings.import.title')"
    width="min(46rem, calc(100vw - 2rem))"
    align-center
    :close-on-click-modal="false"
    class="import-dialog"
    @update:model-value="(value: boolean) => !value && close()"
  >
    <div class="import-body">
      <p class="import-description">{{ t('settings.import.description') }}</p>

      <div class="import-field">
        <label class="field-label" :for="fileInputId">{{ t('settings.import.fileLabel') }}</label>
        <div class="import-file-row">
          <input
            :id="fileInputId"
            ref="fileInput"
            class="sr-only"
            type="file"
            accept=".json,application/json"
            @change="handleFileChange"
          />
          <label class="import-file-button" :for="fileInputId">
            <el-icon :size="16" aria-hidden="true">
              <Upload />
            </el-icon>
            <span>{{ t('settings.import.fileButton') }}</span>
          </label>
          <span v-if="selectedFileName" class="import-file-name">
            {{ t('settings.import.fileSelected', { name: selectedFileName }) }}
          </span>
        </div>
        <p v-if="fileReadError" class="import-alert import-alert--error" role="alert">
          {{ t('settings.import.fileReadError') }}
        </p>
      </div>

      <div class="import-field">
        <label class="field-label" :for="pasteInputId">
          {{ t('settings.import.pasteLabel') }}
        </label>
        <el-input
          :id="pasteInputId"
          v-model="rawText"
          type="textarea"
          :rows="9"
          resize="vertical"
          spellcheck="false"
          :placeholder="t('settings.import.pastePlaceholder')"
          @input="selectedFileName = ''"
        />
      </div>

      <div class="import-actions">
        <el-button
          type="primary"
          class="import-button"
          :disabled="!canParse"
          :loading="checkingMedia"
          @click="runPreview"
        >
          {{ checkingMedia ? t('settings.import.parsing') : t('settings.import.parse') }}
        </el-button>
      </div>

      <p v-if="parseError" class="import-alert import-alert--error" role="alert">
        {{ parseError }}
      </p>

      <section
        v-if="preview || validationErrors.length > 0"
        class="preview-panel"
        aria-live="polite"
      >
        <h3 class="preview-title">{{ t('settings.import.previewTitle') }}</h3>

        <p v-if="previewFileRevision !== null" class="preview-revision">
          {{
            t('settings.import.previewRevision', {
              fileRevision: previewFileRevision,
              currentRevision,
            })
          }}
        </p>

        <template v-if="preview">
          <dl class="preview-summary">
            <div class="preview-row">
              <dt>{{ t('settings.import.previewSummary.name') }}</dt>
              <dd>{{ preview.name }}</dd>
            </div>
            <div class="preview-row">
              <dt>{{ t('settings.import.previewSummary.accent') }}</dt>
              <dd class="mono">{{ preview.accent }}</dd>
            </div>
            <div class="preview-row">
              <dt>{{ t('settings.import.previewSummary.navigation') }}</dt>
              <dd>{{ previewNavText || t('settings.import.previewSummary.none') }}</dd>
            </div>
            <div class="preview-row">
              <dt>{{ t('settings.import.previewSummary.modules') }}</dt>
              <dd>{{ previewModuleText || t('settings.import.previewSummary.none') }}</dd>
            </div>
            <div class="preview-row">
              <dt>{{ t('settings.import.previewSummary.socials') }}</dt>
              <dd>{{ previewSocialText || t('settings.import.previewSummary.none') }}</dd>
            </div>
            <div class="preview-row">
              <dt>{{ t('settings.import.previewSummary.mediaRefs') }}</dt>
              <dd>
                <template v-if="previewMediaRefs.length > 0">
                  <ul class="preview-media-list">
                    <li v-for="entry in previewMediaRefs" :key="entry.key">
                      <span class="preview-media-label">{{ entry.label }}：</span>
                      <span class="mono">{{ entry.url }}</span>
                    </li>
                  </ul>
                </template>
                <span v-else>{{ t('settings.import.previewSummary.none') }}</span>
              </dd>
            </div>
          </dl>

          <p v-if="checkingMedia" class="preview-status" role="status">
            {{ t('settings.import.mediaCheckLoading') }}
          </p>
        </template>

        <div v-if="validationErrors.length > 0 || mediaMissing.length > 0 || mediaCheckFailed">
          <p class="preview-errors-title" role="alert">
            {{
              t('settings.import.errorsTitle', {
                count:
                  validationErrors.length + mediaMissing.length + (mediaCheckFailed ? 1 : 0),
              })
            }}
          </p>
          <ul class="preview-errors">
            <li v-for="(error, index) in validationErrors" :key="`${error.path}-${error.key}-${index}`">
              <code v-if="error.path" class="error-path">{{ error.path }}</code>
              <span>{{ t(error.key, error.params) }}</span>
            </li>
            <li v-for="url in mediaMissing" :key="url">
              <span>{{ t('settings.import.mediaMissing', { url }) }}</span>
            </li>
            <li v-if="mediaCheckFailed">
              <span>{{ t('settings.import.mediaCheckError') }}</span>
            </li>
          </ul>
        </div>
        <p v-else-if="preview && !checkingMedia" class="import-alert import-alert--success" role="status">
          {{ t('settings.import.noErrors') }}
        </p>

        <p v-if="preview && canConfirm" class="preview-note">{{ t('settings.import.note') }}</p>
      </section>
    </div>

    <template #footer>
      <div class="import-footer">
        <el-button class="import-button" @click="close">
          <el-icon aria-hidden="true">
            <Close />
          </el-icon>
          <span>{{ t('settings.import.cancel') }}</span>
        </el-button>
        <el-button
          type="primary"
          class="import-button"
          :disabled="!canConfirm"
          @click="confirm"
        >
          {{ t('settings.import.confirm') }}
        </el-button>
      </div>
    </template>
  </el-dialog>
</template>

<style scoped>
.import-body {
  display: flex;
  flex-direction: column;
  gap: 1rem;
}

.import-description {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.65;
}

.import-field {
  display: flex;
  flex-direction: column;
  gap: 0.375rem;
  min-width: 0;
}

.field-label {
  color: var(--ink);
  font-size: 0.9375rem;
  font-weight: 600;
}

.import-file-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.5rem 0.75rem;
}

.import-file-button {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
  min-height: 2.75rem;
  padding: 0 1rem;
  border: 1px solid color-mix(in srgb, var(--accent) 45%, var(--edge));
  border-radius: 999px;
  background-color: color-mix(in srgb, var(--accent) 8%, transparent);
  color: var(--accent);
  font-size: 0.9375rem;
  font-weight: 600;
  cursor: pointer;
}

.import-file-button:hover {
  border-color: var(--accent);
  background-color: color-mix(in srgb, var(--accent) 16%, transparent);
}

.import-file-button:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: 2px;
}

.import-file-name {
  color: var(--ink);
  font-size: 0.875rem;
  overflow-wrap: anywhere;
}

.import-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}

.import-button {
  min-height: 2.75rem;
  margin-left: 0;
  padding: 0 1.125rem;
  border-radius: 999px;
}

.import-button :deep(.el-icon) {
  margin-right: 0.35rem;
}

.import-alert {
  padding: 0.625rem 0.875rem;
  border-radius: 0.75rem;
  font-size: 0.875rem;
  line-height: 1.6;
}

.import-alert--error {
  border: 1px solid color-mix(in srgb, var(--danger) 35%, transparent);
  background-color: color-mix(in srgb, var(--danger) 8%, var(--paper));
  color: var(--danger);
}

.import-alert--success {
  border: 1px solid color-mix(in srgb, var(--accent) 35%, transparent);
  background-color: color-mix(in srgb, var(--accent) 10%, var(--paper));
  color: var(--ink);
}

.preview-panel {
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
  padding: 1rem;
  border: 1px solid var(--edge);
  border-radius: 1rem;
  background-color: color-mix(in srgb, var(--accent) 5%, var(--paper));
}

.preview-title {
  font-size: 1.0625rem;
}

.preview-revision {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.preview-summary {
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
  margin: 0;
}

.preview-row {
  display: grid;
  grid-template-columns: minmax(6rem, 9rem) minmax(0, 1fr);
  gap: 0.25rem 0.75rem;
  padding-bottom: 0.5rem;
  border-bottom: 1px dashed color-mix(in srgb, var(--edge) 70%, transparent);
}

.preview-row:last-child {
  padding-bottom: 0;
  border-bottom: none;
}

.preview-row dt {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.6;
}

.preview-row dd {
  margin: 0;
  color: var(--ink);
  font-size: 0.9375rem;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.mono {
  font-family: var(--mono);
  font-size: 0.8125rem;
}

.preview-media-list {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.preview-media-label {
  color: var(--muted);
}

.preview-status {
  color: var(--muted);
  font-size: 0.875rem;
}

.preview-errors-title {
  margin-bottom: 0.375rem;
  color: var(--danger);
  font-size: 0.9375rem;
  font-weight: 600;
  line-height: 1.5;
}

.preview-errors {
  display: flex;
  flex-direction: column;
  gap: 0.375rem;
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

.preview-note {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.6;
}

.import-footer {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 0.5rem;
}

@media (max-width: 29.99rem) {
  .preview-row {
    grid-template-columns: minmax(0, 1fr);
  }

  .import-footer {
    flex-direction: column-reverse;
  }

  .import-footer :deep(.el-button) {
    width: 100%;
  }
}
</style>
