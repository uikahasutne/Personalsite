<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { listMusic, MUSIC_PAGE_SIZE, type MusicTrack } from '@/api/music';
import { isAbortError } from '@/api/http';
import MusicIcon from '@/components/music/MusicIcon.vue';
import StatePanel from '@/components/StatePanel.vue';
import MusicTrackCard from '@/components/music/MusicTrackCard.vue';
import { useMusicI18n } from '@/i18n/music';
import { describeApiError } from '@/lib/errors';
import { usePlayerStore } from '@/stores/player';
import { useSettingsStore } from '@/stores/settings';

type Phase = 'loading' | 'ready' | 'error';

const { t } = useMusicI18n();
const route = useRoute();
const router = useRouter();
const player = usePlayerStore();
const settingsStore = useSettingsStore();

const phase = ref<Phase>('loading');
const errorMessage = ref('');
const items = ref<MusicTrack[]>([]);
const pageInfo = ref({ page: 1, size: MUSIC_PAGE_SIZE, total: 0 });
let requestToken = 0;
let controller: AbortController | null = null;

function parsePage(raw: unknown): number {
  const value = Array.isArray(raw) ? raw[0] : raw;
  if (typeof value !== 'string' || !/^[1-9]\d{0,5}$/.test(value)) return 1;
  const parsed = Number(value);
  return Number.isSafeInteger(parsed) && parsed >= 1 ? parsed : 1;
}

const currentPage = computed(() => parsePage(route.query.page));
const totalPages = computed(() =>
  pageInfo.value.total > 0 ? Math.max(1, Math.ceil(pageInfo.value.total / MUSIC_PAGE_SIZE)) : 1,
);
const hasPagination = computed(() => pageInfo.value.total > MUSIC_PAGE_SIZE);
const canPrev = computed(() => currentPage.value > 1);
const canNext = computed(() => currentPage.value < totalPages.value);
const playerEnabled = computed(() => player.enabled);

async function load(page: number): Promise<void> {
  const token = ++requestToken;
  controller?.abort();
  const nextController = new AbortController();
  controller = nextController;
  phase.value = 'loading';
  errorMessage.value = '';
  try {
    const result = await listMusic({ page, size: MUSIC_PAGE_SIZE }, { signal: nextController.signal });
    if (token !== requestToken) return;
    items.value = result.items;
    pageInfo.value = { page: result.page, size: result.size, total: result.total };
    // Hand the listed page to the global player as the switchable playlist.
    player.setPlaylist(result.items);
    phase.value = 'ready';
  } catch (error) {
    if (token !== requestToken || isAbortError(error)) return;
    errorMessage.value = describeApiError(error, t);
    phase.value = 'error';
  }
}

watch(
  () => route.query.page,
  () => {
    // Ignore query changes the component itself caused while on another route.
    void load(currentPage.value);
  },
  { immediate: true },
);

watch(
  () => route.fullPath,
  (next, prev) => {
    // Re-entering the page after visiting another route picks up fresh data.
    if (prev.startsWith('/music') === next.startsWith('/music')) return;
    if (next === '/music' || next.startsWith('/music?')) {
      void load(currentPage.value);
    }
  },
);

onBeforeUnmount(() => {
  requestToken += 1;
  controller?.abort();
  // Leave playback untouched; only dataset-driven switching is disabled after leaving.
});

function navigateTo(page: number, replace = false): void {
  const target = page <= 1 ? {} : { page: String(page) };
  const location = { path: route.path, query: target };
  if (replace) void router.replace(location);
  else void router.push(location);
}

function goPrev(): void {
  if (!canPrev.value) return;
  navigateTo(currentPage.value - 1);
}

function goNext(): void {
  if (!canNext.value) return;
  navigateTo(currentPage.value + 1);
}

function isActive(track: MusicTrack): boolean {
  return player.currentTrack?.id === track.id;
}

