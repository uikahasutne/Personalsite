<script setup lang="ts">
import AppIcon from '@/components/AppIcon.vue';
import { useI18n } from '@/i18n';

const { t } = useI18n();
</script>

<template>
  <div class="page-shell">
    <section class="not-found" aria-labelledby="not-found-heading">
      <div class="glass-surface not-found-card reveal">
        <p class="not-found-code">{{ t('notFound.eyebrow') }}</p>
        <h1 id="not-found-heading" class="hero-title not-found-title">
          {{ t('notFound.title') }}
        </h1>
        <p class="hero-lead not-found-lead">{{ t('notFound.description') }}</p>
        <div class="not-found-actions">
          <RouterLink :to="{ name: 'home' }" class="btn btn-primary">
            <AppIcon name="arrow-left" :size="18" />
            <span>{{ t('notFound.backHome') }}</span>
          </RouterLink>
          <RouterLink :to="{ name: 'articles' }" class="btn btn-secondary">
            <AppIcon name="book-open" :size="18" />
            <span>{{ t('notFound.browseArticles') }}</span>
          </RouterLink>
          <RouterLink :to="{ name: 'home', hash: '#status' }" class="btn btn-secondary">
            <AppIcon name="activity" :size="18" />
            <span>{{ t('notFound.viewStatus') }}</span>
          </RouterLink>
        </div>
      </div>
    </section>
  </div>
</template>
