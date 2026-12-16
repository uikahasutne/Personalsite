<script setup lang="ts">
import AppIcon from '@/components/AppIcon.vue';
import HealthPanel from '@/components/HealthPanel.vue';
import { useI18n } from '@/i18n';

const { t } = useI18n();
</script>

<template>
  <div class="space-y-10 md:space-y-14">
    <section class="hero" aria-labelledby="hero-heading">
      <div class="reveal max-w-2xl">
        <p class="hero-mark" aria-hidden="true">
          <AppIcon name="sparkles" :size="18" />
        </p>
        <h1 id="hero-heading" class="hero-title reveal reveal-delay-1">
          {{ t('hero.title') }}
        </h1>
        <p class="hero-lead reveal reveal-delay-2">{{ t('hero.lead') }}</p>
      </div>
    </section>

    <section
      id="status"
      class="reveal reveal-delay-2 scroll-mt-28"
      aria-labelledby="status-heading"
    >
      <h2 id="status-heading" class="sr-only">{{ t('status.heading') }}</h2>
      <HealthPanel />
    </section>
  </div>
</template>
