<script setup lang="ts">
import { site } from './site';
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';

import ChapterOutline from './ChapterOutline.vue';

const props = defineProps<{
  slug: string;
  toc: { text: string; id: string; level: number }[];
  still: boolean;
}>();

const progress = ref(0);
const showTop = ref(false);
const activeHeading = ref('');
const emit = defineEmits<{ section: [id: string] }>();
watch(activeHeading, id => emit('section', id));
const resumePosition = ref(0);
const launcher = ref<HTMLButtonElement>();
const panelOpen = ref(false);
const pinned = ref(false);
const settingsOpen = ref(false);
const fullscreen = ref(false);
const fullscreenFailed = ref(false);
let ownsFullscreen = false;

function openOnHover(event: PointerEvent) {
  if (event.pointerType === 'mouse') panelOpen.value = true;
}

function closePanel() {
  panelOpen.value = false;
  pinned.value = false;
  directoryOpen.value = false;
  settingsOpen.value = false;
  fullscreenFailed.value = false;
}

function collapseOnLeave(event: PointerEvent) {
  if (event.pointerType === 'mouse' && !pinned.value &&
      !(event.currentTarget as HTMLElement).contains(document.activeElement)) closePanel();
}

function collapseOnBlur(event: FocusEvent) {
  if (!(event.currentTarget as HTMLElement).contains(event.relatedTarget as Node | null)) closePanel();
}

function togglePanel() {
  if (pinned.value) closePanel();
  else {
    pinned.value = true;
    panelOpen.value = true;
  }
}

function returnToTop() {
  cancelJump();
  scrollTarget().scrollTo({ top: 0, behavior: props.still ? 'instant' : 'smooth' });
}

function syncFullscreen() {
  fullscreen.value = Boolean(document.fullscreenElement);
  if (!fullscreen.value) ownsFullscreen = false;
}

async function toggleFullscreen() {
  fullscreenFailed.value = false;
  try {
    if (document.fullscreenElement) await document.exitFullscreen();
    else {
      await document.documentElement.requestFullscreen();
      ownsFullscreen = true;
    }
  } catch {
    fullscreenFailed.value = true;
  }
}
const directoryOpen = ref(false);
const storageKey = computed(() => `studio:reading:${props.slug}`);

let frame = 0;
let lastStoredPosition = 0;
let resizeObserver: ResizeObserver | undefined;

function readPosition() {
  try {
    const position = Number(localStorage.getItem(storageKey.value));
    return Number.isFinite(position) && position >= 160 ? position : 0;
  } catch {
    return 0;
  }
}

let surface: HTMLElement | null = null;
const scrollTarget = () => surface ?? window;
const scrollPosition = () => surface?.scrollTop ?? window.scrollY;
const inset = () => surface ? surface.getBoundingClientRect().top + 24 : 80;
const viewBottom = () => surface?.getBoundingClientRect().bottom ?? window.innerHeight;
function bindReader() {
  const host = document.querySelector<HTMLElement>('.reading-surface');
  const next = host && getComputedStyle(host).overflowY === 'auto' ? host : null;
  scrollTarget().removeEventListener('scroll', measureOnScroll);
  surface = next;
  scrollTarget().addEventListener('scroll', measureOnScroll, { passive:true });
}

function measure(save = false) {
  showTop.value = scrollPosition() > 64;
  const prose = document.getElementById('prose');
  if (!prose) return;

  const rect = prose.getBoundingClientRect();
  const viewportHeight = viewBottom();
  const readableHeight = Math.max(1, rect.height - viewportHeight + inset());
  const scrollDistance = Math.max(0, inset() - rect.top);
  progress.value = rect.bottom <= viewportHeight && rect.top < viewportHeight
    ? 100
    : Math.min(100, Math.round(scrollDistance / readableHeight * 100));

  // Keep the selected heading while passing intermediate sections and at a clamped page end.
  if (jumpFrame) return;
  if (selectedY !== scrollPosition()) {
    selectedY = undefined;
    let current = '';
    const threshold = inset() + 10;
    for (const item of props.toc) {
      const heading = document.getElementById(item.id);
      if (heading && heading.getBoundingClientRect().top <= threshold) current = item.id;
    }
    activeHeading.value = scrollPosition() + (surface?.clientHeight ?? viewportHeight) >= (surface ?? document.documentElement).scrollHeight - 1 && rect.top < 0
      ? props.toc.at(-1)?.id ?? current : current;
  }

  const position = Math.round(Math.min(scrollDistance, rect.height));
  if (!save || position < 160 || lastStoredPosition === position) return;
  try {
    localStorage.setItem(storageKey.value, String(position));
    lastStoredPosition = position;
  } catch {
    // Reading controls are still available when storage is blocked.
  }
}

