<script setup lang="ts">
import { useI18n } from '@/i18n';
import BrandMark from './BrandMark.vue';

const { t } = useI18n();
const year = new Date().getFullYear();
</script>

<template>
  <footer class="site-footer">
    <div
      class="mx-auto flex w-full max-w-6xl flex-wrap items-center justify-between gap-x-4 gap-y-2 px-4 py-6 md:px-6 md:py-8"
    >
      <div class="flex items-center gap-2.5">
        <BrandMark />
        <span class="footer-brand">{{ t('brand.name') }}</span>
      </div>
      <p class="text-sm text-muted">{{ t('footer.rights', { year }) }}</p>
    </div>
  </footer>
</template>
