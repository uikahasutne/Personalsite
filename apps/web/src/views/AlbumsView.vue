<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { listAlbums, listPhotos, type Album, type Photo } from '@/api/content';
import { isAbortError } from '@/api/http';
import AppIcon from '@/components/AppIcon.vue';
import PhotoLightbox, { type LightboxPhoto } from '@/components/PhotoLightbox.vue';
import StatePanel from '@/components/StatePanel.vue';
import { useI18n } from '@/i18n';
import { safeMediaUrl } from '@/lib/content';
import { describeApiError } from '@/lib/errors';

type Phase = 'loading' | 'ready' | 'error';
type PhotosPhase = Phase | 'idle';

const ALBUM_PAGE_SIZE = 100;
const PHOTO_PAGE_SIZE = 24;

const { t } = useI18n();
const route = useRoute();
const router = useRouter();

const albumsPhase = ref<Phase>('loading');
const albumsError = ref('');
const albums = ref<Album[]>([]);
const albumsTotal = ref(0);

const photosPhase = ref<PhotosPhase>('idle');
const photosError = ref('');
const photos = ref<Photo[]>([]);
const photosPage = ref(1);
const photosTotal = ref(0);
const loadingMorePhotos = ref(false);
const photosLoadMoreError = ref('');
const brokenCovers = ref<Record<string, boolean>>({});
const brokenPhotos = ref<Record<string, boolean>>({});
const lightboxIndex = ref<number | null>(null);
const albumNotFound = ref(false);

let albumsToken = 0;
let albumsController: AbortController | null = null;
let photosToken = 0;
let photosController: AbortController | null = null;
let photosMoreController: AbortController | null = null;

const albumParam = computed(() => {
  const value = route.query['album'];
  return typeof value === 'string' && value.length > 0 ? value : '';
});

const selectedAlbum = computed<Album | null>(() => {
  if (!albumParam.value) return null;
  return albums.value.find((album) => album.id === albumParam.value) ?? null;
});

const albumCards = computed(() =>
  albums.value.map((album) => ({
    ...album,
    coverUrl: brokenCovers.value[album.id] ? '' : safeMediaUrl(album.cover),
  })),
);

const photoCards = computed(() =>
  photos.value.map((photo, index) => ({
    id: photo.id,
    src: safeMediaUrl(photo.image),
    broken: Boolean(brokenPhotos.value[photo.id]),
    caption: photo.caption,
    width: photo.width,
    height: photo.height,
    alt: t('albums.photoAlt', { album: selectedAlbum.value?.title ?? '', index: index + 1 }),
    openLabel: t('albums.photoOpen', { index: index + 1 }),
  })),
);

const lightboxPhotos = computed<LightboxPhoto[]>(
  () =>
    photos.value.map((photo, index) => ({
      key: photo.id,
      src: safeMediaUrl(photo.image),
      alt: t('albums.photoAlt', { album: selectedAlbum.value?.title ?? '', index: index + 1 }),
      caption: photo.caption,
    })),
);

function openPhoto(photoId: string): void {
  const index = lightboxPhotos.value.findIndex((item) => item.key === photoId);
  if (index < 0) return;
  lightboxIndex.value = index;
}

function closeLightbox(): void {
  lightboxIndex.value = null;
}

function setLightboxIndex(value: number): void {
  lightboxIndex.value = value;
}

function onCoverError(id: string): void {
  brokenCovers.value = { ...brokenCovers.value, [id]: true };
}

function onPhotoError(id: string): void {
  brokenPhotos.value = { ...brokenPhotos.value, [id]: true };
}

async function loadAlbums(): Promise<void> {
  const current = ++albumsToken;
  albumsController?.abort();
  const next = new AbortController();
  albumsController = next;
  albumsPhase.value = 'loading';
  albumsError.value = '';
  try {
    const result = await listAlbums(
      { page: 1, size: ALBUM_PAGE_SIZE },
      { signal: next.signal },
    );
    if (current !== albumsToken || next.signal.aborted) return;
    albums.value = result.items;
    albumsTotal.value = result.total;
    albumsPhase.value = 'ready';
  } catch (error) {
    if (current !== albumsToken || isAbortError(error)) return;
    albumsError.value = describeApiError(error, t);
    albumsPhase.value = 'error';
  }
}

async function loadPhotos(albumId: string): Promise<void> {
  const current = ++photosToken;
  photosController?.abort();
  photosMoreController?.abort();
  const next = new AbortController();
  photosController = next;
  photosPhase.value = 'loading';
  photosError.value = '';
  photosLoadMoreError.value = '';
  loadingMorePhotos.value = false;
  brokenPhotos.value = {};
  lightboxIndex.value = null;
  try {
    const result = await listPhotos(
      { albumId, page: 1, size: PHOTO_PAGE_SIZE },
      { signal: next.signal },
    );
    if (current !== photosToken || next.signal.aborted) return;
    photos.value = result.items;
    photosPage.value = result.page;
    photosTotal.value = result.total;
    photosPhase.value = 'ready';
  } catch (error) {
    if (current !== photosToken || isAbortError(error)) return;
    photosError.value = describeApiError(error, t);
    photosPhase.value = 'error';
  }
}

