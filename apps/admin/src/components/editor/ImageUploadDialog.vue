<script setup lang="ts">
import { computed, onBeforeUnmount, ref, shallowRef } from 'vue'
import { ElDialog } from 'element-plus'

import { uploadMedia } from '@/api/media'
import { ApiError } from '@/api/http'
import { useI18n } from '@/i18n'
import { useEditorI18n, type EditorMessageKey } from '@/i18n/editor'
import { useAuthStore } from '@/stores/auth'
import { isRetryableError } from '@/utils/errors'
import { MAX_IMAGE_BYTES } from './constants'
import { formatFileSize } from './markdownTransfer'

const DIALOG_WIDTH = 'min(34rem, calc(100vw - 2rem))'

const props = defineProps<{ modelValue: boolean; folder?: import('@/api/media').Folder }>()
const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  insert: [payload: { url: string; alt: string }]
}>()

const auth = useAuthStore()
const { t } = useI18n()
const { te } = useEditorI18n()

const fileInputRef = ref<HTMLInputElement | null>(null)
const selectedFile = shallowRef<File | null>(null)
const altText = ref('')
const previewUrl = ref<string | null>(null)
const localError = ref<EditorMessageKey | null>(null)
const uploadError = ref<unknown>(null)
const uploading = ref(false)

const localErrorText = computed(() => (localError.value ? te(localError.value) : ''))

const selectedMeta = computed(() => {
  const file = selectedFile.value
  if (!file) return ''
  return te('image.selectedFile', { name: file.name, size: formatFileSize(file.size) })
})

const uploadErrorKey = computed<EditorMessageKey | null>(() => {
  const error = uploadError.value
  if (!error) return null
  if (!(error instanceof ApiError)) return 'image.errors.unknown'
  switch (error.code) {
    case 'INVALID_IMAGE':
      return 'image.errors.invalidImage'
    case 'FILE_TOO_LARGE':
      return 'image.errors.fileTooLarge'
    case 'VALIDATION_ERROR':
      return 'image.errors.validation'
    case 'RATE_LIMITED':
      return 'image.errors.rateLimited'
    case 'FORBIDDEN':
      return 'image.errors.forbidden'
    case 'UNAUTHORIZED':
      return 'image.errors.unauthorized'
    case 'NETWORK_ERROR':
      return 'image.errors.network'
    case 'TIMEOUT':
      return 'image.errors.timeout'
    case 'INTERNAL_ERROR':
      return 'image.errors.internal'
    case 'INVALID_RESPONSE':
      return 'image.errors.invalidResponse'
    default:
      return error.status >= 500 ? 'image.errors.internal' : 'image.errors.unknown'
  }
})

const uploadRetryable = computed(() => isRetryableError(uploadError.value))

const errorMeta = computed<Array<{ label: string; value: string }>>(() => {
  const error = uploadError.value
  if (!(error instanceof ApiError)) return []
  const entries: Array<{ label: string; value: string }> = []
  if (error.requestId) entries.push({ label: t('common.requestId'), value: error.requestId })
  if (error.code) entries.push({ label: t('common.errorCode'), value: error.code })
  return entries
})

function revokePreview(): void {
  if (previewUrl.value) {
    URL.revokeObjectURL(previewUrl.value)
    previewUrl.value = null
  }
}

function setSelectedFile(file: File | null): void {
  revokePreview()
  selectedFile.value = file
  if (file) previewUrl.value = URL.createObjectURL(file)
}

function isAcceptedImage(file: File): boolean {
  const type = file.type.toLowerCase()
  if (type === 'image/png' || type === 'image/jpeg') return true
  if (type !== '') return false
  return /\.(png|jpe?g)$/i.test(file.name)
}

function chooseFile(): void {
  if (uploading.value) return
  fileInputRef.value?.click()
}

function handleFileChange(event: Event): void {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0] ?? null
  localError.value = null
  uploadError.value = null

  if (!file) {
    setSelectedFile(null)
    return
  }
  if (!isAcceptedImage(file)) {
    setSelectedFile(null)
    localError.value = 'image.invalidType'
    input.value = ''
    return
  }
  if (file.size > MAX_IMAGE_BYTES) {
    setSelectedFile(null)
    localError.value = 'image.tooLarge'
    input.value = ''
    return
  }
  setSelectedFile(file)
}

