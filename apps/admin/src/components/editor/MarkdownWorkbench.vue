<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useAuthStore } from '@/stores/auth'
import { ElMessageBox } from 'element-plus'

import { useEditorI18n, type EditorMessageKey } from '@/i18n/editor'
import EditorToolbar from './EditorToolbar.vue'
import EditorToolbarIcon from './EditorToolbarIcon.vue'
import MediaPicker from '@/components/settings/MediaPicker.vue'
import type { Folder } from '@/api/media'
import { useI18n } from '@/i18n'
import ImageUploadDialog from './ImageUploadDialog.vue'
import MarkdownPreview from './MarkdownPreview.vue'
import { MAX_MARKDOWN_CHARS } from './constants'
import {
  applyMarkdownAction,
  insertImageMarkdown,
  type FormatAction,
  type MarkdownActionOptions,
  type TextEditResult,
} from './markdownActions'
import {
  MarkdownImportError,
  downloadMarkdownFile,
  markdownFilename,
  readMarkdownFile,
} from './markdownTransfer'

type MobilePane = 'edit' | 'preview'
type ImportErrorKey =
  | 'transfer.imageFailed'
  | 'transfer.importTooLarge'
  | 'transfer.importEncoding'
  | 'transfer.importReadFailed'

interface Notice {
  tone: 'success' | 'error'
  key: EditorMessageKey
  params?: Record<string, string | number>
}

const PREVIEW_DEBOUNCE_MS = 160
const WIDE_QUERY = '(min-width: 64rem)'

const importIcon = ['M12 4v10', 'M8 10l4 4 4-4', 'M5 19h14'] as const
const exportIcon = ['M12 15V5', 'M8 9l4-4 4 4', 'M5 19h14'] as const

const { t } = useI18n()
const props = defineProps<{
  folder?: Folder
  limit?: number
  modelValue: string
  disabled?: boolean
  slug?: string
  title?: string
}>()

const emit = defineEmits<{
  'update:modelValue': [value: string]
  blur: []
}>()

const { te } = useEditorI18n()

const textareaRef = ref<HTMLTextAreaElement | null>(null)
const fileInputRef = ref<HTMLInputElement | null>(null)
const mobilePane = ref<MobilePane>('edit')
const uploadDialogOpen = ref(false)
const pendingSelection = ref({ start: props.modelValue.length, end: props.modelValue.length })
const auth = useAuthStore()
const importBusy = ref(false)
const imageIssue = ref('')
const importErrorKey = ref<ImportErrorKey | null>(null)
const notice = ref<Notice | null>(null)

function initialWide(): boolean {
  if (typeof window === 'undefined') return true
  if (typeof window.matchMedia !== 'function') return window.innerWidth >= 1024
  return window.matchMedia(WIDE_QUERY).matches
}

const isWide = ref(initialWide())
let mediaList: MediaQueryList | null = null

function syncWide(): void {
  if (mediaList) isWide.value = mediaList.matches
}

const previewSource = ref(props.modelValue)
let previewTimer: number | null = null

const charCount = computed(() => countCodePoints(props.modelValue))

function countCodePoints(value: string): number {
  return Array.from(value).length
}

watch(
  () => props.modelValue,
  (value) => {
    if (previewTimer !== null) window.clearTimeout(previewTimer)
    previewTimer = window.setTimeout(() => {
      previewTimer = null
      previewSource.value = value
    }, PREVIEW_DEBOUNCE_MS)
  },
)

onMounted(() => {
  if (typeof window.matchMedia !== 'function') return
  mediaList = window.matchMedia(WIDE_QUERY)
  syncWide()
  mediaList.addEventListener('change', syncWide)
})

onBeforeUnmount(() => {
  mediaList?.removeEventListener('change', syncWide)
  if (previewTimer !== null) {
    window.clearTimeout(previewTimer)
    previewTimer = null
  }
})

function emitValue(value: string): void {
  if (value === props.modelValue) return
  emit('update:modelValue', value)
}

function textValue(): string {
  return textareaRef.value ? textareaRef.value.value : props.modelValue
}

