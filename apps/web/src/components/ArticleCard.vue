<script setup lang="ts">
import { computed } from 'vue';
import type { Summary } from '@/api/articles';
import { useI18n } from '@/i18n';
import { formatArticleDate } from '@/lib/articles';
import AppIcon from './AppIcon.vue';

const props = withDefaults(
  defineProps<{
    article: Summary;
    variant?: 'bento' | 'list' | 'related';
  }>(),
  { variant: 'bento' },
);

const { t, locale } = useI18n();

const publishedLabel = computed(() =>
  formatArticleDate(props.article.publishedAt, locale.value),
);

const maxTags = computed(() => (props.variant === 'bento' ? 3 : 2));

const visibleTags = computed(() => props.article.tags.slice(0, maxTags.value));
const hiddenTagCount = computed(() => Math.max(0, props.article.tags.length - visibleTags.value.length));
</script>

<template>
  <article class="article-card" :class="`article-card--${variant}`">
    <div class="article-card-inner">
      <p v-if="article.category" class="article-card-category">
        <RouterLink
          :to="{ name: 'articles', query: { categoryId: article.category.id } }"
          class="category-chip"
        >
          {{ article.category.name }}
        </RouterLink>
      </p>

      <h3 class="article-card-title">
        <RouterLink
          :to="{ name: 'article-detail', params: { slug: article.slug } }"
          class="article-card-link"
        >
          {{ article.title }}
        </RouterLink>
      </h3>

      <p v-if="article.excerpt" class="article-card-excerpt">{{ article.excerpt }}</p>

      <ul v-if="visibleTags.length" class="tag-row article-card-tags">
        <li v-for="tag in visibleTags" :key="tag.id">
          <RouterLink
            :to="{ name: 'articles', query: { tagId: tag.id } }"
            class="tag-chip"
          >
            #{{ tag.name }}
          </RouterLink>
        </li>
        <li v-if="hiddenTagCount > 0" class="tag-more">+{{ hiddenTagCount }}</li>
      </ul>

      <div class="article-card-meta">
        <span v-if="publishedLabel" class="meta-item">
          <AppIcon name="calendar" :size="15" />
          <time v-if="article.publishedAt" :datetime="article.publishedAt">{{ publishedLabel }}</time>
        </span>
        <span class="meta-item">
          <AppIcon name="eye" :size="15" />
          <span>{{ t('article.views', { count: article.viewCount }) }}</span>
        </span>
      </div>
    </div>
  </article>
</template>