function measureOnScroll() {
  cancelAnimationFrame(frame);
  frame = requestAnimationFrame(() => measure(true));
}

function reset() {
  bindReader();
  if (surface) surface.scrollTop = 0;
  cancelJump();
  cancelAnimationFrame(frame);
  resumePosition.value = readPosition();
  lastStoredPosition = resumePosition.value;
  closePanel();
  resizeObserver?.disconnect();
  const prose = document.getElementById('prose');
  if (prose) resizeObserver?.observe(prose);
  measure();
}

async function resumeReading() {
  const prose = document.getElementById('prose');
  if (!prose) return;

  const savedPosition = resumePosition.value;
  resumePosition.value = 0;
  launcher.value?.focus({ preventScroll: true });
  await nextTick();
  const rect = prose.getBoundingClientRect();
  const offset = Math.min(savedPosition, Math.max(0, rect.height - viewBottom() + inset()));
  scrollTarget().scrollTo({ top: scrollPosition() + rect.top + offset - inset(), behavior: 'instant' });
}

let jumpFrame = 0;
let selectedY: number | undefined;
function cancelJump() {
  cancelAnimationFrame(jumpFrame);
  jumpFrame = 0;
  selectedY = undefined;
}

function jump(id: string) {
  const heading = document.getElementById(id);
  if (!heading) return;

  closePanel();
  cancelJump();
  heading.tabIndex = -1;
  heading.focus({ preventScroll: true });
  activeHeading.value = id;
  const from = scrollPosition();
  const start = performance.now();
  let previousY = from;
  function step(now: number) {
    // A wheel, touch or keyboard scroll takes priority over the animation.
    if (!heading?.isConnected || scrollPosition() !== previousY) {
      cancelJump();
      measure();
      return;
    }
    const t = props.still ? 1 : Math.min(1, Math.max(0, now - start) / 420);
    const target = scrollPosition() + heading.getBoundingClientRect().top - inset();
    scrollTarget().scrollTo({ top: from + (target - from) * (1 - (1 - t) ** 3), behavior: 'instant' });
    previousY = scrollPosition();
    jumpFrame = t < 1 ? requestAnimationFrame(step) : 0;
    if (!jumpFrame) {
      selectedY = previousY;
      measure(true);
    }
  }
  jumpFrame = requestAnimationFrame(step);
}
defineExpose({ jump });

function measureOnResize() {
  bindReader();
  measure();
}

watch(() => props.slug, reset, { flush: 'post' });
watch(() => props.toc, () => measure(), { flush: 'post' });

onMounted(() => {
  resizeObserver = new ResizeObserver(() => measure());
  syncFullscreen();
  reset();

  window.addEventListener('resize', measureOnResize);
  document.addEventListener('fullscreenchange', syncFullscreen);
});

onBeforeUnmount(() => {
  cancelJump();
  scrollTarget().removeEventListener('scroll', measureOnScroll);
  window.removeEventListener('resize', measureOnResize);
  document.removeEventListener('fullscreenchange', syncFullscreen);
  if (ownsFullscreen && document.fullscreenElement) void document.exitFullscreen().catch(() => {});
  resizeObserver?.disconnect();
  cancelAnimationFrame(frame);
});
</script>