function removeFile(): void {
  if (uploading.value) return
  setSelectedFile(null)
  localError.value = null
  uploadError.value = null
  if (fileInputRef.value) fileInputRef.value.value = ''
}

async function submitUpload(): Promise<void> {
  if (uploading.value) return
  localError.value = null
  uploadError.value = null
  if (!selectedFile.value) {
    localError.value = 'image.noFile'
    return
  }
  const token = auth.token
  if (!token) return

  uploading.value = true
  try {
    const media = await uploadMedia(selectedFile.value, token, props.folder)
    if (!media || typeof media.url !== 'string' || media.url.length === 0) {
      throw new ApiError({
        status: 500,
        code: 'INVALID_RESPONSE',
        message: 'Unexpected response payload',
      })
    }
    const fallbackAlt =
      typeof media.originalName === 'string' ? media.originalName.replace(/\.[^.]+$/, '') : ''
    const alt = altText.value.trim() || fallbackAlt
    emit('insert', { url: media.url, alt })
    emit('update:modelValue', false)
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return
    uploadError.value = error
  } finally {
    uploading.value = false
  }
}

function handleVisibleChange(value: boolean): void {
  if (!value && uploading.value) return
  emit('update:modelValue', value)
}

function resetForm(): void {
  setSelectedFile(null)
  altText.value = ''
  localError.value = null
  uploadError.value = null
  if (fileInputRef.value) fileInputRef.value.value = ''
}

function handleClosed(): void {
  resetForm()
}

onBeforeUnmount(revokePreview)
</script>

<template>
  <ElDialog
    :model-value="props.modelValue"
    :title="te('image.dialogTitle')"
    :width="DIALOG_WIDTH"
    align-center
    append-to-body
    :close-on-click-modal="!uploading"
    :close-on-press-escape="!uploading"
    :show-close="!uploading"
    @update:model-value="handleVisibleChange"
    @closed="handleClosed"
  >
    <div class="upload-body">
      <el-alert
        class="upload-notice"
        type="warning"
        :closable="false"
        show-icon
        :title="te('image.visibilityNotice')"
      />

      <p id="image-upload-hint" class="upload-hint">{{ te('image.fileHint') }}</p>

      <div class="upload-picker">
        <input
          id="editor-image-file"
          ref="fileInputRef"
          class="upload-file-input"
          type="file"
          accept="image/png,image/jpeg"
          :disabled="uploading"
          :aria-label="te('image.chooseFile')"
          aria-describedby="image-upload-hint"
          @change="handleFileChange"
        />
        <el-button :disabled="uploading" @click="chooseFile">
          {{ te('image.chooseFile') }}
        </el-button>
        <p v-if="selectedFile && previewUrl" class="upload-selected">
          <img
            class="upload-preview"
            :src="previewUrl"
            :alt="te('image.previewAlt')"
            width="72"
            height="72"
          />
          <span class="upload-selected__meta">
            <span class="upload-selected__name">{{ selectedMeta }}</span>
            <button
              type="button"
              class="upload-remove"
              :disabled="uploading"
              @click="removeFile"
            >
              {{ te('image.removeFile') }}
            </button>
          </span>
        </p>
      </div>

      <div class="upload-field">
        <label class="upload-label" for="editor-image-alt">{{ te('image.altLabel') }}</label>
        <el-input
          id="editor-image-alt"
          v-model="altText"
          maxlength="200"
          autocomplete="off"
          :disabled="uploading"
          :placeholder="te('image.altPlaceholder')"
        />
      </div>

      <p v-if="localErrorText" class="upload-error" role="alert">{{ localErrorText }}</p>

      <div v-if="uploadErrorKey" class="upload-error-panel" role="alert">
        <p class="upload-error-panel__title">{{ te('image.uploadFailedTitle') }}</p>
        <p class="upload-error-panel__message">{{ te(uploadErrorKey) }}</p>
        <p class="upload-error-panel__description">
          {{ te('image.uploadFailedDescription') }}
        </p>
        <dl v-if="errorMeta.length > 0" class="upload-error-panel__meta">
          <div v-for="entry in errorMeta" :key="entry.label" class="upload-error-panel__meta-item">
            <dt>{{ entry.label }}</dt>
            <dd>{{ entry.value }}</dd>
          </div>
        </dl>
        <div v-if="uploadRetryable" class="upload-error-panel__actions">
          <el-button
            type="primary"
            plain
            :loading="uploading"
            :disabled="uploading"
            @click="submitUpload"
          >
            {{ te('image.retry') }}
          </el-button>
        </div>
      </div>
    </div>

    <template #footer>
      <div class="upload-actions">
        <el-button :disabled="uploading" @click="handleVisibleChange(false)">
          {{ te('image.cancel') }}
        </el-button>
        <el-button type="primary" :loading="uploading" :disabled="uploading" @click="submitUpload">
          {{ uploading ? te('image.uploading') : te('image.upload') }}
        </el-button>
      </div>
    </template>
  </ElDialog>
