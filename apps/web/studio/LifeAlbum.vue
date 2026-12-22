<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { listAlbums, listPhotos } from '../src/api/content';
import type { Page } from '../src/api/records';
import { safeMediaUrl } from '../src/lib/content';

const props = defineProps<{ mode: string; still: boolean }>();

interface Photo {
  id: string;
  src: string;
  caption: string;
  date: string;
  alt: string;
}

interface Album {
  cover?: string;
  id: string;
  title: string;
  description: string;
  photos: Photo[];
}

const demo: Album[] = [
  {
    id: 'coast', title: '沿着海岸', description: '从坡顶走到海边道口。',
    photos: [
      { id: 'hill', date:'2026-04-12', src: '/hill.png', caption: '坡顶望海', alt: '推着自行车从坡顶望向海湾' },
      { id: 'train', date:'2026-04-19', src: '/train.png', caption: '驶过海边道口', alt: '海边道口驶来的绿皮电车' },
    ],
  },
  {
    id: 'indoors', title: '窗前日常', description: '留给阅读和写字的午后。',
    photos: [{ id: 'desk', date:'2026-04-15', src: '/desk.png', caption: '窗边书桌', alt: '靠海窗边的书桌' }],
  },
];

const albums = ref<Album[]>([]);
const status = ref<'loading' | 'ready' | 'error'>('loading');
const attempt = ref(0);
const selected = ref<string | null>(null);
const broken = ref<Record<string, boolean>>({});
const dialog = ref<HTMLDialogElement>();
const index = ref(0);
const playing = ref(false);
let touchStart: { x: number; y: number } | null = null;

const visible = computed(() => albums.value.filter((album) => selected.value === null || selected.value === album.id));
const layout = ref<'album'|'date'|'masonry'>('album');
const photos = computed(() => {
  const list = visible.value.flatMap(album => album.photos);
  return layout.value === 'date' ? list.sort((a,b)=>b.date.localeCompare(a.date)) : list;
});
const groups = computed(() => {
  if (layout.value === 'album') return visible.value;
  if (layout.value === 'masonry') return [{id:'all',title:'',description:'',photos:photos.value}];
  const days = new Map<string, Photo[]>();
  for (const photo of photos.value) {
    if (!days.has(photo.date)) days.set(photo.date, []);
    days.get(photo.date)!.push(photo);
  }
  return Array.from(days, ([date, list]) => ({id:date,title:date,description:'',photos:list}));
});
const available = computed(() => photos.value.filter((photo) => photo.src && !broken.value[photo.id]));
const viewing = ref<Photo[]>([]);
const current = computed(() => viewing.value[index.value]);
const canNavigate = computed(() => viewing.value.length > 1);

async function allPages<T>(fetchPage: (page: number) => Promise<Page<T>>) {
  const items: T[] = [];
  for (let page = 1; ; page += 1) {
    const result = await fetchPage(page);
    items.push(...result.items);
    if (!result.items.length || result.page * result.size >= result.total) return items;
  }
}

watch([() => props.mode, attempt], async ([mode, retries], _, cleanup) => {
  const controller = new AbortController();
  cleanup(() => controller.abort());
  dialog.value?.close();
  finishPreview();
  selected.value = null;
  broken.value = {};
  if (mode === 'demo' || mode === 'long' || (mode === 'error' && retries > 0)) {
    albums.value = demo;
    status.value = 'ready';
    return;
  }
  albums.value = [];
  if (mode === 'empty') {
    status.value = 'ready';
    return;
  }
  if (mode === 'error') {
    status.value = 'error';
    return;
  }
  status.value = 'loading';
  if (mode === 'loading') return;
  const options = { signal: controller.signal };
  try {
    const albumRecords = await allPages((page) => listAlbums({ page }, options));
    const result: Album[] = [];
    for (const album of albumRecords) {
      const photoRecords = await allPages((page) => listPhotos({ albumId: album.id, page }, options));
      result.push({
        id: album.id,
        title: album.title,
        cover: safeMediaUrl(album.cover),
        description: album.description,
        photos: photoRecords.map((photo, offset) => ({
          id: photo.id,
          date: photo.createdAt.slice(0,10),
          src: safeMediaUrl(photo.image),
          caption: photo.caption,
          alt: photo.caption || `${album.title} · 照片 ${offset + 1}`,
        })),
      });
    }
    if (controller.signal.aborted) return;
    albums.value = result;
    status.value = 'ready';
  } catch {
    if (!controller.signal.aborted) status.value = 'error';
  }
}, { immediate: true });