function currentSelection(): { start: number; end: number } {
  const element = textareaRef.value
  const base = element ? element.value : props.modelValue
  if (!element) return { start: base.length, end: base.length }
  return { start: element.selectionStart, end: element.selectionEnd }
}

function applyEditResult(result: TextEditResult, focus = true): void {
  emitValue(result.value)
  void nextTick(() => {
    const element = textareaRef.value
    if (!element) return
    if (focus) element.focus()
    element.setSelectionRange(result.selectionStart, result.selectionEnd)
  })
}

function setMobilePane(pane: MobilePane): void {
  mobilePane.value = pane
  if (pane === 'edit') {
    void nextTick(() => textareaRef.value?.focus())
  }
}

function handleTextareaInput(event: Event): void {
  emitValue((event.target as HTMLTextAreaElement).value)
}

function handleTextareaKeydown(event: KeyboardEvent): void {
  if (props.disabled || event.isComposing) return
  if (!(event.ctrlKey || event.metaKey) || event.altKey) return
  const key = event.key.toLowerCase()
  if (key === 'b') {
    event.preventDefault()
    handleAction('bold')
  } else if (key === 'i') {
    event.preventDefault()
    handleAction('italic')
  } else if (key === 'k') {
    event.preventDefault()
    handleAction('link')
  }
}

function handleAction(action: FormatAction): void {
  if (props.disabled) return
  const base = textValue()
  const { start, end } = currentSelection()
  const options: MarkdownActionOptions = {}
  if (action === 'link') options.linkText = te('toolbar.linkText')
  if (action === 'table') {
    options.tableHeader = [te('toolbar.tableCol1'), te('toolbar.tableCol2')]
  }
  notice.value = null
  applyEditResult(applyMarkdownAction(action, base, start, end, options))
}

function handleUpload(): void {
  if (props.disabled) return
  pendingSelection.value = currentSelection()
  notice.value = null
  uploadDialogOpen.value = true
}

function handleImageInsert(payload: { url: string; alt: string }): void {
  const base = textValue()
  const start = Math.min(pendingSelection.value.start, base.length)
  const end = Math.min(pendingSelection.value.end, base.length)
  const result = insertImageMarkdown(base, start, end, payload.alt, payload.url)
  emit('update:modelValue', result.value)
  if (!isWide.value) mobilePane.value = 'edit'
  notice.value = { tone: 'success', key: 'image.inserted' }
  void nextTick(() => {
    const element = textareaRef.value
    if (!element) return
    element.focus()
    element.setSelectionRange(result.selectionStart, result.selectionEnd)
  })
}

function openImportPicker(): void {
  if (props.disabled || importBusy.value) return
  importErrorKey.value = null
  notice.value = null
  if (fileInputRef.value) fileInputRef.value.value = ''
  fileInputRef.value?.click()
}

async function handleImportChange(event: Event): Promise<void> {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0] ?? null
  input.value = ''
  if (!file) return

  imageIssue.value = ''
  importBusy.value = true
  importErrorKey.value = null
  notice.value = null
  try {
    let text = await readMarkdownFile(file)
    if (props.modelValue.trim() !== '') {
      try {
        await ElMessageBox.confirm(
          te('transfer.confirmMessage', { count: countCodePoints(props.modelValue) }),
          te('transfer.confirmTitle'),
          {
            type: 'warning',
            confirmButtonText: te('transfer.confirm'),
            cancelButtonText: te('transfer.cancel'),
            distinguishCancelAndClose: true,
            closeOnClickModal: false,
            autofocus: false,
          },
        )
      } catch {
        return
      }
    }
    if (/<img\b|!\[[^\]]*\]\(\s*(?!https?:\/\/|\/)/i.test(text)) {
      const beforeImport = props.modelValue
      try {
        const response = await fetch('/local-markdown-images', {
          method: 'POST', headers: { Authorization: 'Bearer ' + auth.token, 'X-Media-Folder': props.folder || 'ARTICLE' }, body: text,
          redirect: 'error', signal: AbortSignal.timeout(180000),
        })
        if (response.status === 422) {
          imageIssue.value = (await response.json()).detail || ''
        }
        if (!response.ok || !response.headers.get('content-type')?.startsWith('text/plain')) throw Error()
        text = await response.text()
        if (props.modelValue !== beforeImport) return
        if (countCodePoints(text) > (props.limit ?? MAX_MARKDOWN_CHARS)) {
          importErrorKey.value = 'transfer.importTooLarge'
          return
        }
      } catch {
        importErrorKey.value = 'transfer.imageFailed'
        return
      }
    }
    emit('update:modelValue', text)
    previewSource.value = text
    if (!isWide.value) mobilePane.value = 'edit'
    notice.value = {
      tone: 'success',
      key: 'transfer.importSuccess',
      params: { count: countCodePoints(text) },
    }
    void nextTick(() => textareaRef.value?.focus())
  } catch (error) {
    if (error instanceof MarkdownImportError) {
      if (error.reason === 'read') importErrorKey.value = 'transfer.importReadFailed'
      else if (error.reason === 'encoding') importErrorKey.value = 'transfer.importEncoding'
      else importErrorKey.value = 'transfer.importTooLarge'
    } else {
      importErrorKey.value = 'transfer.importReadFailed'
    }
  } finally {
    importBusy.value = false
  }
}