</template>

<style scoped>
.upload-body {
  display: flex;
  flex-direction: column;
  gap: 0.875rem;
}

.upload-notice {
  align-items: flex-start;
}

.upload-hint {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.6;
}

.upload-picker {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 0.625rem;
}

.upload-file-input {
  position: absolute;
  width: 1px;
  height: 1px;
  margin: -1px;
  padding: 0;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
  white-space: nowrap;
  border: 0;
}

.upload-selected {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  min-width: 0;
  width: 100%;
  padding: 0.5rem;
  border: 1px solid color-mix(in srgb, var(--edge) 70%, transparent);
  border-radius: 0.75rem;
  background-color: color-mix(in srgb, var(--paper) 70%, transparent);
}

.upload-preview {
  flex: none;
  width: 4.5rem;
  height: 4.5rem;
  border-radius: 0.5rem;
  object-fit: cover;
  background-color: color-mix(in srgb, var(--edge) 35%, transparent);
}

.upload-selected__meta {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  min-width: 0;
}

.upload-selected__name {
  color: var(--ink);
  font-size: 0.875rem;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.upload-remove {
  align-self: flex-start;
  padding: 0.125rem 0;
  border: none;
  background: none;
  color: var(--accent);
  font: inherit;
  font-size: 0.875rem;
  text-decoration: underline;
  cursor: pointer;
}

.upload-remove:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.upload-remove:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: 2px;
  border-radius: 0.25rem;
}

.upload-field {
  display: flex;
  flex-direction: column;
  gap: 0.375rem;
}

.upload-label {
  color: var(--ink);
  font-size: 0.9375rem;
  font-weight: 600;
}

.upload-error {
  padding: 0.625rem 0.75rem;
  border: 1px solid color-mix(in srgb, var(--danger) 35%, transparent);
  border-radius: 0.75rem;
  background-color: color-mix(in srgb, var(--danger) 8%, var(--paper));
  color: var(--ink);
  font-size: 0.875rem;
  line-height: 1.55;
}

.upload-error-panel {
  display: flex;
  flex-direction: column;
  gap: 0.375rem;
  padding: 0.75rem 0.875rem;
  border: 1px solid color-mix(in srgb, var(--danger) 35%, transparent);
  border-radius: 0.875rem;
  background-color: color-mix(in srgb, var(--danger) 8%, var(--paper));
}

.upload-error-panel__title {
  color: var(--ink);
  font-weight: 600;
  line-height: 1.4;
}

.upload-error-panel__message {
  color: var(--ink);
  font-size: 0.9375rem;
  line-height: 1.55;
  overflow-wrap: anywhere;
}

.upload-error-panel__description {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.55;
}

.upload-error-panel__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 0.25rem 1rem;
  margin: 0.125rem 0 0;
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.5;
}

.upload-error-panel__meta-item {
  display: flex;
  align-items: baseline;
  gap: 0.375rem;
  min-width: 0;
}

.upload-error-panel__meta-item dd {
  margin: 0;
  color: var(--ink);
  font-family: var(--mono);
  overflow-wrap: anywhere;
}

.upload-error-panel__actions {
  margin-top: 0.375rem;
}

.upload-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 0.5rem;
}

.upload-actions :deep(.el-button) {
  margin-left: 0;
  min-height: 2.75rem;
  border-radius: 999px;
}
</style>
