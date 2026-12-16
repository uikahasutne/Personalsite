<script setup lang="ts">
import { computed } from 'vue';
import { useI18n } from '@/i18n';
import { resolveVisibleNav } from '@/lib/navigation';
import { useSettingsStore } from '@/stores/settings';
import AppIcon from './AppIcon.vue';
import BrandMark from './BrandMark.vue';

const { t } = useI18n();
const settingsStore = useSettingsStore();
const year = new Date().getFullYear();

const brandName = computed(() => settingsStore.settings?.name ?? t('brand.name'));
const logo = computed(() => settingsStore.settings?.logo ?? '');
const visibleNav = computed(() => resolveVisibleNav(settingsStore.settings));
const socials = computed(() => settingsStore.settings?.socials ?? []);
const footerText = computed(() => {
  const configured = settingsStore.settings?.footer;
  return configured && configured.length > 0 ? configured : t('footer.tagline');
});
</script>

<template>
  <footer class="site-footer">
    <div class="footer-inner">
      <div class="footer-brand-wrap">
        <RouterLink
          :to="{ name: 'home' }"
          class="brand-link"
          :aria-label="t('a11y.brandHome', { name: brandName })"
        >
          <BrandMark :logo="logo" />
          <span class="footer-brand">{{ brandName }}</span>
        </RouterLink>
        <p class="footer-note">{{ footerText }}</p>
      </div>

      <nav class="footer-nav" :aria-label="t('footer.navLegend')">
        <RouterLink
          v-for="item in visibleNav"
          :key="item.key"
          :to="{ name: item.routeName }"
          class="footer-link"
        >
          {{ t(item.labelKey) }}
        </RouterLink>
      </nav>

      <ul v-if="socials.length > 0" class="footer-socials" :aria-label="t('footer.socialLegend')">
        <li v-for="(social, index) in socials" :key="`${index}-${social.url}`">
          <a
            class="social-link"
            :href="social.url"
            target="_blank"
            rel="noopener noreferrer"
          >
            <span>{{ social.label }}</span>
            <AppIcon name="external-link" :size="13" />
            <span class="sr-only">{{ t('footer.externalHint') }}</span>
          </a>
        </li>
      </ul>

      <p class="footer-rights">{{ t('footer.rights', { year, brand: brandName }) }}</p>
    </div>
  </footer>
</template>