function openPhoto(photo: Photo) {
  viewing.value = available.value;
  index.value = viewing.value.findIndex(({ id }) => id === photo.id);
  if (index.value >= 0) dialog.value?.showModal();
}

function finishPreview() {
  playing.value = false;
  viewing.value = [];
  touchStart = null;
}

function advance(step: number) {
  const total = viewing.value.length;
  if (total > 1) index.value = (index.value + step + total) % total;
}

function navigate(step: number) {
  playing.value = false;
  advance(step);
}

function swipeStart(event: TouchEvent) {
  const point = event.touches[0];
  touchStart = point && event.touches.length === 1 ? { x: point.clientX, y: point.clientY } : null;
}

function swipeEnd(event: TouchEvent) {
  const start = touchStart;
  touchStart = null;
  const end = event.changedTouches[0];
  if (!start || !end) return;
  const distance = end.clientX - start.x;
  if (Math.abs(distance) >= 48 && Math.abs(distance) > Math.abs(end.clientY - start.y)) {
    navigate(distance > 0 ? -1 : 1);
  }
}

watch(playing, (active, _, cleanup) => {
  if (!active) return;
  const timer = window.setInterval(() => advance(1), 4500);
  cleanup(() => window.clearInterval(timer));
});
</script>

<template>
  <section class="life-albums" aria-label="相册">
    <p v-if="status === 'loading'" class="album-status" role="status">正在加载相册…</p>
    <div v-else-if="status === 'error'" class="album-status">
      <p role="alert">相册加载失败。</p>
      <button type="button" @click="attempt++">重试</button>
    </div>
    <p v-else-if="!albums.length" class="album-status" role="status">暂时没有相册。</p>
    <template v-else>
      <div role="group" class="album-filters" aria-label="筛选相册">
        <button type="button" :aria-pressed="selected === null" @click="selected = null">全部照片</button>
        <button v-for="album in albums" :key="album.id" type="button" :aria-pressed="selected === album.id" @click="selected = album.id">
          <img v-if="album.cover" class="album-thumb" :src="album.cover" alt="" />
          {{ album.title }}
        </button>
      </div>
      <div class="album-filters" role="group" aria-label="照片排版">
        <button v-for="(label,key) in {album:'分相册',date:'按上传日期',masonry:'瀑布流'}" :key="key" :aria-pressed="layout===key" @click="layout=key">{{ label }}</button>
      </div>
      <p v-if="!groups.length" role="status">这个相册还没有照片。</p>
      <section v-for="album in groups" :key="album.id" class="album-group">
        <header v-if="album.title">
          <h2>{{ album.title }}</h2>
          <p v-if="album.description">{{ album.description }}</p>
        </header>
        <div v-if="album.photos.length" class="album-photos" :class="{masonry:layout==='masonry'}">
          <figure v-for="photo in album.photos" :key="photo.id">
            <button v-if="photo.src && !broken[photo.id]" type="button" class="photo-trigger" :aria-label="`查看${photo.caption || photo.alt}`" @click="openPhoto(photo)">
              <img :src="photo.src" :alt="photo.alt" loading="lazy" decoding="async" @error="broken[photo.id] = true" />
            </button>
            <p v-else class="photo-unavailable">照片暂时无法显示</p>
            <figcaption v-if="photo.caption">{{ photo.caption }}</figcaption>
          </figure>
        </div>
        <p v-else role="status">这个相册还没有照片。</p>
      </section>
    </template>
    <dialog ref="dialog" class="album-preview" aria-label="照片预览" @close="finishPreview" @keydown.left.prevent="navigate(-1)" @keydown.right.prevent="navigate(1)">
      <header>
        <p v-if="current" :aria-live="playing ? 'off' : 'polite'">第 {{ index + 1 }} 张，共 {{ viewing.length }} 张</p>
        <button type="button" autofocus @click="dialog?.close()">关闭</button>
      </header>
      <figure v-if="current" class="preview-photo" @touchstart.passive="swipeStart" @touchend.passive="swipeEnd" @touchcancel="touchStart = null">
        <img v-if="!broken[current.id]" :key="current.id" :src="current.src" :alt="current.alt" @error="broken[current.id] = true" />
        <p v-else role="alert">照片暂时无法显示</p>
        <figcaption v-if="current.caption">{{ current.caption }}</figcaption>
      </figure>
      <footer v-if="canNavigate">
        <button type="button" @click="navigate(-1)">上一张</button>
        <button type="button" @click="playing = !playing">{{ playing ? '暂停幻灯片' : '播放幻灯片' }}</button>
        <button type="button" @click="navigate(1)">下一张</button>
      </footer>
    </dialog>
  </section>