function handleExport(): void {
  try {
    const filename = markdownFilename(
      props.slug ?? '',
      props.title ?? '',
      te('transfer.filenameFallback'),
    )
    downloadMarkdownFile(filename, props.modelValue)
    notice.value = { tone: 'success', key: 'transfer.exportSuccess' }
  } catch {
    notice.value = { tone: 'error', key: 'transfer.exportFailed' }
  }
}
</script>

<template>
  <div class="workbench">
    <div class="workbench__header">
      <div
        v-if="!isWide"
        class="workbench__modes"
        role="group"
        :aria-label="te('workbench.modeLabel')"
      >
        <button
          type="button"
          class="workbench-mode"
          :class="{ 'is-active': mobilePane === 'edit' }"
          :aria-pressed="mobilePane === 'edit'"
          data-editor-pane="edit"
          @click="setMobilePane('edit')"
        >
          {{ te('workbench.modeEdit') }}
        </button>
        <button
          type="button"
          class="workbench-mode"
          :class="{ 'is-active': mobilePane === 'preview' }"
          :aria-pressed="mobilePane === 'preview'"
          data-editor-pane="preview"
          @click="setMobilePane('preview')"
        >
          {{ te('workbench.modePreview') }}
        </button>
      </div>

      <div class="workbench__transfer" role="group" :aria-label="te('workbench.transferLabel')">
        <button
          type="button"
          class="workbench-button"
          :disabled="props.disabled || importBusy"
          :aria-busy="importBusy"
          data-editor-action="import"
          @click="openImportPicker"
        >
          <EditorToolbarIcon :paths="importIcon" />
          <span>{{ importBusy ? te('transfer.importing') : te('transfer.import') }}</span>
        </button>
        <button
          type="button"
          class="workbench-button"
          :disabled="props.disabled"
          data-editor-action="export"
          @click="handleExport"
        >
          <EditorToolbarIcon :paths="exportIcon" />
          <span>{{ te('transfer.export') }}</span>
        </button>
      </div>
    </div>

    <div class="workbench__panes" :class="{ 'is-wide': isWide }">
      <section
        v-show="isWide || mobilePane === 'edit'"
        class="pane pane--editor"
        :aria-label="te('workbench.sourceLabel')"
      >
        <MediaPicker v-if="!disabled" inline model-value="" :upload-folder="folder"
          @open="pendingSelection = currentSelection()" @select="media => handleImageInsert({url:media.url,alt:''})" />
        <EditorToolbar :disabled="props.disabled" @action="handleAction" @upload="handleUpload" />
        <textarea
          id="article-markdown"
          ref="textareaRef"
          class="markdown-textarea"
          name="markdown"
          :value="props.modelValue"
          :disabled="props.disabled"
          :maxlength="props.limit ?? MAX_MARKDOWN_CHARS"
          :placeholder="te('workbench.placeholder')"
          :aria-label="te('workbench.sourceLabel')"
          aria-describedby="markdown-workbench-hint"
          autocomplete="off"
          autocapitalize="off"
          spellcheck="false"
          @input="handleTextareaInput"
          @keydown="handleTextareaKeydown"
          @blur="emit('blur')"
        ></textarea>
      </section>

      <section
        v-show="isWide || mobilePane === 'preview'"
        class="pane pane--preview"
        :aria-label="te('workbench.previewLabel')"
      >
        <div class="pane__bar">
          <span class="pane__title">{{ te('workbench.previewLabel') }}</span>
        </div>
        <div class="pane__preview-scroll">
          <MarkdownPreview :source="previewSource" />
        </div>
      </section>
    </div>

    <div class="workbench__footer">
      <p id="markdown-workbench-hint" class="workbench__hint">{{ limit ? t('folders.hint') : te('workbench.hint') }}</p>
      <span class="workbench__count">
        {{ te('workbench.charCount', { count: charCount }) }}
      </span>
    </div>

    <div v-if="importErrorKey" class="workbench__error" role="alert">
      <div class="workbench__error-text">
        <p class="workbench__error-title">{{ te('transfer.importFailedTitle') }}</p>
        <p class="workbench__error-message">{{ imageIssue || te(importErrorKey) }}</p>
      </div>
      <el-button
        class="workbench__error-action"
        plain
        :disabled="props.disabled"
        data-editor-action="import-retry"
        @click="openImportPicker"
      >
        {{ te('transfer.importRetry') }}
      </el-button>
    </div>

    <p
      v-if="notice"
      class="workbench__notice"
      :class="notice.tone === 'error' ? 'is-error' : 'is-success'"
      :role="notice.tone === 'error' ? 'alert' : 'status'"
    >
      {{ te(notice.key, notice.params) }}
    </p>

    <ImageUploadDialog :folder="folder" v-model="uploadDialogOpen" @insert="handleImageInsert" />

    <input
      ref="fileInputRef"
      class="workbench__file-input"
      type="file"
      accept=".md,.markdown,.txt,text/markdown,text/plain"
      tabindex="-1"
      aria-hidden="true"
      data-import-input="true"
      :disabled="props.disabled || importBusy"
      @change="handleImportChange"
    />
  </div>
