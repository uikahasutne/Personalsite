<script setup lang="ts">
import { computed } from 'vue'
import { WarningFilled } from '@element-plus/icons-vue'

import { ApiError } from '@/api/http'
import { useI18n } from '@/i18n'
import { errorMessageKey, type ErrorContext } from '@/utils/errors'

const props = withDefaults(
  defineProps<{
    error: unknown
    title?: string
    description?: string
    context?: ErrorContext
    showRetry?: boolean
    retrying?: boolean
    retryLabel?: string
    variant?: 'inline' | 'panel'
  }>(),
  {
    context: 'default',
    showRetry: false,
    retrying: false,
    variant: 'inline',
  },
)

const emit = defineEmits<{ retry: [] }>()

const { t } = useI18n()

const apiError = computed<ApiError | null>(() =>
  props.error instanceof ApiError ? props.error : null,
)

const message = computed(() => t(errorMessageKey(props.error, props.context)))

const metaEntries = computed<Array<{ label: string; value: string }>>(() => {
  const entries: Array<{ label: string; value: string }> = []
  if (!apiError.value) return entries
  if (apiError.value.requestId) {
    entries.push({ label: t('common.requestId'), value: apiError.value.requestId })
  }
  if (apiError.value.code) {
    entries.push({ label: t('common.errorCode'), value: apiError.value.code })
  }
  return entries
})

const retryText = computed(() =>
  props.retrying ? t('common.retrying') : (props.retryLabel ?? t('common.retry')),
)
</script>

<template>
  <div class="error-notice" :class="`error-notice--${variant}`" role="alert">
    <div class="error-notice__icon" aria-hidden="true">
      <el-icon :size="variant === 'panel' ? 24 : 20">
        <WarningFilled />
      </el-icon>
    </div>
    <div class="error-notice__content">
      <p v-if="title" class="error-notice__title">{{ title }}</p>
      <p class="error-notice__message">{{ message }}</p>
      <p v-if="description" class="error-notice__description">{{ description }}</p>
      <dl v-if="metaEntries.length > 0" class="error-notice__meta">
        <div v-for="entry in metaEntries" :key="entry.label" class="error-notice__meta-item">
          <dt>{{ entry.label }}</dt>
          <dd>{{ entry.value }}</dd>
        </div>
      </dl>
      <div v-if="showRetry" class="error-notice__actions">
        <el-button
          type="primary"
          plain
          :loading="retrying"
          :disabled="retrying"
          :aria-busy="retrying"
          @click="emit('retry')"
        >
          {{ retryText }}
        </el-button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.error-notice {
  display: flex;
  gap: 0.75rem;
  padding: 0.875rem 1rem;
  border: 1px solid color-mix(in srgb, var(--danger) 35%, transparent);
  border-radius: 0.875rem;
  background-color: color-mix(in srgb, var(--danger) 8%, var(--paper));
  color: var(--ink);
}

.error-notice--panel {
  gap: 1rem;
  padding: clamp(1.25rem, 3vw, 1.75rem);
  border-radius: calc(var(--radius) * 1.25);
}

.error-notice__icon {
  display: flex;
  flex: none;
  padding-top: 0.125rem;
  color: var(--danger);
}

.error-notice__content {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 0.375rem;
  min-width: 0;
}

.error-notice__title {
  color: var(--ink);
  font-family: var(--title);
  font-size: 1.0625rem;
  font-weight: 600;
  line-height: 1.35;
}

.error-notice--panel .error-notice__title {
  font-size: 1.25rem;
}

.error-notice__message {
  font-size: 0.9375rem;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.error-notice__description {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.6;
}

.error-notice__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 0.25rem 1.25rem;
  margin: 0.25rem 0 0;
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.5;
}

.error-notice__meta-item {
  display: flex;
  align-items: baseline;
  gap: 0.375rem;
  min-width: 0;
}

.error-notice__meta-item dt {
  flex: none;
}

.error-notice__meta-item dd {
  margin: 0;
  color: var(--ink);
  font-family: var(--mono);
  font-size: 0.875rem;
  overflow-wrap: anywhere;
}

.error-notice__actions {
  margin-top: 0.5rem;
}

.error-notice__actions :deep(.el-button) {
  min-height: 2.75rem;
  padding: 0 1.125rem;
  border-radius: 999px;
}
</style>
