<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, watch, watchEffect } from 'vue';
import { useRoute } from 'vue-router';
import AppFooter from '@/components/AppFooter.vue';
import AppHeader from '@/components/AppHeader.vue';
import AppIcon from '@/components/AppIcon.vue';
import SiteBackdrop from '@/components/SiteBackdrop.vue';
import GlobalPlayer from '@/components/music/GlobalPlayer.vue';
import { useI18n } from '@/i18n';
import { backgroundKeyForRoute } from '@/lib/navigation';
import { detailTitle } from '@/lib/page-meta';
import { resolvePageBackground } from '@/lib/settings';
import { applySiteTheme } from '@/lib/theme';
import { usePreferencesStore } from '@/stores/preferences';
import { useSettingsStore } from '@/stores/settings';

const DEFAULT_DESCRIPTION = '个人博客：记录技术、生活与所爱。';

const { t } = useI18n();
const route = useRoute();
const settingsStore = useSettingsStore();
const preferences = usePreferencesStore();

const quietBackdrop = computed(() => route.meta.quiet === true);
const announcement = computed(() => settingsStore.settings?.announcement ?? '');

// The home hero owns its own background layer; every other route uses the
// shared backdrop layer with a readability scrim.
const pageBackground = computed(() => {
  const key = backgroundKeyForRoute(route.name);
  if (!key || key === 'home') return null;
  return resolvePageBackground(settingsStore.settings, key);
});

// Read public settings on first load and re-read them on every navigation.
watch(
  () => route.fullPath,
  () => {
    void settingsStore.load();
  },
  { immediate: true },
);

// Returning to the tab re-reads settings so changes saved in the admin appear
// without a navigation. Hidden tabs never trigger a request; the listener is
// removed when the app shell unmounts.
function onVisibilityChange(): void {
  if (document.visibilityState === 'visible') {
    void settingsStore.load();
  }
}

onMounted(() => {
  document.addEventListener('visibilitychange', onVisibilityChange);
});

onBeforeUnmount(() => {
  document.removeEventListener('visibilitychange', onVisibilityChange);
});

watchEffect(() => {
  applySiteTheme(settingsStore.settings);
});

watchEffect(() => {
  preferences.setSiteMotion(settingsStore.settings ? settingsStore.settings.motion : true);
});

watchEffect(() => {
  const current = settingsStore.settings;
  const brand = current?.name ?? t('brand.name');
  const seoTitle = current?.seo.title ?? '';
  const base = seoTitle || brand;
  const override = detailTitle.value;
  let title: string;

  if (override) {
    title = `${override} · ${base}`;
  } else if (route.name === 'home') {
    title = seoTitle || t('meta.titleHome', { brand });
  } else {
    const key = route.meta.titleKey ?? 'meta.title';
    title = key === 'meta.title' ? base : t(key, { brand: base });
  }
  if (document.title !== title) document.title = title;

  const description = current?.seo.description ? current.seo.description : DEFAULT_DESCRIPTION;
  const meta = document.querySelector('meta[name="description"]');
  if (meta && meta.getAttribute('content') !== description) {
    meta.setAttribute('content', description);
  }
});

function skipToMain(event: MouseEvent): void {
  const target = document.getElementById('main-content');
  if (!target) return;
  event.preventDefault();
  target.focus();
  target.scrollIntoView({ block: 'start' });
}
</script>

<template>
  <div class="site-shell" :class="{ 'site-shell--home': route.name === 'home' }">
    <SiteBackdrop :quiet="quietBackdrop" :background="pageBackground" />
    <a class="skip-link" href="#main-content" @click="skipToMain">
      {{ t('a11y.skipToContent') }}
    </a>
    <AppHeader />
    <aside
      v-if="announcement"
      class="site-announcement"
      :class="{ 'site-announcement--home': route.name === 'home' }"
      role="note"
      :aria-label="t('announcement.label')"
    >
      <div class="announcement-inner">
        <span class="announcement-icon" aria-hidden="true">
          <AppIcon name="megaphone" :size="18" />
        </span>
        <p class="announcement-text">{{ announcement }}</p>
      </div>
    </aside>
    <main id="main-content" class="site-main" tabindex="-1">
      <RouterView />
    </main>
    <GlobalPlayer />
    <AppFooter />
  </div>
</template>
