<script setup lang="ts">
import { useI18n } from '@/i18n';
import BrandMark from './BrandMark.vue';

const { t } = useI18n();
const year = new Date().getFullYear();
</script>

<template>
  <footer class="site-footer">
    <div
      class="mx-auto flex w-full max-w-6xl flex-col gap-4 px-4 py-8 md:flex-row md:items-center md:justify-between md:px-6 md:py-10"
    >
      <div class="flex items-center gap-3">
        <BrandMark />
        <div class="flex min-w-0 flex-col leading-snug">
          <span class="footer-brand">{{ t('brand.name') }}</span>
          <p class="text-sm text-muted">{{ t('footer.note') }}</p>
        </div>
      </div>
      <div class="flex flex-col gap-1 text-sm text-muted md:items-end">
        <p>{{ t('footer.rights', { year }) }}</p>
        <p>{{ t('footer.preferences') }}</p>
      </div>
    </div>
  </footer>
</template>
