<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';

const props = defineProps<{
  slug: string;
  toc: { text: string; id: string }[];
  still: boolean;
}>();

const progress = ref(0);
const activeHeading = ref('');
const resumePosition = ref(0);
const compact = ref(false);
const directoryOpen = ref(false);
const storageKey = computed(() => `studio:reading:${props.slug}`);

let frame = 0;
let lastStoredPosition = 0;
let viewport: MediaQueryList | undefined;
let resizeObserver: ResizeObserver | undefined;

function readPosition() {
  try {
    const position = Number(localStorage.getItem(storageKey.value));
    return Number.isFinite(position) && position >= 160 ? position : 0;
  } catch {
    return 0;
  }
}

function measure(save = false) {
  const prose = document.getElementById('prose');
  if (!prose) return;

  const rect = prose.getBoundingClientRect();
  const viewportHeight = window.innerHeight;
  const readableHeight = Math.max(1, rect.height - viewportHeight + 80);
  const scrollDistance = Math.max(0, 80 - rect.top);
  progress.value = rect.bottom <= viewportHeight && rect.top < viewportHeight
    ? 100
    : Math.min(100, Math.round(scrollDistance / readableHeight * 100));

  let current = '';
  for (const item of props.toc) {
    const heading = document.getElementById(item.id);
    if (heading && heading.getBoundingClientRect().top <= 90) current = item.id;
  }
  activeHeading.value = current;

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
  cancelAnimationFrame(frame);
  resumePosition.value = readPosition();
  lastStoredPosition = resumePosition.value;
  directoryOpen.value = !compact.value;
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
  await nextTick();
  const rect = prose.getBoundingClientRect();
  const offset = Math.min(savedPosition, Math.max(0, rect.height - window.innerHeight + 80));
  window.scrollTo({ top: window.scrollY + rect.top + offset - 80, behavior: 'instant' });
}

function jump(id: string) {
  const heading = document.getElementById(id);
  if (!heading) return;

  if (compact.value) directoryOpen.value = false;
  requestAnimationFrame(() => {
    const top = window.scrollY + heading.getBoundingClientRect().top - 80;
    window.scrollTo({ top, behavior: props.still ? 'instant' : 'smooth' });
  });
}

function resize() {
  const matches = viewport?.matches ?? false;
  if (compact.value !== matches) {
    compact.value = matches;
    directoryOpen.value = !matches;
  }
  measure();
}

watch(() => props.slug, reset, { flush: 'post' });
watch(() => props.toc, () => measure(), { flush: 'post' });

onMounted(() => {
  viewport = window.matchMedia('(max-width: 850px)');
  resizeObserver = new ResizeObserver(() => measure());
  resize();
  reset();
  window.addEventListener('scroll', measureOnScroll, { passive: true });
  window.addEventListener('resize', resize);
});

onBeforeUnmount(() => {
  window.removeEventListener('scroll', measureOnScroll);
  window.removeEventListener('resize', resize);
  resizeObserver?.disconnect();
  cancelAnimationFrame(frame);
});
</script>

<template>
  <div class="reading-tools" role="group" aria-label="阅读工具">
    <label class="progress-label">
      <span>阅读进度</span>
      <span aria-hidden="true">{{ progress }}%</span>
      <progress :value="progress" max="100" />
    </label>
    <button v-if="resumePosition" class="resume" type="button" @click="resumeReading">
      继续上次阅读
    </button>
    <template v-if="toc.length">
      <button
        v-if="compact"
        class="directory-toggle"
        type="button"
        :aria-expanded="directoryOpen"
        @click="directoryOpen = !directoryOpen"
      >
        {{ directoryOpen ? '收起目录' : '展开目录' }}
      </button>
      <nav v-show="directoryOpen" class="directory" aria-label="文章目录">
        <strong v-if="!compact">目录</strong>
        <ol>
          <li v-for="item in toc" :key="item.id">
            <a
              :href="'#' + encodeURIComponent(item.id)"
              :aria-current="activeHeading === item.id ? 'location' : undefined"
              @click.prevent="jump(item.id)"
            >{{ item.text }}</a>
          </li>
        </ol>
      </nav>
    </template>
  </div>
</template>

<style scoped>
.reading-tools {
  display: block;
  color: var(--ink);
  min-width: 0;
}

.progress-label {
  display: grid;
  grid-template-columns: 1fr auto;
  gap: 0.35rem;
  color: var(--muted);
  font-size: 0.8rem;
}

progress {
  grid-column: 1 / -1;
  width: 100%;
  height: 0.35rem;
  accent-color: var(--accent);
}

.reading-tools :is(.resume, .directory-toggle) {
  margin-top: 0.65rem;
  padding: 0.35rem 0.5rem;
  border: 1px solid var(--edge);
  border-radius: 0.25rem;
  color: var(--ink);
  background: var(--paper);
}

.reading-tools .directory {
  display: block;
  margin-top: 0.8rem;
  max-height: 55vh;
  overflow: auto;
  font-size: 0.85rem;
}

.directory ol {
  margin: 0.45rem 0 0;
  padding: 0;
  list-style: none;
}

.directory a {
  display: block;
  text-align:left;
  line-height:1.65;
  padding: 0.5rem 0.55rem;
  border-inline-start: 2px solid var(--edge);
  color: var(--muted);
  overflow-wrap: anywhere;
}

.directory a:is(:hover, :focus-visible, [aria-current]) {
  color: var(--accent);
  border-color: var(--accent);
}

@media (max-width: 850px) {
  .reading-tools {
    position: static;
    display:flex;
    flex-wrap:wrap;
    align-items:center;
    gap:12px;
  }

  .progress-label {flex:1;min-width:100px}
  .reading-tools :is(.resume,.directory-toggle) {margin:0;border:none;font-size:14px;color:var(--accent)}
  .reading-tools .directory {
    width:100%;
    max-height: 35vh;
  }
}
</style>
