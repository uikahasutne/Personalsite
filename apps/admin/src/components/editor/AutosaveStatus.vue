<script setup lang="ts">
import { computed } from 'vue'

import ErrorNotice from '@/components/common/ErrorNotice.vue'
import { useI18n } from '@/i18n'
import { useEditorI18n, type EditorMessageKey } from '@/i18n/editor'
import type { AutosaveState } from './constants'

const props = defineProps<{
  state: AutosaveState
  isDirty: boolean
  isPublished: boolean
  isInvalid: boolean
  savedAt: string | null
  error: unknown
  manualBusy?: boolean
}>()

const emit = defineEmits<{ retry: [] }>()

const { formatTime } = useI18n()
const { te } = useEditorI18n()

const showError = computed(
  () => !props.isPublished && !props.manualBusy && props.state === 'error',
)

const statusKey = computed<EditorMessageKey | null>(() => {
  if (props.manualBusy) return null
  if (props.isPublished) return 'autosave.disabledPublished'
  if (props.state === 'error') return null
  if (props.isDirty && props.isInvalid) return 'autosave.pausedInvalid'
  if (props.state === 'saving') return 'autosave.saving'
  if (props.isDirty && props.state === 'waiting') return 'autosave.pending'
  if (props.isDirty) return 'autosave.unsaved'
  if (props.state === 'saved' && props.savedAt) return 'autosave.savedAt'
  return null
})

const statusText = computed(() => {
  const key = statusKey.value
  if (!key) return ''
  if (key === 'autosave.savedAt') {
    return te('autosave.savedAt', { time: formatTime(props.savedAt) })
  }
  return te(key)
})

const visible = computed(() => showError.value || statusText.value !== '')
</script>

<template>
  <div v-if="visible" class="autosave-status">
    <ErrorNotice
      v-if="showError"
      :error="props.error"
      :title="te('autosave.failedTitle')"
      :description="te('autosave.failedDescription')"
      show-retry
      :retry-label="te('autosave.retry')"
      @retry="emit('retry')"
    />
    <p
      v-else
      class="autosave-status__line"
      :class="{
        'is-saving': props.state === 'saving',
        'is-published': props.isPublished,
        'is-warning': props.isDirty && props.isInvalid,
      }"
      role="status"
      aria-live="polite"
      :aria-label="te('autosave.regionLabel')"
    >
      <span
        class="autosave-status__dot"
        :class="{ 'is-spinning': props.state === 'saving' }"
        aria-hidden="true"
      ></span>
      <span>{{ statusText }}</span>
    </p>
  </div>
</template>

<style scoped>
.autosave-status {
  margin-top: 0.625rem;
}

.autosave-status__line {
  display: flex;
  align-items: flex-start;
  gap: 0.5rem;
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.55;
  overflow-wrap: anywhere;
}

.autosave-status__line.is-warning {
  color: var(--ink);
}

.autosave-status__line.is-published {
  color: var(--muted);
}

.autosave-status__dot {
  flex: none;
  width: 0.5rem;
  height: 0.5rem;
  margin-top: 0.4rem;
  border-radius: 999px;
  background-color: color-mix(in srgb, var(--accent) 70%, transparent);
}

.autosave-status__dot.is-spinning {
  border: 2px solid color-mix(in srgb, var(--accent) 30%, transparent);
  border-top-color: var(--accent);
  background-color: transparent;
  animation: autosave-spin 0.9s linear infinite;
}

@keyframes autosave-spin {
  to {
    transform: rotate(360deg);
  }
}

@media (prefers-reduced-motion: reduce) {
  .autosave-status__dot.is-spinning {
    animation: none;
  }
}

:global(:root[data-motion='off']) .autosave-status__dot.is-spinning {
  animation: none;
}
</style>
