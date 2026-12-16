<script setup lang="ts">
import AppIcon from '@/components/AppIcon.vue';
import HealthPanel from '@/components/HealthPanel.vue';
import type { IconName } from '@/components/icon-data';
import { useI18n, type MessageKey } from '@/i18n';

interface FeatureItem {
  icon: IconName;
  titleKey: MessageKey;
  descriptionKey: MessageKey;
}

const { t } = useI18n();

const features: readonly FeatureItem[] = [
  {
    icon: 'sun',
    titleKey: 'current.featureThemeTitle',
    descriptionKey: 'current.featureThemeDescription',
  },
  {
    icon: 'sparkles',
    titleKey: 'current.featureMotionTitle',
    descriptionKey: 'current.featureMotionDescription',
  },
  {
    icon: 'activity',
    titleKey: 'current.featureHealthTitle',
    descriptionKey: 'current.featureHealthDescription',
  },
];

const upcomingKeys: readonly MessageKey[] = [
  'current.upcomingArticles',
  'current.upcomingTaxonomy',
  'current.upcomingArchive',
  'current.upcomingMoments',
  'current.upcomingMusic',
  'current.upcomingGames',
  'current.upcomingGallery',
  'current.upcomingProjects',
  'current.upcomingLinks',
  'current.upcomingGuestbook',
];
</script>

<template>
  <div class="space-y-14 md:space-y-20 lg:space-y-24">
    <section class="hero" aria-labelledby="hero-heading">
      <div class="reveal max-w-3xl">
        <p class="eyebrow">
          <AppIcon name="sparkles" :size="16" />
          <span>{{ t('hero.eyebrow') }}</span>
        </p>
        <h1 id="hero-heading" class="hero-title reveal reveal-delay-1">
          {{ t('hero.title') }}
        </h1>
        <p class="hero-lead reveal reveal-delay-2">{{ t('hero.lead') }}</p>
        <div class="hero-actions reveal reveal-delay-3">
          <a class="btn btn-primary" href="#status">
            <span>{{ t('hero.primaryCta') }}</span>
            <AppIcon name="arrow-down" :size="18" />
          </a>
          <a class="btn btn-secondary" href="#current">
            <span>{{ t('hero.secondaryCta') }}</span>
            <AppIcon name="arrow-down" :size="18" />
          </a>
        </div>
        <p class="hero-hint reveal reveal-delay-3">
          <AppIcon name="info" :size="16" />
          <span>{{ t('hero.preferenceHint') }}</span>
        </p>
      </div>
    </section>

    <section id="status" class="scroll-mt-28" aria-labelledby="status-heading">
      <header class="section-head reveal">
        <p class="eyebrow">
          <AppIcon name="activity" :size="16" />
          <span>{{ t('status.eyebrow') }}</span>
        </p>
        <h2 id="status-heading" class="section-title">{{ t('status.heading') }}</h2>
        <p class="section-lead">{{ t('status.description') }}</p>
      </header>
      <div class="reveal reveal-delay-1">
        <HealthPanel />
      </div>
    </section>

    <section id="current" class="scroll-mt-28" aria-labelledby="current-heading">
      <header class="section-head reveal">
        <p class="eyebrow">
          <AppIcon name="sparkles" :size="16" />
          <span>{{ t('current.eyebrow') }}</span>
        </p>
        <h2 id="current-heading" class="section-title">{{ t('current.heading') }}</h2>
        <p class="section-lead">{{ t('current.description') }}</p>
      </header>

      <div class="grid gap-5 md:gap-6 lg:grid-cols-[1.04fr_0.96fr]">
        <article
          class="glass-surface reveal reveal-delay-1 p-5 md:p-7"
          aria-labelledby="available-heading"
        >
          <div class="card-head">
            <h3 id="available-heading" class="card-title">{{ t('current.openTitle') }}</h3>
            <span class="badge badge-open">{{ t('current.openBadge') }}</span>
          </div>
          <ul class="mt-5 space-y-4">
            <li v-for="feature in features" :key="feature.titleKey" class="feature-item">
              <span class="feature-icon" aria-hidden="true">
                <AppIcon :name="feature.icon" :size="20" />
              </span>
              <div class="min-w-0">
                <h4 class="feature-title">{{ t(feature.titleKey) }}</h4>
                <p class="feature-description">{{ t(feature.descriptionKey) }}</p>
              </div>
            </li>
          </ul>
        </article>

        <article
          class="glass-surface reveal reveal-delay-2 p-5 md:p-7"
          aria-labelledby="upcoming-heading"
        >
          <div class="card-head">
            <h3 id="upcoming-heading" class="card-title">{{ t('current.upcomingTitle') }}</h3>
            <span class="badge badge-soon">{{ t('current.upcomingBadge') }}</span>
          </div>
          <p class="mt-4 text-muted">{{ t('current.upcomingDescription') }}</p>
          <ul class="mt-5 flex flex-wrap gap-2">
            <li v-for="key in upcomingKeys" :key="key" class="chip">{{ t(key) }}</li>
          </ul>
          <p class="upcoming-note">
            <AppIcon name="info" :size="16" />
            <span>{{ t('current.upcomingNote') }}</span>
          </p>
        </article>
      </div>
    </section>
  </div>
</template>
