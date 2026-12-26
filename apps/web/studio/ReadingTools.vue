<script setup lang="ts">
import { preview, site } from './site';
import { onBeforeUnmount, onMounted, ref, watch } from 'vue';

import ChapterOutline from './ChapterOutline.vue';

const props = defineProps<{
  kind: 'article' | 'note';
  slug: string;
  toc: { text: string; id: string; level: number }[];
  still: boolean;
}>();

const storageWarning = ref(false);
const storageMessages = {
  zh: '浏览器存储不可用，无法保存阅读位置。',
  en: 'Browser storage unavailable. Reading position cannot be saved.',
  ja: 'ブラウザーのストレージが利用できないため、読書位置を保存できません。',
};
const progress = ref(0);
const showTop = ref(false);
const activeHeading = ref('');
const emit = defineEmits<{ section: [id: string] }>();
watch(activeHeading, id => emit('section', id));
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
  stopRestoring();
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
// Both reader pages are keyed by slug. Keep the key bound to this instance during navigation.
const legacyKey = `studio:reading:${props.slug}`;
const storageKey = `studio:reading:v2:${props.kind}:${props.slug}`;
type Bookmark = { top: number; heading?: string; headingOffset?: number };
let frame = 0;
let saveTimer = 0;
let restoreFrame = 0;
let resizeObserver: ResizeObserver | undefined;
let restoring: Bookmark | undefined;
let lastTop = 0;

function readPosition(prose: HTMLElement): Bookmark | undefined {
  if (preview) return;
  try {
    const raw = localStorage.getItem(storageKey);
    if (raw !== null) {
      const saved = JSON.parse(raw);
      return Number.isFinite(saved?.top) && saved.top > 0 ? saved : undefined;
    }
    // The previous reader stored a distance from the start of the prose.
    const offset = Number(localStorage.getItem(legacyKey));
    if (Number.isFinite(offset) && offset > 0) {
      return { top: scrollPosition() + prose.getBoundingClientRect().top - inset() + offset };
    }
  } catch { storageWarning.value = true; }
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
    // The TOC follows document order. Avoid measuring every heading on every frame.
    let low = 0;
    let high = props.toc.length;
    while (low < high) {
      const middle = (low + high) >>> 1;
      const heading = document.getElementById(props.toc[middle]!.id);
      if (heading && heading.getBoundingClientRect().top <= threshold) {
        current = heading.id;
        low = middle + 1;
      } else high = middle;
    }
    activeHeading.value = scrollPosition() + (surface?.clientHeight ?? viewportHeight) >= (surface ?? document.documentElement).scrollHeight - 1 && rect.top < 0
      ? props.toc.at(-1)?.id ?? current : current;
  }

  if (save && !restoring && !saveTimer) saveTimer = window.setTimeout(savePosition, 200);
}

function savePosition() {
  clearTimeout(saveTimer);
  saveTimer = 0;
  const top = Math.max(0, Math.round(scrollPosition()));
  if (preview || top === lastTop) return;
  if (restoring) stopRestoring();
  const prose = document.getElementById('prose');
  if (!prose) return;
  const data: Bookmark = { top };
  const heading = activeHeading.value && document.getElementById(activeHeading.value);
  if (top && heading && prose.contains(heading)) {
    data.heading = heading.id;
    data.headingOffset = heading.getBoundingClientRect().top - prose.getBoundingClientRect().top;
  }
  try {
    // An explicit zero also supersedes a legacy bookmark after returning to the top.
    localStorage.setItem(storageKey, JSON.stringify(data));
    lastTop = top;
    storageWarning.value = false;
  } catch { storageWarning.value = true; }
}

function flushPosition() {
  if (document.visibilityState === 'hidden') savePosition();
}

function measureOnScroll() {
  if (restoring && Math.abs(scrollPosition() - lastTop) > 1) stopRestoring();
  cancelAnimationFrame(frame);
  frame = requestAnimationFrame(() => measure(true));
}

function stopRestoring() {
  if (!restoring) return;
  document.documentElement.classList.remove('restoring-reading');
  cancelAnimationFrame(restoreFrame);
  restoring = undefined;
}

function restorePosition() {
  const prose = document.getElementById('prose');
  if (!restoring || !prose) return;
  const { top, heading, headingOffset } = restoring;
  const anchor = heading && document.getElementById(heading);
  // Compensate for reflow above the current section as images and code blocks load.
  const shift = anchor && prose.contains(anchor) && typeof headingOffset === 'number'
    ? anchor.getBoundingClientRect().top - prose.getBoundingClientRect().top - headingOffset : 0;
  scrollTarget().scrollTo({ top: Math.max(0, top + shift), behavior: 'instant' });
  lastTop = Math.round(scrollPosition());
  measure();
}

function reset() {
  bindReader();
  const prose = document.getElementById('prose');
  if (!prose) return;
  let target: HTMLElement | null = null;
  try { if (location.hash) target = document.getElementById(decodeURIComponent(location.hash.slice(1))); }
  catch { /* Ignore malformed fragments. */ }
  if (target && prose.contains(target)) {
    jump(target.id);
  } else {
    restoring = readPosition(prose);
    if (restoring) {
      // Avoid a second browser scroll adjustment when the header collapses.
      document.documentElement.classList.add('restoring-reading');
      // Slow code highlighting and media can reflow well after first paint.
      // Keep the bookmark anchored until the reader scrolls or navigates.
      restorePosition();
      // Vue Router may reset document scrolling after mounting the reader.
      restoreFrame = requestAnimationFrame(() => {
        if (scrollPosition() === 0 || Math.abs(scrollPosition() - lastTop) <= 1) restorePosition();
      });
    } else if (surface) surface.scrollTop = 0;
  }
  resizeObserver?.observe(prose);
  measure();
}

let jumpFrame = 0;
let selectedY: number | undefined;
function cancelJump() {
  cancelAnimationFrame(jumpFrame);
  jumpFrame = 0;
  selectedY = undefined;
}

function jump(id: string) {
  stopRestoring();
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

watch(() => props.toc, () => measure(), { flush: 'post' });

onMounted(() => {
  resizeObserver = new ResizeObserver(() => {
    if (restoring && Math.abs(scrollPosition() - lastTop) <= 1) restorePosition();
    else measure();
  });
  syncFullscreen();
  reset();

  window.addEventListener('pagehide', savePosition);
  document.addEventListener('visibilitychange', flushPosition);
  window.addEventListener('resize', measureOnResize);
  document.addEventListener('fullscreenchange', syncFullscreen);
});

onBeforeUnmount(() => {
  savePosition();
  stopRestoring();
  window.removeEventListener('pagehide', savePosition);
  document.removeEventListener('visibilitychange', flushPosition);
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
      <p v-if="storageWarning" role="status">{{ storageMessages.zh }}</p>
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
:global(html.restoring-reading),:global(html.restoring-reading .reading-surface) {overflow-anchor:none}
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
