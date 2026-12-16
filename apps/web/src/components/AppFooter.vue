<script setup lang="ts">
import { useI18n } from '@/i18n';
import { navItems } from '@/lib/navigation';
import BrandMark from './BrandMark.vue';

const { t } = useI18n();
const year = new Date().getFullYear();
</script>

<template>
  <footer class="site-footer">
    <div class="footer-inner">
      <div class="footer-brand-wrap">
        <RouterLink :to="{ name: 'home' }" class="brand-link" :aria-label="t('a11y.brandHome')">
          <BrandMark />
          <span class="footer-brand">{{ t('brand.name') }}</span>
        </RouterLink>
        <p class="footer-note">{{ t('footer.tagline') }}</p>
      </div>

      <nav class="footer-nav" :aria-label="t('footer.navLegend')">
        <RouterLink
          v-for="item in navItems"
          :key="item.routeName"
          :to="{ name: item.routeName }"
          class="footer-link"
        >
          {{ t(item.labelKey) }}
        </RouterLink>
      </nav>

      <p class="footer-rights">{{ t('footer.rights', { year }) }}</p>
    </div>
  </footer>
</template>
