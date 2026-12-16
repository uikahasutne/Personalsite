<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { getAlbum, listAlbums, listPhotos, type Album, type Photo } from '@/api/content';
import { ApiError, isAbortError } from '@/api/http';
import AppIcon from '@/components/AppIcon.vue';
import PhotoLightbox, { type LightboxPhoto } from '@/components/PhotoLightbox.vue';
import StatePanel from '@/components/StatePanel.vue';
import { useI18n } from '@/i18n';
import { COLLECTIONS_PAGE_SIZE, safeMediaUrl } from '@/lib/content';
import { describeApiError } from '@/lib/errors';
import { usePagedList } from '@/lib/pagination';

const ALBUM_PAGE_SIZE = COLLECTIONS_PAGE_SIZE;
const PHOTO_PAGE_SIZE = COLLECTIONS_PAGE_SIZE;

const { t } = useI18n();
const route = useRoute();
const router = useRouter();

const brokenCovers = ref<Record<string, boolean>>({});
const brokenPhotos = ref<Record<string, boolean>>({});
const lightboxIndex = ref<number | null>(null);
const albumNotFound = ref(false);

const albumParam = computed(() => {
  const value = route.query['album'];
  return typeof value === 'string' && value.length > 0 ? value : '';
});

const albumList = usePagedList<Album>({
  pageSize: ALBUM_PAGE_SIZE,
  fetchPage: (page, size, signal) => listAlbums({ page, size }, { signal }),
  getId: (album) => album.id,
  describeError: (error) => describeApiError(error, t),
});
const {
  phase: albumsPhase,
  errorMessage: albumsError,
  items: albums,
  total: albumsTotal,
  hasMore: hasMoreAlbums,
  loadingMore: loadingMoreAlbums,
  loadMoreError: albumsLoadMoreError,
} = albumList;

// Deep-link resolution beyond the loaded album pages: GET /albums/{id}
// (public detail). 404 means unpublished/missing; other failures are retryable.
const detailAlbum = ref<Album | null>(null);
const detailPhase = ref<'idle' | 'loading' | 'error'>('idle');
const detailError = ref('');

const selectedAlbum = computed<Album | null>(() => {
  if (!albumParam.value) return null;
  return (
    albums.value.find((album) => album.id === albumParam.value) ??
    (detailAlbum.value && detailAlbum.value.id === albumParam.value ? detailAlbum.value : null)
  );
});

// Album whose photos are currently loaded or loading.
const activeAlbumId = ref('');
const activeAlbum = computed<Album | null>(() => {
  if (!activeAlbumId.value) return null;
  if (selectedAlbum.value && selectedAlbum.value.id === activeAlbumId.value) return selectedAlbum.value;
  if (detailAlbum.value && detailAlbum.value.id === activeAlbumId.value) return detailAlbum.value;
  return albums.value.find((album) => album.id === activeAlbumId.value) ?? null;
});

const photoList = usePagedList<Photo>({
  pageSize: PHOTO_PAGE_SIZE,
  fetchPage: (page, size, signal) =>
    listPhotos({ albumId: activeAlbumId.value, page, size }, { signal }),
  getId: (photo) => photo.id,
  describeError: (error) => describeApiError(error, t),
});
const {
  phase: photosPhase,
  errorMessage: photosError,
  items: photos,
  hasMore: hasMorePhotos,
  loadingMore: loadingMorePhotos,
  loadMoreError: photosLoadMoreError,
} = photoList;

const albumCards = computed(() => {
  const list = albums.value.map((album) => ({
    ...album,
    coverUrl: brokenCovers.value[album.id] ? '' : safeMediaUrl(album.cover),
  }));
  // A deep-linked album that sits on a not-yet-loaded page still gets a picker
  // chip so the current selection is visible and can be returned to.
  const selected = selectedAlbum.value;
  if (selected && !list.some((album) => album.id === selected.id)) {
    list.push({ ...selected, coverUrl: brokenCovers.value[selected.id] ? '' : safeMediaUrl(selected.cover) });
  }
  return list;
});

const photoCards = computed(() =>
  photos.value.map((photo, index) => ({
    id: photo.id,
    src: safeMediaUrl(photo.image),
    broken: Boolean(brokenPhotos.value[photo.id]),
    caption: photo.caption,
    width: photo.width,
    height: photo.height,
    alt: t('albums.photoAlt', { album: activeAlbum.value?.title ?? selectedAlbum.value?.title ?? '', index: index + 1 }),
    openLabel: t('albums.photoOpen', { index: index + 1 }),
  })),
);