async function loadMorePhotos(): Promise<void> {
  const album = selectedAlbum.value;
  if (!album || loadingMorePhotos.value || photos.value.length >= photosTotal.value) return;
  loadingMorePhotos.value = true;
  photosLoadMoreError.value = '';
  photosMoreController?.abort();
  const next = new AbortController();
  photosMoreController = next;
  const current = photosToken;
  try {
    const result = await listPhotos(
      { albumId: album.id, page: photosPage.value + 1, size: PHOTO_PAGE_SIZE },
      { signal: next.signal },
    );
    if (next.signal.aborted || current !== photosToken) return;
    const known = new Set(photos.value.map((photo) => photo.id));
    photos.value = [...photos.value, ...result.items.filter((photo) => !known.has(photo.id))];
    photosPage.value = result.page;
    photosTotal.value = result.total;
  } catch (error) {
    if (isAbortError(error)) return;
    photosLoadMoreError.value = describeApiError(error, t);
  } finally {
    if (!next.signal.aborted) loadingMorePhotos.value = false;
  }
}

function selectAlbum(album: Album | null): void {
  const query = { ...route.query };
  if (album) query['album'] = album.id;
  else delete query['album'];
  void router.push({ name: 'albums', query });
}

// React to album selection once the album list is ready.
watch(
  [albumsPhase, albumParam, albums],
  () => {
    if (albumsPhase.value !== 'ready') return;
    if (!albumParam.value) {
      albumNotFound.value = false;
      photosToken += 1;
      photosController?.abort();
      photosMoreController?.abort();
      photosPhase.value = 'idle';
      photos.value = [];
      photosTotal.value = 0;
      lightboxIndex.value = null;
      return;
    }
    if (!selectedAlbum.value) {
      albumNotFound.value = true;
      photosToken += 1;
      photosController?.abort();
      photosMoreController?.abort();
      photosPhase.value = 'idle';
      photos.value = [];
      photosTotal.value = 0;
      lightboxIndex.value = null;
      return;
    }
    albumNotFound.value = false;
    void loadPhotos(selectedAlbum.value.id);
  },
  { immediate: true },
);

const hasMorePhotos = computed(() => photos.value.length < photosTotal.value);

onMounted(() => {
  void loadAlbums();
});

onBeforeUnmount(() => {
  albumsToken += 1;
  albumsController?.abort();
  photosToken += 1;
  photosController?.abort();
  photosMoreController?.abort();
});
</script>

