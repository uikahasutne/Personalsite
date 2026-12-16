<script setup lang="ts">
import { MarkdownReader } from '@blog/markdown'

import { useEditorI18n } from '@/i18n/editor'

const props = defineProps<{ source: string }>()
const { te, markdownLocale } = useEditorI18n()
</script>

<template>
  <div class="markdown-preview">
    <p v-if="props.source.trim() === ''" class="markdown-preview__empty">
      {{ te('workbench.previewPlaceholder') }}
    </p>
    <MarkdownReader v-else :source="props.source" :locale="markdownLocale" preview />
  </div>
</template>

<style scoped>
.markdown-preview {
  min-width: 0;
  padding: 1rem 1.125rem 1.25rem;
}

.markdown-preview__empty {
  max-width: 28rem;
  margin: 1.5rem auto;
  color: var(--muted);
  font-size: 0.9375rem;
  line-height: 1.7;
  text-align: center;
}
</style>