const lightboxPhotos = computed<LightboxPhoto[]>(() =>
  photos.value.map((photo, index) => ({
    key: photo.id,
    src: safeMediaUrl(photo.image),
    alt: t('albums.photoAlt', { album: activeAlbum.value?.title ?? selectedAlbum.value?.title ?? '', index: index + 1 }),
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

function selectAlbum(album: Album | null): void {
  const query = { ...route.query };
  if (album) query['album'] = album.id;
  else delete query['album'];
  void router.push({ name: 'albums', query });
}

function retryLoadMoreAlbums(): void {
  albumList.clearLoadMoreError();
  void albumList.loadMore();
}

function retryLoadMorePhotos(): void {
  photoList.clearLoadMoreError();
  void photoList.loadMore();
}

function clearActivePhotos(): void {
  lightboxIndex.value = null;
  brokenPhotos.value = {};
  if (activeAlbumId.value) {
    activeAlbumId.value = '';
    photoList.dispose();
  }
}

let detailToken = 0;
let detailController: AbortController | null = null;

async function resolveAlbumDetail(id: string): Promise<void> {
  const current = ++detailToken;
  detailController?.abort();
  const controller = new AbortController();
  detailController = controller;
  detailPhase.value = 'loading';
  detailError.value = '';
  try {
    const album = await getAlbum(id, { signal: controller.signal });
    if (current !== detailToken || controller.signal.aborted) return;
    detailAlbum.value = album;
    if (albumParam.value === id) {
      detailPhase.value = 'idle';
      if (activeAlbumId.value !== album.id) {
        activeAlbumId.value = album.id;
        brokenPhotos.value = {};
        lightboxIndex.value = null;
        void photoList.reload();
      }
    }
  } catch (error) {
    if (current !== detailToken || isAbortError(error)) return;
    if (error instanceof ApiError && error.reason === 'http' && error.status === 404) {
      detailAlbum.value = null;
      detailPhase.value = 'idle';
      albumNotFound.value = true;
      clearActivePhotos();
      return;
    }
    detailPhase.value = 'error';
    detailError.value = describeApiError(error, t);
  }
}

function retryDetail(): void {
  if (albumParam.value) void resolveAlbumDetail(albumParam.value);
}

// Keep the selected album and its photos in sync with the route query.
// Albums found in the already-loaded pages open instantly; an id that is not in
// the loaded pages is resolved through the public detail endpoint (and only
// falls back to sequential page loading if the detail route is unavailable).
watch(
  [albumsPhase, albumParam],
  () => {
    if (albumsPhase.value !== 'ready') return;
    const target = albumParam.value;
    detailToken += 1;
    detailController?.abort();
    if (!target) {
      albumNotFound.value = false;
      detailAlbum.value = null;
      detailPhase.value = 'idle';
      clearActivePhotos();
      return;
    }
    albumNotFound.value = false;
    detailPhase.value = 'idle';
    if (detailAlbum.value && detailAlbum.value.id !== target) detailAlbum.value = null;
    const found = albums.value.find((album) => album.id === target);
    if (found) {
      if (activeAlbumId.value !== found.id) {
        activeAlbumId.value = found.id;
        brokenPhotos.value = {};
        lightboxIndex.value = null;
        void photoList.reload();
      }
      return;
    }
    clearActivePhotos();
    detailPhase.value = 'loading';
    albumNotFound.value = false;
    void resolveAlbumDetail(target);
  },
  { immediate: true },
);

onMounted(() => {
  void albumList.reload();
});

onBeforeUnmount(() => {
  detailToken += 1;
  detailController?.abort();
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
      @retry="albumList.reload"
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
          :class="{ 'is-active': !albumParam }"
          :aria-pressed="!albumParam"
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
      <section v-if="!albumParam && !albumNotFound" aria-labelledby="albums-grid-heading">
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

        <div v-if="hasMoreAlbums || albumsLoadMoreError" class="albums-more albums-more--grid">
          <p v-if="albumsLoadMoreError" class="albums-more-error" role="alert">
            <AppIcon name="alert-circle" :size="16" />
            <span>{{ albumsLoadMoreError }}</span>
          </p>
          <button
            v-if="hasMoreAlbums"
            type="button"
            class="btn btn-secondary"
            :disabled="loadingMoreAlbums"
            @click="retryLoadMoreAlbums"
          >
            <AppIcon name="refresh" :size="16" />
            <span>
              {{ loadingMoreAlbums ? t('common.loading') : albumsLoadMoreError ? t('common.retry') : t('albums.loadMore') }}
            </span>
          </button>
        </div>
      </section>

      <!-- Deep link still resolving or failed transiently -->
      <StatePanel
        v-else-if="albumParam && !selectedAlbum && detailPhase !== 'error' && !albumNotFound"
        tone="info"
        icon="image"
        :title="t('albums.photosLoading')"
      />

      <StatePanel
        v-else-if="detailPhase === 'error'"
        tone="error"
        icon="alert-circle"
        :title="t('albums.retryTitle')"
        :description="detailError"
        :retry-label="t('common.retry')"
        @retry="retryDetail"
      >
        <button type="button" class="btn btn-secondary btn-compact" @click="selectAlbum(null)">
          <AppIcon name="arrow-left" :size="16" />
          <span>{{ t('albums.backToAlbums') }}</span>
        </button>
      </StatePanel>

      <!-- Unknown album deep link -->
      <StatePanel
        v-else-if="albumNotFound"
        tone="empty"
        icon="image"
        :title="t('albums.notFound.title')"
        :description="t('albums.notFound.description')"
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
          @retry="photoList.reload"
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

          <div v-if="hasMorePhotos || photosLoadMoreError" class="albums-more">
            <p v-if="photosLoadMoreError" class="albums-more-error" role="alert">
              <AppIcon name="alert-circle" :size="16" />
              <span>{{ photosLoadMoreError }}</span>
            </p>
            <button
              v-if="hasMorePhotos"
              type="button"
              class="btn btn-secondary"
              :disabled="loadingMorePhotos"
              @click="retryLoadMorePhotos"
            >
              <AppIcon name="refresh" :size="16" />
              <span>
                {{ loadingMorePhotos ? t('common.loading') : photosLoadMoreError ? t('common.retry') : t('albums.loadMorePhotos') }}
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
