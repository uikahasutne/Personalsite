<script setup lang="ts">
import { computed } from 'vue'

import type { ArticleStatus } from '@/api/articles'
import { useI18n } from '@/i18n'

const props = defineProps<{ status: ArticleStatus }>()

const { t } = useI18n()

const label = computed(() =>
  t(`articles.status.${props.status === 'PRIVATE' ? 'private' : props.status === 'PUBLISHED' ? 'published' : 'draft'}`),
)
</script>

<template>
  <el-tag
    class="status-tag"
    :class="`status-tag--${status.toLowerCase()}`"
    effect="plain"
  >
    <span class="status-tag__dot" aria-hidden="true"></span>
    <span>{{ label }}</span>
  </el-tag>
</template>

<style scoped>
.status-tag {
  display: inline-flex;
  flex: none;
  align-items: center;
  gap: 0.375rem;
  height: auto;
  padding: 0.25rem 0.625rem;
  border-radius: 999px;
  font-size: 0.875rem;
  font-weight: 600;
  line-height: 1.4;
}

.status-tag__dot {
  width: 0.4375rem;
  height: 0.4375rem;
  border-radius: 999px;
  background-color: currentColor;
}

.status-tag--draft {
  --el-tag-bg-color: color-mix(in srgb, var(--muted) 10%, transparent);
  --el-tag-border-color: color-mix(in srgb, var(--muted) 38%, transparent);
  --el-tag-text-color: var(--ink);
}

.status-tag--published {
  --el-tag-bg-color: color-mix(in srgb, var(--accent) 14%, transparent);
  --el-tag-border-color: color-mix(in srgb, var(--accent) 40%, transparent);
  --el-tag-text-color: var(--accent);
}

.status-tag--private {
  --el-tag-bg-color: color-mix(in srgb, var(--el-color-warning) 12%, transparent);
  --el-tag-border-color: color-mix(in srgb, var(--el-color-warning) 45%, transparent);
  --el-tag-text-color: var(--ink);
}
</style>
