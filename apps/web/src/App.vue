<script setup lang="ts">
import AppFooter from '@/components/AppFooter.vue';
import AppHeader from '@/components/AppHeader.vue';
import SiteBackdrop from '@/components/SiteBackdrop.vue';
import { useI18n } from '@/i18n';

const { t } = useI18n();

function skipToMain(event: MouseEvent): void {
  const target = document.getElementById('main-content');
  if (!target) return;
  event.preventDefault();
  target.focus();
  target.scrollIntoView({ block: 'start' });
}
</script>

<template>
  <div class="site-shell">
    <SiteBackdrop />
    <a class="skip-link" href="#main-content" @click="skipToMain">
      {{ t('a11y.skipToContent') }}
    </a>
    <AppHeader />
    <main id="main-content" class="site-main" tabindex="-1">
      <RouterView />
    </main>
    <AppFooter />
  </div>
</template>