<template>
  <div class="page-shell albums-view">
    <header class="page-head albums-head">
      <p class="section-eyebrow">{{ t('nav.albums') }}</p>
      <h1 class="page-title">{{ t('albums.title') }}</h1>
      <p class="page-lead">{{ t('albums.lead') }}</p>
      <p v-if="albumsPhase === 'ready' && albums.length > 0" class="results-count albums-count" role="status">
        {{ t('albums.count', { count: albumsTotal }) }}
      </p>
    </header>

    <template v-if="albumsPhase === 'loading'">
      <p class="sr-only" role="status">{{ t('albums.loading') }}</p>
      <div class="albums-grid" aria-hidden="true">
        <div v-for="index in 3" :key="index" class="albums-skeleton skeleton-card">
          <div class="skeleton albums-cover-skeleton"></div>
          <div class="skeleton skeleton-line skeleton-line--lg"></div>
          <div class="skeleton skeleton-line skeleton-line--md"></div>
        </div>
      </div>
    </template>

    <StatePanel
      v-else-if="albumsPhase === 'error'"
      tone="error"
      icon="alert-circle"
      :title="t('albums.error.title')"
      :description="albumsError"
      :retry-label="t('common.retry')"
      @retry="loadAlbums"
    />

    <StatePanel
      v-else-if="albums.length === 0"
      tone="empty"
      icon="image"
      :title="t('albums.empty.title')"
      :description="t('albums.empty.description')"
    />

    <template v-else>
      <!-- Album picker: doubles as the category filter on every album view. -->
      <nav class="albums-picker" :aria-label="t('albums.pickerLegend')">
        <button
          type="button"
          class="albums-chip"
          :class="{ 'is-active': !selectedAlbum && !albumNotFound }"
          :aria-pressed="!selectedAlbum && !albumNotFound"
          @click="selectAlbum(null)"
        >
          <AppIcon name="image" :size="16" />
          <span>{{ t('albums.all') }}</span>
        </button>
        <button
          v-for="album in albumCards"
          :key="album.id"
          type="button"
          class="albums-chip"
          :class="{ 'is-active': selectedAlbum?.id === album.id }"
          :aria-pressed="selectedAlbum?.id === album.id"
          @click="selectAlbum(album)"
        >
          <span>{{ album.title }}</span>
        </button>
      </nav>

      <!-- Album grid -->
      <section v-if="!selectedAlbum && !albumNotFound" aria-labelledby="albums-grid-heading">
        <h2 id="albums-grid-heading" class="sr-only">{{ t('albums.title') }}</h2>
        <ul class="albums-grid">
          <li v-for="album in albumCards" :key="album.id" v-reveal>
            <button
              type="button"
              class="albums-card albums-card--button"
              :aria-label="t('albums.openAria', { name: album.title })"
              @click="selectAlbum(album)"
            >
              <span class="albums-cover-wrap">
                <img
                  v-if="album.coverUrl"
                  class="albums-cover"
                  :src="album.coverUrl"
                  alt=""
                  loading="lazy"
                  decoding="async"
                  @error="onCoverError(album.id)"
                />
                <span v-else class="albums-cover albums-cover--fallback" aria-hidden="true">
                  <AppIcon name="image" :size="36" />
                </span>
              </span>
              <span class="albums-card-body">
                <span class="albums-card-title">{{ album.title }}</span>
                <span class="albums-card-description">
                  {{ album.description || t('albums.noDescription') }}
                </span>
              </span>
              <span class="albums-card-more" aria-hidden="true">
                <AppIcon name="arrow-right" :size="18" />
              </span>
            </button>
          </li>
        </ul>
      </section>

      <!-- Unknown album deep link -->
      <StatePanel
        v-else-if="albumNotFound"
        tone="empty"
        icon="image"
        :title="t('albums.empty.title')"
        :description="t('albums.empty.description')"
      >
        <button type="button" class="btn btn-secondary btn-compact" @click="selectAlbum(null)">
          <AppIcon name="arrow-left" :size="16" />
          <span>{{ t('albums.backToAlbums') }}</span>
        </button>
      </StatePanel>

      <!-- Selected album photos -->
      <section v-else-if="selectedAlbum" class="albums-detail" :aria-busy="photosPhase === 'loading'">
        <header class="albums-detail-head">
          <button type="button" class="btn btn-quiet btn-compact albums-back" @click="selectAlbum(null)">
            <AppIcon name="arrow-left" :size="16" />
            <span>{{ t('albums.backToAlbums') }}</span>
          </button>
          <div class="albums-detail-copy">
            <h2 class="albums-detail-title">{{ selectedAlbum.title }}</h2>
            <p v-if="selectedAlbum.description" class="albums-detail-description">
              {{ selectedAlbum.description }}
            </p>
          </div>
        </header>

        <template v-if="photosPhase === 'loading'">
          <p class="sr-only" role="status">{{ t('albums.photosLoading') }}</p>
          <div class="albums-photos" aria-hidden="true">
            <div v-for="index in 6" :key="index" class="albums-photo-skeleton skeleton"></div>
          </div>
        </template>

        <StatePanel
          v-else-if="photosPhase === 'error'"
          tone="error"
          icon="alert-circle"
          :title="t('albums.photosError.title')"
          :description="photosError"
          :retry-label="t('common.retry')"
          @retry="loadPhotos(selectedAlbum.id)"
        />

        <StatePanel
          v-else-if="photos.length === 0"
          tone="empty"
          icon="image"
          :title="t('albums.photosEmpty.title')"
          :description="t('albums.photosEmpty.description')"
        />

        <template v-else>
          <ul class="albums-photos">
            <li v-for="photo in photoCards" :key="photo.id" v-reveal class="albums-photo-item">
              <button
                v-if="!photo.broken && photo.src"
                type="button"
                class="albums-photo-button"
                :aria-label="photo.openLabel"
                @click="openPhoto(photo.id)"
              >
                <img
                  class="albums-photo"
                  :src="photo.src"
                  :alt="photo.alt"
                  :width="photo.width ?? undefined"
                  :height="photo.height ?? undefined"
                  loading="lazy"
                  decoding="async"
                  @error="onPhotoError(photo.id)"
                />
                <span v-if="photo.caption" class="albums-photo-caption">{{ photo.caption }}</span>
              </button>
              <div v-else class="albums-photo-fallback">
                <AppIcon name="alert-circle" :size="20" />
                <span>{{ t('albums.photoLoadError') }}</span>
                <span v-if="photo.caption" class="albums-photo-caption">{{ photo.caption }}</span>
              </div>
            </li>
          </ul>

          <div v-if="hasMorePhotos" class="albums-more">
            <p v-if="photosLoadMoreError" class="albums-more-error" role="alert">
              <AppIcon name="alert-circle" :size="16" />
              <span>{{ photosLoadMoreError }}</span>
            </p>
            <button
              type="button"
              class="btn btn-secondary"
              :disabled="loadingMorePhotos"
              @click="loadMorePhotos"
            >
              <AppIcon name="refresh" :size="16" />
              <span>
                {{ loadingMorePhotos ? t('common.loading') : photosLoadMoreError ? t('common.retry') : t('moments.pagination.loadMore') }}
              </span>
            </button>
          </div>
        </template>
      </section>
    </template>

    <PhotoLightbox
      v-if="lightboxIndex !== null && lightboxPhotos.length > 0"
      :photos="lightboxPhotos"
      :index="Math.min(lightboxIndex, lightboxPhotos.length - 1)"
      :album-title="selectedAlbum?.title ?? ''"
      @close="closeLightbox"
      @update:index="setLightboxIndex"
    />
  </div>
</template>