</template>

<style scoped>
.workbench {
  display: flex;
  flex-direction: column;
  gap: 0.625rem;
  width: 100%;
  min-width: 0;
}

.workbench__header {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.5rem;
}

.workbench__modes {
  display: inline-flex;
  padding: 0.1875rem;
  border: 1px solid color-mix(in srgb, var(--edge) 75%, transparent);
  border-radius: 999px;
  background-color: color-mix(in srgb, var(--paper) 70%, transparent);
}

.workbench-mode {
  min-height: 2.25rem;
  padding: 0 0.875rem;
  border: none;
  border-radius: 999px;
  background-color: transparent;
  color: var(--muted);
  font: inherit;
  font-size: 0.875rem;
  font-weight: 600;
  line-height: 1;
  cursor: pointer;
  transition:
    background-color var(--duration) ease,
    color var(--duration) ease;
}

.workbench-mode.is-active {
  background-color: var(--accent);
  color: var(--on-accent);
}

.workbench-mode:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: 2px;
}

.workbench__transfer {
  display: flex;
  flex-wrap: wrap;
  gap: 0.375rem;
  margin-left: auto;
}

.workbench-button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 0.375rem;
  min-height: 2.5rem;
  padding: 0 0.75rem;
  border: 1px solid color-mix(in srgb, var(--edge) 75%, transparent);
  border-radius: 999px;
  background-color: color-mix(in srgb, var(--glass) 70%, transparent);
  color: var(--ink);
  font: inherit;
  font-size: 0.875rem;
  line-height: 1.2;
  cursor: pointer;
  transition:
    background-color var(--duration) ease,
    border-color var(--duration) ease,
    color var(--duration) ease;
}

.workbench-button:hover:not(:disabled) {
  border-color: var(--accent);
  background-color: color-mix(in srgb, var(--accent) 8%, transparent);
  color: var(--accent);
}