<template>
  <button
    v-show="showTop" type="button" class="back-top" aria-label="返回顶部"
    :title="`已阅读 ${progress}% · 返回顶部`" @click="returnToTop"
  >
    <svg viewBox="0 0 44 44" aria-hidden="true">
      <circle v-if="site?.studio.progress !== false" cx="22" cy="22" r="20" class="track" />
      <circle
        v-if="site?.studio.progress !== false" cx="22" cy="22" r="20" pathLength="100" stroke-dasharray="100"
        :stroke-dashoffset="100-progress" transform="rotate(-90 22 22)"
      />
      <path d="M22 30V14m-7 7 7-7 7 7" />
    </svg>
  </button>
  <div
    class="reading-tools"
    role="group"
    aria-label="阅读工具"
    @pointerenter="openOnHover"
    @pointerleave="collapseOnLeave"
    @focusout="collapseOnBlur"
    @keydown.esc.stop="closePanel(); launcher?.focus()"
  >
    <button ref="launcher" class="launcher" type="button" :aria-expanded="panelOpen" aria-controls="reading-tool-panel" @click="togglePanel">
      阅读工具
    </button>
    <div v-show="panelOpen" id="reading-tool-panel" class="tool-panel">
      <label class="progress-label">
        <span>阅读进度</span>
        <span aria-hidden="true">{{ progress }}%</span>
        <progress :value="progress" max="100" />
      </label>
      <div class="commands">
        <button type="button" :aria-expanded="settingsOpen" aria-controls="reading-settings" @click="settingsOpen = !settingsOpen">
          阅读设置
        </button>
        <button v-if="toc.length" type="button" :aria-expanded="directoryOpen" aria-controls="reading-directory" @click="directoryOpen = !directoryOpen">
          目录
        </button>
        <button type="button" @click="toggleFullscreen">{{ fullscreen ? '退出全屏' : '全屏' }}</button>
        <button v-if="resumePosition" type="button" @click="resumeReading">继续上次阅读</button>
      </div>
      <p v-if="fullscreenFailed" role="status">当前浏览器未能切换全屏。</p>
      <div v-show="settingsOpen" id="reading-settings"><slot /></div>
      <ChapterOutline
        v-if="toc.length && directoryOpen" id="reading-directory"
        :toc="toc" :active="activeHeading" :visible="panelOpen" label="正文目录" @jump="jump"
      />
    </div>
  </div>
</template>

<style scoped>
.back-top {
  position:fixed;z-index:5;right:clamp(16px,4vw,60px);bottom:18px;
  display:grid;place-items:center;width:46px;height:46px;border-radius:50%;
  color:var(--accent);background:var(--paper);box-shadow:0 3px 16px #07182624;
}
.back-top svg {width:44px;height:44px;stroke-width:2}
.track {stroke:var(--edge)}
.back-top:hover path {translate:0 -2px}
.back-top path {transition:translate .18s ease}
:global(.panorama:has(.mini-play) .back-top) {margin-bottom:56px}
.reading-tools {
  position:fixed;
  z-index:5;
  left:clamp(12px, 4vw, 60px);
  bottom:18px;
  display:grid;
  grid-template-columns:auto;
  justify-items:start;
  color:var(--ink);
}

.tool-panel,.launcher {
  background:var(--paper);
  border:1px solid var(--edge);
  border-radius:10px;
  box-shadow:0 4px 20px #07182619;
}

.tool-panel {
  grid-row:1;
  width:min(330px, calc(100vw - 32px));
  max-height: min(60dvh, 460px);
  overflow:auto;
  overscroll-behavior:contain;
  padding:12px;
}

.launcher {grid-row:2;min-height:44px;padding:0 12px;font-size:14px}
.progress-label {display:grid;grid-template-columns:1fr auto;gap:5px;color:var(--muted);font-size:13px}
progress {grid-column:1/-1;width:100%;height:6px;accent-color:var(--accent)}
.commands {display:flex;flex-wrap:wrap;gap:4px;margin-top:8px}
.commands button {min-height:36px;padding:0 8px;border:1px solid var(--edge);border-radius:5px;font-size:13px}
button[aria-expanded=true] {color:var(--accent)}
.tool-panel :deep(.note-outline) {margin-top:14px}
.tool-panel :deep(.chapters) {max-height:min(32dvh,240px)}
@media (max-width:700px) {
  .reading-tools,.back-top {bottom:calc(74px + env(safe-area-inset-bottom) + 8px)}
}
@media print {
  .reading-tools,.back-top {display:none}
}
</style>
