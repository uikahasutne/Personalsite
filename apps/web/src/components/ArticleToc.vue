<script setup lang="ts">
import { useI18n } from '@/i18n';
import type { TocItem } from '@/types/markdown';
import AppIcon from './AppIcon.vue';

withDefaults(
  defineProps<{
    items: TocItem[];
    activeId?: string;
  }>(),
  { activeId: '' },
);

const emit = defineEmits<{
  select: [item: TocItem];
}>();

const { t } = useI18n();

function onSelect(item: TocItem): void {
  emit('select', item);
}

function depthClass(level: number): string {
  return `toc-item--depth-${Math.min(Math.max(level, 1), 4)}`;
}
</script>

<template>
  <nav class="article-toc" :aria-label="t('article.toc.ariaLabel')">
    <p class="article-toc-heading">
      <AppIcon name="list" :size="16" />
      <span>{{ t('article.toc') }}</span>
    </p>
    <p v-if="items.length === 0" class="article-toc-empty">{{ t('article.toc.empty') }}</p>
    <ol v-else class="toc-list">
      <li
        v-for="item in items"
        :key="item.id"
        class="toc-item"
        :class="depthClass(item.level)"
      >
        <a
          :href="'#' + encodeURIComponent(item.id)"
          class="toc-link"
          :class="{ 'is-active': item.id === activeId }"
          :aria-current="item.id === activeId ? 'location' : undefined"
          @click="onSelect(item)"
        >
          {{ item.text }}
        </a>
      </li>
    </ol>
  </nav>
</template>
