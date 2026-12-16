<script setup lang="ts">
/**
 * Integration example for apps/web ArticleBody.vue (T05W contract).
 *
 * The article shell owns TOC layout, reading progress, reading time, prev/next
 * and related articles; it forwards CORE's MarkdownReader props and toc event:
 *
 *   <ArticleBody :source="detail.markdown" :locale="locale" @toc="onToc" />
 *
 * Admin editor live preview uses the same component with preview:
 *
 *   <ArticleBody :source="draft.markdown" :locale="locale" preview />
 */
import { MarkdownReader, type MarkdownLocale, type TocEntry } from '@blog/markdown';

const props = withDefaults(
  defineProps<{
    source: string;
    locale?: MarkdownLocale;
    preview?: boolean;
  }>(),
  { locale: 'zh-CN', preview: false },
);

const emit = defineEmits<{
  (event: 'toc', toc: TocEntry[]): void;
}>();

function handleToc(toc: TocEntry[]): void {
  emit('toc', toc);
}
</script>

<template>
  <MarkdownReader
    :source="props.source"
    :locale="props.locale"
    :preview="props.preview"
    @toc="handleToc"
  />
</template>
