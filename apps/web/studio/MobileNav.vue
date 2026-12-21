<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue';
import { useRoute } from 'vue-router';

const props = defineProps<{ paths: string[]; scene: string; mode: string; still: boolean }>();
const route = useRoute();
const open = ref(false);
const hidden = ref(false);
const navigation = ref<HTMLElement>();
const toggle = ref<HTMLButtonElement>();
const path = computed(() => route.path.replace(/\/$/, ''));
const query = computed(() => ({ scene: props.scene, mode: props.mode }));
const entries = [
  { path: '/d', label: '首页', icon: 'm3 11 9-8 9 8M5 10v11h5v-6h4v6h5V10' },
  { path: '/d/articles', label: '文章', icon: 'M6 3h8l4 4v14H6zM14 3v5h4M9 12h6m-6 4h6' },
  { path: '/d/notes', label: '笔记', icon: 'M6 3h13v18H6zM9 7h7m-7 4h7m-7 4h4M4 7h3m-3 4h3m-3 4h3' },
  { path: '/d/life', label: '生活', icon: 'M20.8 8.5c0 4-8.8 10-8.8 10s-8.8-6-8.8-10a4.5 4.5 0 0 1 8.8-1 4.5 4.5 0 0 1 8.8 1Z' },

  { path: '/d/projects', label: '项目', icon: 'M3 6h7l2 2h9v12H3zM3 10h18' },
  { path: '/d/about', label: '关于', icon: 'M16 8a4 4 0 1 1-8 0 4 4 0 0 1 8 0M4 21a8 7 0 0 1 16 0' },
];
const sorted = computed(() => props.paths.filter(p=>p!=='/d/community').map(path=>entries.find(entry=>entry.path===path)!));
const primary = computed(() => sorted.value.slice(0,4));
const secondary = computed(() => [
  ...sorted.value.slice(4).map(item=>({...item,tab:undefined})),
  ...(props.paths.includes('/d/community') ? [{ path: '/d/community', label: '友链', tab:undefined },
  { path: '/d/community', label: '留言板', tab: 'board' }] : []),
]);
const moreActive = computed(() => secondary.value.some(item => item.path === path.value));

let previousY = 0;
let travel = 0;

function trackScroll() {
  const y = Math.max(0, window.scrollY);
  const delta = y - previousY;
  previousY = y;
  if (y < 24 || open.value) {
    hidden.value = false;
    travel = 0;
    return;
  }
  if (!delta) return;
  travel = Math.sign(delta) === Math.sign(travel) ? travel + delta : delta;
  if (Math.abs(travel) >= 12) {
    hidden.value = travel > 0;
    travel = 0;
  }
}

function handleOutside(event: PointerEvent) {
  if (event.target instanceof Node && !navigation.value?.contains(event.target)) open.value = false;
}

function closeAndFocus() {
  if (!open.value) return;
  open.value = false;
  toggle.value?.focus();
}

watch(() => route.fullPath, () => {
  open.value = false;
  hidden.value = false;
  travel = 0;
  previousY = Math.max(0, window.scrollY);
});
onMounted(() => {
  previousY = Math.max(0, window.scrollY);
  window.addEventListener('scroll', trackScroll, { passive: true });
  document.addEventListener('pointerdown', handleOutside);
});
onUnmounted(() => {
  window.removeEventListener('scroll', trackScroll);
  document.removeEventListener('pointerdown', handleOutside);
});
</script>

<template>
  <div
    ref="navigation"
    class="mobile-navigation"
    :class="{ hidden: hidden && !open, still }"
    role="navigation"
    aria-label="手机底部导航"
    @keydown.esc="closeAndFocus"
  >
    <div class="destinations" :style="{gridTemplateColumns: 'repeat('+(primary.length+Number(!!secondary.length))+',minmax(0,1fr))'}">
      <RouterLink
        v-for="item in primary"
        :key="item.path"
        class="destination"
        :to="{ path: item.path, query }"
        :aria-current="path === item.path ? 'page' : undefined"
        @click="open = false"
      >
        <svg viewBox="0 0 24 24" aria-hidden="true"><path :d="item.icon" /></svg>
        {{ item.label }}
      </RouterLink>
      <button
        v-if="secondary.length"
        ref="toggle"
        class="destination"
        type="button"
        :class="{ active: moreActive }"
        :aria-expanded="open"
        aria-controls="studio-mobile-more"
        @click="open = !open"
      >
        <svg viewBox="0 0 24 24" aria-hidden="true">
          <circle cx="5" cy="12" r="1" /><circle cx="12" cy="12" r="1" /><circle cx="19" cy="12" r="1" />
        </svg>
        更多
      </button>
    </div>
    <div v-show="open" id="studio-mobile-more" class="more">
      <RouterLink
        v-for="item in secondary"
        :key="item.label"
        :to="{ path: item.path, query: { ...query, tab: item.tab } }"
        :aria-current="path === item.path && (route.query.tab === 'board' ? 'board' : undefined) === item.tab ? 'page' : undefined"
        @click="closeAndFocus"
      >
        {{ item.label }}
      </RouterLink>
    </div>
  </div>
</template>

<style scoped>
.mobile-navigation {
  display: none;
}

@media (max-width: 700px) {
  .mobile-navigation {
    position: fixed;
    z-index: 8;
    inset: auto 0 0;
    display: block;
    color: var(--ink);
    background: color-mix(in srgb, var(--paper) 96%, transparent);
    box-shadow: 0 -1px color-mix(in srgb, currentColor 20%, transparent);
    padding: 0 env(safe-area-inset-right) env(safe-area-inset-bottom) env(safe-area-inset-left);
    transition: transform 180ms ease;
  }

  .mobile-navigation.hidden:not(:has(:focus-visible)) {
    transform: translateY(calc(100% + 2px));
    pointer-events: none;
  }

  .destinations {
    display: grid;
    grid-template-columns: repeat(5, minmax(0, 1fr));
    height: 60px;
  }

  .destination {
    display: grid;
    align-content: center;
    justify-items: center;
    gap: 3px;
    min-width: 0;
    margin: 0;
    padding: 0;
    border: 0;
    border-radius: 0;
    background: none;
    color: inherit;
    font-size: 12px;
    line-height: 1.25;
  }

  .destination svg {
    width: 21px;
    height: 21px;
    fill: none;
    stroke: currentColor;
    stroke-width: 1.6;
    stroke-linecap: round;
    stroke-linejoin: round;
  }

  .destination[aria-current='page'],
  .destination.active,
  .destination[aria-expanded='true'],
  .more [aria-current='page'] {
    color: var(--accent);
  }

  .more {
    position: absolute;
    inset: auto max(12px, env(safe-area-inset-right)) calc(100% + 8px) auto;
    width: min(200px, calc(100% - 24px));
    max-height: calc(100dvh - 84px - env(safe-area-inset-bottom));
    overflow: auto;
    padding: 6px;
    border: 1px solid color-mix(in srgb, currentColor 20%, transparent);
    border-radius: 12px;
    background: var(--paper);
    box-shadow: 0 8px 24px #06152045;
  }

  .more a {
    display: flex;
    align-items: center;
    min-height: 44px;
    padding: 0 12px;
  }

  .destination:focus-visible,
  .more a:focus-visible {
    outline: 2px solid var(--accent);
    outline-offset: -3px;
  }

  .mobile-navigation.still {
    transition: none;
  }
}

@media (prefers-reduced-motion: reduce) {
  .mobile-navigation {
    transition: none;
  }
}

@media print {
  .mobile-navigation {
    display: none;
  }
}
</style>
