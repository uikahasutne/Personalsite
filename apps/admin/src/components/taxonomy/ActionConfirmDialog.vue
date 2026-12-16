<script setup lang="ts">
import { ElDialog } from 'element-plus'

const props = withDefaults(
  defineProps<{
    modelValue: boolean
    title: string
    message: string
    hint?: string
    confirmText: string
    cancelText: string
    tone?: 'primary' | 'danger'
    loading?: boolean
    errorText?: string | null
    errorMeta?: { code: string; requestId: string | null } | null
    metaLabels?: { requestId: string; errorCode: string }
  }>(),
  {
    hint: '',
    tone: 'primary',
    loading: false,
    errorText: null,
    errorMeta: null,
    metaLabels: () => ({ requestId: 'Request ID', errorCode: 'Error code' }),
  },
)

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  confirm: []
  cancel: []
}>()

function cancel(): void {
  if (props.loading) return
  emit('update:modelValue', false)
  emit('cancel')
}

function confirm(): void {
  if (props.loading) return
  emit('confirm')
}
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    :title="title"
    width="min(32rem, calc(100vw - 2rem))"
    :close-on-click-modal="!loading"
    :close-on-press-escape="!loading"
    :show-close="!loading"
    align-center
    class="taxonomy-confirm-dialog"
    @update:model-value="(value: boolean) => !value && cancel()"
  >
    <div class="confirm-body">
      <slot />
      <p class="confirm-message">{{ message }}</p>
      <p v-if="hint" class="confirm-hint">{{ hint }}</p>
      <div v-if="errorText" class="confirm-error" role="alert">
        <p class="confirm-error__text">{{ errorText }}</p>
        <dl v-if="errorMeta" class="confirm-error__meta">
          <div v-if="errorMeta.requestId">
            <dt>{{ metaLabels.requestId }}</dt>
            <dd>{{ errorMeta.requestId }}</dd>
          </div>
          <div v-if="errorMeta.code">
            <dt>{{ metaLabels.errorCode }}</dt>
            <dd>{{ errorMeta.code }}</dd>
          </div>
        </dl>
      </div>
    </div>
    <template #footer>
      <div class="confirm-actions">
        <el-button class="confirm-button" :disabled="loading" @click="cancel">
          {{ cancelText }}
        </el-button>
        <el-button
          :type="tone === 'danger' ? 'danger' : 'primary'"
          class="confirm-button"
          :loading="loading"
          :disabled="loading"
          :aria-busy="loading"
          @click="confirm"
        >
          {{ confirmText }}
        </el-button>
      </div>
    </template>
  </el-dialog>
</template>

<style scoped>
.confirm-body {
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
}

.confirm-message {
  color: var(--ink);
  font-size: 0.9375rem;
  line-height: 1.7;
  overflow-wrap: anywhere;
}

.confirm-hint {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.confirm-error {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  margin-top: 0.25rem;
  padding: 0.75rem 0.875rem;
  border: 1px solid color-mix(in srgb, var(--danger) 35%, transparent);
  border-radius: 0.875rem;
  background-color: color-mix(in srgb, var(--danger) 8%, var(--paper));
}

.confirm-error__text {
  color: var(--danger);
  font-size: 0.875rem;
  font-weight: 600;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.confirm-error__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 0.25rem 1rem;
  margin: 0;
  color: var(--muted);
  font-size: 0.8125rem;
}

.confirm-error__meta div {
  display: flex;
  gap: 0.375rem;
  min-width: 0;
}

.confirm-error__meta dd {
  margin: 0;
  color: var(--ink);
  font-family: var(--mono);
  overflow-wrap: anywhere;
}

.confirm-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 0.5rem;
}

.confirm-actions :deep(.el-button) {
  min-height: 2.75rem;
  margin-left: 0;
  padding: 0 1.125rem;
  border-radius: 999px;
}

@media (max-width: 29.99rem) {
  .confirm-actions {
    flex-direction: column-reverse;
  }

  .confirm-actions :deep(.el-button) {
    width: 100%;
  }
}
</style>
