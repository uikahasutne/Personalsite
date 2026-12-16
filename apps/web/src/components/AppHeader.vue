<script setup lang="ts">
import { useI18n } from '@/i18n';
import BrandMark from './BrandMark.vue';
import MotionToggle from './MotionToggle.vue';
import ThemeSwitcher from './ThemeSwitcher.vue';

const { t } = useI18n();
</script>

<template>
  <header class="site-header">
    <div
      class="mx-auto flex w-full max-w-6xl flex-wrap items-center justify-between gap-x-4 gap-y-2 px-4 py-3 md:px-6"
    >
      <RouterLink :to="{ name: 'home' }" class="brand-link" :aria-label="t('a11y.brandHome')">
        <BrandMark />
        <span class="flex min-w-0 flex-col leading-tight">
          <span class="brand-name">{{ t('brand.name') }}</span>
          <span class="brand-note hidden md:block">{{ t('brand.note') }}</span>
        </span>
      </RouterLink>

      <div class="flex flex-wrap items-center justify-end gap-2">
        <ThemeSwitcher />
        <MotionToggle />
      </div>
    </div>
  </header>
</template>
