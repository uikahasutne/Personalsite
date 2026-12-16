<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import { useI18n } from '@/i18n';
import { isNavActive, resolveVisibleNav } from '@/lib/navigation';
import { useSettingsStore } from '@/stores/settings';
import AppIcon from './AppIcon.vue';
import BrandMark from './BrandMark.vue';
import MotionToggle from './MotionToggle.vue';
import ThemeSwitcher from './ThemeSwitcher.vue';

const { t } = useI18n();
const route = useRoute();
const settingsStore = useSettingsStore();

const brandName = computed(() => settingsStore.settings?.name ?? t('brand.name'));
const logo = computed(() => settingsStore.settings?.logo ?? '');
const visibleNav = computed(() => resolveVisibleNav(settingsStore.settings));
const hasAnnouncement = computed(() => Boolean(settingsStore.settings?.announcement));

const headerEl = ref<HTMLElement | null>(null);
const toggleRef = ref<HTMLButtonElement | null>(null);
const menuOpen = ref(false);
const scrolled = ref(false);

const isHome = computed(() => route.name === 'home');
// The home hero sits under a transparent header; it turns into the glass bar once
// scrolled, while the menu is open, or when an announcement bar occupies the top.
const isSolid = computed(
  () => !isHome.value || scrolled.value || menuOpen.value || hasAnnouncement.value,
);

function refreshScrolled(): void {
  scrolled.value = window.scrollY > 24;
}

function closeMenu(restoreFocus = false): void {
  if (!menuOpen.value) return;
  menuOpen.value = false;
  if (restoreFocus) {
    void nextTick(() => toggleRef.value?.focus());
  }
}

function toggleMenu(): void {
  menuOpen.value = !menuOpen.value;
}

function onScroll(): void {
  refreshScrolled();
}

function onKeydown(event: KeyboardEvent): void {
  if (event.key === 'Escape' && menuOpen.value) {
    event.preventDefault();
    closeMenu(true);
  }
}

function onPointerDown(event: PointerEvent): void {
  if (!menuOpen.value) return;
  const target = event.target;
  if (target instanceof Node && headerEl.value?.contains(target)) return;
  closeMenu(false);
}

watch(
  () => route.fullPath,
  () => {
    menuOpen.value = false;
    refreshScrolled();
  },
);

onMounted(() => {
  refreshScrolled();
  window.addEventListener('scroll', onScroll, { passive: true });
  document.addEventListener('keydown', onKeydown);
  document.addEventListener('pointerdown', onPointerDown);
});

onBeforeUnmount(() => {
  window.removeEventListener('scroll', onScroll);
  document.removeEventListener('keydown', onKeydown);
  document.removeEventListener('pointerdown', onPointerDown);
});
</script>

<template>
  <header
    ref="headerEl"
    class="site-header"
    :class="{
      'site-header--home': isHome,
      'is-solid': isSolid,
      'is-menu-open': menuOpen,
    }"
  >
    <div class="header-inner">
      <RouterLink
        :to="{ name: 'home' }"
        class="brand-link"
        :aria-label="t('a11y.brandHome', { name: brandName })"
      >
        <BrandMark :logo="logo" />
        <span class="brand-name">{{ brandName }}</span>
      </RouterLink>

      <nav class="desktop-nav" :aria-label="t('nav.legend')">
        <RouterLink
          v-for="item in visibleNav"
          :key="item.key"
          :to="{ name: item.routeName }"
          class="nav-link"
          :class="{ 'is-active': isNavActive(route.name, item.routeName) }"
          :aria-current="isNavActive(route.name, item.routeName) ? 'page' : undefined"
        >
          {{ t(item.labelKey) }}
        </RouterLink>
      </nav>

      <div class="header-actions">
        <div class="header-controls">
          <ThemeSwitcher />
          <MotionToggle />
        </div>
        <button
          ref="toggleRef"
          type="button"
          class="nav-toggle"
          :aria-expanded="menuOpen"
          aria-controls="site-mobile-nav"
          :aria-label="menuOpen ? t('nav.closeMenu') : t('nav.openMenu')"
          @click="toggleMenu"
        >
          <AppIcon :name="menuOpen ? 'close' : 'menu'" :size="20" />
        </button>
      </div>
    </div>

    <div v-if="menuOpen" id="site-mobile-nav" class="mobile-nav">
      <nav class="mobile-nav-list" :aria-label="t('nav.mobileLegend')">
        <RouterLink
          v-for="item in visibleNav"
          :key="item.key"
          :to="{ name: item.routeName }"
          class="mobile-nav-link"
          :class="{ 'is-active': isNavActive(route.name, item.routeName) }"
          :aria-current="isNavActive(route.name, item.routeName) ? 'page' : undefined"
          @click="closeMenu()"
        >
          {{ t(item.labelKey) }}
        </RouterLink>
      </nav>
      <div class="mobile-nav-controls">
        <ThemeSwitcher />
        <MotionToggle />
      </div>
    </div>
  </header>
</template>