.workbench-button:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: 2px;
}

.workbench-button:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.workbench__panes {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 0.75rem;
  min-width: 0;
}

.workbench__panes.is-wide {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.pane {
  display: flex;
  flex-direction: column;
  min-width: 0;
  overflow: hidden;
  border: 1px solid color-mix(in srgb, var(--edge) 80%, transparent);
  border-radius: 0.875rem;
  background-color: color-mix(in srgb, var(--paper) 82%, transparent);
  transition:
    border-color var(--duration) ease,
    box-shadow var(--duration) ease;
}

.pane--editor:focus-within {
  border-color: color-mix(in srgb, var(--accent) 60%, var(--edge));
  box-shadow: 0 0 0 2px color-mix(in srgb, var(--accent) 22%, transparent);
}

.pane__bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem;
  min-height: 2.75rem;
  padding: 0.5rem 0.875rem;
  border-bottom: 1px solid color-mix(in srgb, var(--edge) 60%, transparent);
  background-color: color-mix(in srgb, var(--paper) 65%, transparent);
}

.pane__title {
  color: var(--muted);
  font-size: 0.875rem;
  font-weight: 600;
  letter-spacing: 0.02em;
}

.markdown-textarea {
  display: block;
  width: 100%;
  min-height: 26rem;
  padding: 0.75rem 0.875rem 1rem;
  border: none;
  background-color: transparent;
  color: var(--ink);
  font-family: var(--mono);
  font-size: 0.9375rem;
  line-height: 1.7;
  tab-size: 2;
  outline: none;
  resize: vertical;
}

.markdown-textarea::placeholder {
  color: color-mix(in srgb, var(--muted) 70%, transparent);
}

.markdown-textarea:disabled {
  opacity: 0.65;
  cursor: not-allowed;
}

.pane__preview-scroll {
  min-width: 0;
  min-height: 26rem;
  max-height: min(70vh, 44rem);
  overflow: auto;
}

.workbench__footer {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: 0.25rem 1rem;
}

.workbench__hint {
  flex: 1 1 14rem;
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.55;
}

.workbench__count {
  color: var(--muted);
  font-size: 0.875rem;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.workbench__error {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem 0.75rem;
  padding: 0.75rem 0.875rem;
  border: 1px solid color-mix(in srgb, var(--danger) 35%, transparent);
  border-radius: 0.875rem;
  background-color: color-mix(in srgb, var(--danger) 8%, var(--paper));
}

.workbench__error-text {
  display: flex;
  flex: 1 1 14rem;
  flex-direction: column;
  gap: 0.125rem;
  min-width: 0;
}

.workbench__error-title {
  color: var(--ink);
  font-weight: 600;
  font-size: 0.9375rem;
  line-height: 1.45;
}

.workbench__error-message {
  color: var(--ink);
  font-size: 0.875rem;
  line-height: 1.55;
  overflow-wrap: anywhere;
}

.workbench__error-action {
  min-height: 2.5rem;
  border-radius: 999px;
}

.workbench__notice {
  padding: 0.625rem 0.875rem;
  border-radius: 0.75rem;
  font-size: 0.875rem;
  line-height: 1.55;
  overflow-wrap: anywhere;
}

.workbench__notice.is-success {
  border: 1px solid color-mix(in srgb, var(--accent) 32%, transparent);
  background-color: color-mix(in srgb, var(--accent) 10%, var(--paper));
  color: var(--ink);
}

.workbench__notice.is-error {
  border: 1px solid color-mix(in srgb, var(--danger) 35%, transparent);
  background-color: color-mix(in srgb, var(--danger) 8%, var(--paper));
  color: var(--ink);
}

.workbench__file-input {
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

@media (max-width: 47.99rem) {
  .workbench__transfer {
    margin-left: 0;
    width: 100%;
  }

  .workbench__transfer .workbench-button {
    flex: 1 1 auto;
  }

  .markdown-textarea {
    min-height: 20rem;
  }

  .pane__preview-scroll {
    min-height: 18rem;
    max-height: none;
  }
}
</style>