function toggleTrack(track: MusicTrack): void {
  if (!player.enabled || !track.audioUrl) return;
  if (isActive(track)) {
    // Error state retries the current source; playing/loading pauses.
    player.togglePlay();
    return;
  }
  void player.playTrack(track);
}
</script>

<template>
  <div class="page-shell music-view">
    <header class="page-head music-head">
      <div class="music-head-copy">
        <p class="section-eyebrow">{{ t('music.eyebrow') }}</p>
        <h1 class="page-title">{{ t('music.title') }}</h1>
        <p class="page-lead">{{ t('music.lead') }}</p>
      </div>
      <div class="music-head-art" aria-hidden="true">
        <span class="music-head-disc"></span>
        <span class="music-head-note music-head-note--one">♪</span>
        <span class="music-head-note music-head-note--two">♫</span>
      </div>
    </header>

    <p v-if="settingsStore.loaded && !playerEnabled" class="music-disabled-notice" role="note">
      <MusicIcon name="volume-x" :size="18" />
      <span>{{ t('music.player.disabledNotice') }}</span>
    </p>

    <section :aria-label="t('music.list.ariaLabel')" :aria-busy="phase === 'loading'">
      <div class="music-results-head">
        <p v-if="phase === 'ready'" class="music-count" role="status">
          {{ t('music.count', { count: pageInfo.total }) }}
        </p>
      </div>

      <template v-if="phase === 'loading'">
        <p class="sr-only" role="status">{{ t('music.loading') }}</p>
        <div class="music-grid" aria-hidden="true">
          <div v-for="index in 4" :key="index" class="music-skeleton skeleton-card">
            <div class="music-skeleton-cover skeleton"></div>
            <div class="skeleton skeleton-line skeleton-line--md"></div>
            <div class="skeleton skeleton-line skeleton-line--sm"></div>
          </div>
        </div>
      </template>

      <StatePanel
        v-else-if="phase === 'error'"
        tone="error"
        icon="alert-circle"
        :title="t('music.error.title')"
        :description="errorMessage"
        :retry-label="t('common.retry')"
        @retry="load(currentPage)"
      />

      <StatePanel
        v-else-if="items.length === 0"
        tone="empty"
        icon="music"
        :title="t('music.empty.title')"
        :description="t('music.empty.description')"
      />

      <template v-else>
        <div class="music-grid">
          <MusicTrackCard
            v-for="track in items"
            :key="track.id"
            :track="track"
            :active="isActive(track)"
            :playing="isActive(track) && player.playback === 'playing'"
            :loading="isActive(track) && player.playback === 'loading'"
            :error="isActive(track) && player.playback === 'error'"
            :disabled="!playerEnabled"
            @toggle="toggleTrack(track)"
          />
        </div>

        <nav v-if="hasPagination" class="music-pagination" :aria-label="t('music.pagination.ariaLabel')">
          <button
            type="button"
            class="btn btn-secondary btn-compact"
            :disabled="!canPrev"
            @click="goPrev"
          >
            <MusicIcon name="chevron-left" :size="16" />
            <span>{{ t('music.pagination.prev') }}</span>
          </button>
          <p class="music-pagination-summary">
            {{ t('music.pagination.summary', { page: currentPage, pages: totalPages, total: pageInfo.total }) }}
          </p>
          <button
            type="button"
            class="btn btn-secondary btn-compact"
            :disabled="!canNext"
            @click="goNext"
          >
            <span>{{ t('music.pagination.next') }}</span>
            <MusicIcon name="chevron-right" :size="16" />
          </button>
        </nav>
      </template>
    </section>
  </div>
</template>

<style scoped>
.music-view {
  padding-bottom: 2rem;
}

.music-head {
  position: relative;
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 1.5rem;
  padding-bottom: 1.5rem;
  border-bottom: 1px solid color-mix(in srgb, var(--edge) 62%, transparent);
}

.music-head-copy {
  min-width: 0;
}

.music-head-art {
  position: relative;
  flex: none;
  width: 7.5rem;
  height: 5.5rem;
}

