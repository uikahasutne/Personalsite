<script setup lang="ts">
import { computed, useId } from 'vue'

import { MAX_LONG_TEXT_CHARS, charCount } from './featureForm'
import { useFeatureI18n } from '@/i18n/features'

const props = withDefaults(
  defineProps<{
    modelValue: string
    fieldLabel: string
    maxlength?: number
    placeholder?: string
    disabled?: boolean
    rows?: number
    error?: string | null
  }>(),
  {
    maxlength: MAX_LONG_TEXT_CHARS,
    placeholder: '',
    disabled: false,
    rows: 4,
    error: null,
  },
)

const emit = defineEmits<{
  'update:modelValue': [value: string]
}>()

const { tf } = useFeatureI18n()
const uid = useId()
const inputId = `feature-text-${uid}`
const count = computed(() => charCount(props.modelValue))
const valueModel = computed({
  get: () => props.modelValue,
  set: (value: string) => emit('update:modelValue', value),
})
</script>

<template>
  <div class="feature-textarea" :class="{ 'has-error': !!error }">
    <label class="feature-label" :for="inputId">{{ fieldLabel }}</label>
    <el-input
      :id="inputId"
      v-model="valueModel"
      type="textarea"
      :rows="rows"
      :maxlength="maxlength"
      :placeholder="placeholder"
      :disabled="disabled"
      resize="vertical"
      :aria-invalid="error ? 'true' : undefined"
    />
    <p class="feature-counter" aria-hidden="true">
      {{ tf('edit.field.charCount', { count, max: maxlength }) }}
    </p>
    <p v-if="error" class="feature-error" role="alert">{{ error }}</p>
  </div>
</template>

<style scoped>
.feature-textarea {
  display: flex;
  flex-direction: column;
  gap: 0.375rem;
  min-width: 0;
}

.feature-textarea :deep(.el-textarea__inner) {
  min-height: 5.5rem;
}

.feature-textarea.has-error :deep(.el-textarea__inner) {
  box-shadow: 0 0 0 1px var(--danger) inset;
}

.feature-label {
  color: var(--ink);
  font-size: 0.9375rem;
  font-weight: 600;
}

.feature-counter {
  align-self: flex-end;
  color: var(--muted);
  font-size: 0.8125rem;
  font-variant-numeric: tabular-nums;
}

.feature-error {
  color: var(--danger);
  font-size: 0.875rem;
  line-height: 1.5;
  overflow-wrap: anywhere;
}
</style>
