<script setup lang="ts">
import { computed } from 'vue'

import { useEditorI18n, type EditorMessageKey } from '@/i18n/editor'
import EditorToolbarIcon from './EditorToolbarIcon.vue'
import type { FormatAction } from './markdownActions'

interface ToolbarItem {
  action: FormatAction
  labelKey: EditorMessageKey
  paths: readonly string[]
  shortcut?: string
}

const props = defineProps<{ disabled?: boolean }>()
const emit = defineEmits<{
  action: [action: FormatAction]
  upload: []
}>()

const { te } = useEditorI18n()

const groups = computed<ToolbarItem[][]>(() => [
  [
    {
      action: 'bold',
      labelKey: 'toolbar.bold',
      shortcut: 'Control+B Meta+B',
      paths: [
        'M7 5h6a3.5 3.5 0 0 1 0 7H7z',
        'M7 12h7a3.5 3.5 0 0 1 0 7H7z',
      ],
    },
    {
      action: 'italic',
      labelKey: 'toolbar.italic',
      shortcut: 'Control+I Meta+I',
      paths: ['M10 5h7', 'M7 19h7', 'M14 5l-4 14'],
    },
    {
      action: 'heading',
      labelKey: 'toolbar.heading',
      paths: ['M6 5v14', 'M18 5v14', 'M6 12h12', 'M20 8h2v8'],
    },
    {
      action: 'quote',
      labelKey: 'toolbar.quote',
      paths: ['M5 11h5v5H7v2', 'M14 11h5v5h-3v2'],
    },
  ],
  [
    {
      action: 'inlineCode',
      labelKey: 'toolbar.inlineCode',
      paths: ['M9 8l-4 4 4 4', 'M15 8l4 4-4 4'],
    },
    {
      action: 'codeBlock',
      labelKey: 'toolbar.codeBlock',
      paths: [
        'M5 5h14a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z',
        'M10 10l-2 2 2 2',
        'M14 10l2 2-2 2',
      ],
    },
  ],
  [
    {
      action: 'ul',
      labelKey: 'toolbar.ul',
      paths: ['M9 7h11', 'M9 12h11', 'M9 17h11', 'M4 7h.01', 'M4 12h.01', 'M4 17h.01'],
    },
    {
      action: 'ol',
      labelKey: 'toolbar.ol',
      paths: ['M10 7h10', 'M10 12h10', 'M10 17h10', 'M4 5l1-1v5', 'M3.5 15.5c0-.8.7-1.5 1.5-1.5s1.5.6 1.5 1.3c0 1.2-2 1.8-3 3.2h3'],
    },
    {
      action: 'task',
      labelKey: 'toolbar.task',
      paths: [
        'M11 7h9',
        'M11 12h9',
        'M11 17h9',
        'M4 6h4v4H4z',
        'M4.5 13l1.5 1.5L9 11.5',
      ],
    },
  ],
  [
    {
      action: 'link',
      labelKey: 'toolbar.link',
      shortcut: 'Control+K Meta+K',
      paths: [
        'M10 14a4 4 0 0 0 5.7 0l2.3-2.3a4 4 0 0 0-5.7-5.7L11 7.3',
        'M14 10a4 4 0 0 0-5.7 0L6 12.3a4 4 0 0 0 5.7 5.7l1.3-1.3',
      ],
    },
    {
      action: 'table',
      labelKey: 'toolbar.table',
      paths: [
        'M5 5h14a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z',
        'M4 10h16',
        'M4 15h16',
        'M10 5v14',
        'M15 5v14',
      ],
    },
    {
      action: 'rule',
      labelKey: 'toolbar.rule',
      paths: ['M4 12h16'],
    },
  ],
])

const uploadPaths = [
  'M12 16V6',
  'M8 10l4-4 4 4',
  'M5 19h14',
] as const

function trigger(action: FormatAction): void {
  if (props.disabled) return
  emit('action', action)
}

function openUpload(): void {
  if (props.disabled) return
  emit('upload')
}
</script>

<template>
  <div class="editor-toolbar" role="toolbar" :aria-label="te('workbench.toolbarLabel')">
    <div v-for="(group, groupIndex) in groups" :key="groupIndex" class="editor-toolbar__group">
      <button
        v-for="item in group"
        :key="item.action"
        type="button"
        class="toolbar-button"
        :disabled="props.disabled"
        :aria-label="te(item.labelKey)"
        :title="te(item.labelKey)"
        :aria-keyshortcuts="item.shortcut"
        :data-toolbar-action="item.action"
        @click="trigger(item.action)"
      >
        <EditorToolbarIcon :paths="item.paths" />
      </button>
    </div>
    <div class="editor-toolbar__group">
      <button
        type="button"
        class="toolbar-button toolbar-button--upload"
        :disabled="props.disabled"
        :aria-label="te('toolbar.uploadImage')"
        :title="te('toolbar.uploadImage')"
        data-toolbar-action="upload-image"
        @click="openUpload"
      >
        <EditorToolbarIcon :paths="uploadPaths" />
        <span class="toolbar-button__text">{{ te('toolbar.uploadImage') }}</span>
      </button>
    </div>
  </div>
</template>

<style scoped>
.editor-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.375rem;
  padding: 0.5rem;
  border-bottom: 1px solid color-mix(in srgb, var(--edge) 60%, transparent);
  background-color: color-mix(in srgb, var(--paper) 65%, transparent);
}

.editor-toolbar__group {
  display: inline-flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.25rem;
  padding-right: 0.375rem;
  margin-right: 0.125rem;
  border-right: 1px solid color-mix(in srgb, var(--edge) 60%, transparent);
}

.editor-toolbar__group:last-child {
  padding-right: 0;
  margin-right: 0;
  border-right: none;
}

.toolbar-button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 0.375rem;
  min-width: 2.5rem;
  min-height: 2.5rem;
  padding: 0 0.5rem;
  border: 1px solid transparent;
  border-radius: 0.625rem;
  background-color: transparent;
  color: var(--ink);
  font: inherit;
  font-size: 0.875rem;
  line-height: 1;
  cursor: pointer;
  transition:
    background-color var(--duration) ease,
    border-color var(--duration) ease,
    color var(--duration) ease;
}

.toolbar-button:hover {
  border-color: color-mix(in srgb, var(--accent) 35%, var(--edge));
  background-color: color-mix(in srgb, var(--accent) 10%, transparent);
  color: var(--accent);
}

.toolbar-button:active {
  background-color: color-mix(in srgb, var(--accent) 18%, transparent);
}

.toolbar-button:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: 2px;
}

.toolbar-button:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.toolbar-button--upload {
  padding: 0 0.625rem;
  border-color: color-mix(in srgb, var(--edge) 75%, transparent);
  background-color: color-mix(in srgb, var(--glass) 70%, transparent);
}

.toolbar-button__text {
  white-space: nowrap;
}

@media (max-width: 47.99rem) {
  .toolbar-button--upload .toolbar-button__text {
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
}
</style>