.music-head-disc {
  position: absolute;
  right: 0.5rem;
  bottom: -0.25rem;
  width: 5.25rem;
  height: 5.25rem;
  border-radius: 999px;
  background:
    radial-gradient(circle at center, var(--paper) 0 0.5rem, transparent 0.5625rem),
    radial-gradient(circle at center, color-mix(in srgb, var(--accent) 55%, var(--ink)) 0 1.1rem, transparent 1.1625rem),
    repeating-radial-gradient(
      circle at center,
      color-mix(in srgb, var(--accent) 60%, var(--paper)) 0 0.1875rem,
      color-mix(in srgb, var(--ink) 72%, var(--accent)) 0.1875rem 0.25rem
    );
  box-shadow: 0 10px 24px color-mix(in srgb, var(--ink) 18%, transparent);
}

:root[data-motion='on'] .music-head-disc {
  animation: music-disc-spin 18s linear infinite;
}

@keyframes music-disc-spin {
  to {
    transform: rotate(360deg);
  }
}

.music-head-note {
  position: absolute;
  color: var(--accent);
  font-family: var(--title);
  line-height: 1;
  text-shadow: 0 2px 10px color-mix(in srgb, var(--paper) 70%, transparent);
}

.music-head-note--one {
  top: 0.125rem;
  left: 0.75rem;
  font-size: 1.75rem;
}

.music-head-note--two {
  top: 1.5rem;
  left: 2.25rem;
  font-size: 1.25rem;
  color: color-mix(in srgb, var(--accent) 70%, var(--ink));
}

.music-disabled-notice {
  display: flex;
  align-items: flex-start;
  gap: 0.5rem;
  margin: 1rem 0 0;
  padding: 0.75rem 1rem;
  border: 1px solid color-mix(in srgb, var(--edge) 80%, transparent);
  border-radius: 0.875rem;
  background: color-mix(in srgb, var(--glass) 70%, transparent);
  color: var(--muted);
  font-size: 0.9375rem;
  line-height: 1.6;
}

.music-disabled-notice svg {
  flex: none;
  margin-top: 0.1875rem;
  color: var(--accent);
}

.music-results-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: 2rem;
  margin: 1rem 0 0.75rem;
}

.music-count {
  margin: 0;
  color: var(--muted);
  font-size: 0.9375rem;
}

.music-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 13.5rem), 1fr));
  gap: 1rem;
}

.music-skeleton {
  display: flex;
  flex-direction: column;
  gap: 0.625rem;
  padding-bottom: 1rem;
  overflow: hidden;
  border: 1px solid color-mix(in srgb, var(--edge) 70%, transparent);
  border-radius: 1.25rem;
  background: color-mix(in srgb, var(--glass) 70%, transparent);
}

.music-skeleton > .skeleton-line {
  margin: 0 1rem;
}

.music-skeleton-cover {
  aspect-ratio: 1 / 1;
  width: 100%;
}

.music-pagination {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  gap: 0.75rem 1rem;
  margin-top: 1.75rem;
}

.music-pagination-summary {
  margin: 0;
  color: var(--muted);
  font-size: 0.9375rem;
}

.music-pagination .btn:disabled {
  cursor: not-allowed;
  opacity: 0.5;
}

@media (max-width: 47.99rem) {
  .music-head-art {
    width: 4.5rem;
    height: 4.5rem;
  }

  .music-head-disc {
    width: 4rem;
    height: 4rem;
    right: 0.25rem;
  }

  .music-head-note--one {
    left: 0.25rem;
    font-size: 1.375rem;
  }

  .music-head-note--two {
    top: 1.5rem;
    left: 1.5rem;
    font-size: 1rem;
  }

  .music-grid {
    grid-template-columns: repeat(auto-fill, minmax(min(100%, 10rem), 1fr));
    gap: 0.75rem;
  }
}

@media (max-width: 23.5rem) {
  .music-head-art {
    display: none;
  }
}

@media (prefers-reduced-motion: reduce) {
  .music-head-disc {
    animation: none;
  }
}
</style>