</template>

<style scoped>
.album-thumb {width:32px;height:32px;object-fit:cover;border-radius:6px;vertical-align:middle;margin-right:7px}
.life-albums { padding: 0 0 3rem; color: var(--ink); }
.album-filters { display: flex; flex-wrap: wrap; gap: .5rem 1.25rem; border-bottom: 1px solid var(--edge); }
.album-filters button, .album-status button {
  padding: .65rem 0;
  border: 0;
  background: transparent;
  color: var(--muted);
  cursor: pointer;
}
.album-filters [aria-pressed='true'] { border-bottom: 2px solid var(--accent); color: var(--ink); }
.album-status button { color: var(--accent); text-decoration: underline; }
.album-status { padding: 2rem 0; }
.album-group { margin-top: 1.5rem; }
.album-group h2 { font-size: 1.4rem; }
.album-group header {border:0}
.album-group header p { margin: .5rem 0 1rem; }
.album-photos { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 1.5rem; }
.album-photos.masonry {display:block;columns:3 240px;column-gap:1.25rem}
.masonry figure {break-inside:avoid;padding-bottom:1.5rem}
.masonry .photo-trigger,.masonry .photo-trigger img {aspect-ratio:auto;height:auto}
.album-photos figure, .preview-photo { margin: 0; }
.album-photos figure:only-child { grid-column: 1 / -1; width: min(100%, 48rem); }
.photo-trigger, .photo-unavailable { display: block; width: 100%; aspect-ratio: 16 / 10; background: var(--paper); }
.photo-trigger { padding: 0; border: 0; cursor: zoom-in; }
.photo-trigger img { display: block; width: 100%; height: 100%; object-fit: cover; }
.photo-unavailable { display: grid; place-items: center; margin: 0; border: 1px solid var(--edge); }
figcaption { padding-top: .65rem; font-size: .9rem; }
.album-preview {
  position: fixed;
  inset: 0;
  width: 100%;
  height: 100%;
  max-width: none;
  max-height: none;
  box-sizing: border-box;
  margin: 0;
  padding: clamp(.8rem, 3vw, 2rem);
  background: #151916;
  color: #f5f2e8;
  border: 0;
}
.album-preview[open] { display: grid; grid-template-rows: auto minmax(0, 1fr) auto; gap: .75rem; }
.album-preview header, .album-preview footer {background:transparent;color:inherit;border:0;padding:0; display: flex; align-items: center; gap: .5rem; }
.album-preview header { justify-content: space-between; }
.album-preview footer { justify-content: center; flex-wrap: wrap; }
.album-preview header p {color:inherit; margin: 0; }
.album-preview button { cursor: pointer; background: transparent; color: inherit; border: 1px solid #a6ab9e; border-radius: 4px; padding: .55rem .8rem; }
.preview-photo { display: grid; grid-template-rows: minmax(0, 1fr) auto; justify-items: center; align-items: center; touch-action: pan-y pinch-zoom; }
.preview-photo img { display: block; width: 100%; height: 100%; object-fit: contain; }
.preview-photo figcaption { color: inherit; }
@media (max-width: 640px) {
  .album-photos { grid-template-columns: 1fr; }
}
</style>
