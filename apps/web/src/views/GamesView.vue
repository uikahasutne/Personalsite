<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import {
  GAME_STATUSES,
  listGames,
  type Game,
  type GamePlayStatus,
} from '@/api/content';
import AppIcon from '@/components/AppIcon.vue';
import StatePanel from '@/components/StatePanel.vue';
import { useI18n, type MessageKey } from '@/i18n';
import { COLLECTIONS_PAGE_SIZE, formatGameScore, formatHours, safeMediaUrl } from '@/lib/content';
import { describeApiError } from '@/lib/errors';
import { usePagedList } from '@/lib/pagination';

type StatusFilter = 'ALL' | GamePlayStatus;

const { t } = useI18n();
const statusFilter = ref<StatusFilter>('ALL');
const brokenCovers = ref<Record<string, boolean>>({});

const list = usePagedList<Game>({
  pageSize: COLLECTIONS_PAGE_SIZE,
  fetchPage: (page, size, signal) => listGames({ page, size }, { signal }),
  getId: (game) => game.id,
  describeError: (error) => describeApiError(error, t),
});
const { phase, errorMessage, items: games, total, hasMore, loadingMore, loadingAll, loadMoreError } = list;

const statusLabelKeys: Record<GamePlayStatus, MessageKey> = {
  WISHLIST: 'games.status.WISHLIST',
  PLAYING: 'games.status.PLAYING',
  COMPLETED: 'games.status.COMPLETED',
  PAUSED: 'games.status.PAUSED',
  DROPPED: 'games.status.DROPPED',
};

const filters = computed<{ value: StatusFilter; label: string }[]>(() => [
  { value: 'ALL', label: t('games.status.all') },
  ...GAME_STATUSES.map((status) => ({ value: status as StatusFilter, label: t(statusLabelKeys[status]) })),
]);

const cards = computed(() =>
  games.value.map((game) => ({
    ...game,
    coverUrl: brokenCovers.value[game.id] ? '' : safeMediaUrl(game.cover),
    statusLabel: t(statusLabelKeys[game.playStatus]),
    score: formatGameScore(game.rating),
    hoursLabel: formatHours(game.hours),
  })),
);

// A status filter covers every loaded page. When the loaded pages contain no
// match yet but more pages exist, the remaining pages are scanned one at a
// time instead of reporting an empty result early.
const matchingCards = computed(() =>
  statusFilter.value === 'ALL'
    ? cards.value
    : cards.value.filter((card) => card.playStatus === statusFilter.value),
);

const filterScanPending = computed(
  () => statusFilter.value !== 'ALL' && matchingCards.value.length === 0 && hasMore.value,
);

watch([statusFilter, hasMore, phase, loadMoreError], () => {
  if (filterScanPending.value) {
    if (!loadMoreError.value) void list.loadAll();
  } else if (loadingAll.value) {
    list.cancelLoadAll();
  }
});

onBeforeUnmount(() => {
  list.cancelLoadAll();
});

function onCoverError(id: string): void {
  brokenCovers.value = { ...brokenCovers.value, [id]: true };
}

function setFilter(value: StatusFilter): void {
  statusFilter.value = value;
}

function clearFilter(): void {
  statusFilter.value = 'ALL';
}

function retryLoadMore(): void {
  list.clearLoadMoreError();
  if (filterScanPending.value) void list.loadAll();
  else void list.loadMore();
}

onMounted(() => {
  void list.reload();
});
</script>

<template>
  <div class="page-shell games-view">
    <header class="games-hero">
      <div class="games-hero-copy">
        <p class="section-eyebrow">{{ t('nav.games') }}</p>
        <h1 class="page-title">{{ t('games.title') }}</h1>
        <p class="page-lead">{{ t('games.lead') }}</p>
      </div>
      <div class="games-hero-ornament" aria-hidden="true">
        <AppIcon name="gamepad" :size="72" />
      </div>
    </header>

    <section :aria-busy="phase === 'loading'">
      <div v-if="phase === 'ready' && games.length > 0" class="games-toolbar">
        <div class="games-filters" role="group" :aria-label="t('games.status.label')">
          <button
            v-for="filter in filters"
            :key="filter.value"
            type="button"
            class="games-filter"
            :class="{ 'is-active': statusFilter === filter.value }"
            :aria-pressed="statusFilter === filter.value"
            @click="setFilter(filter.value)"
          >
            {{ filter.label }}
          </button>
        </div>
        <p class="results-count" role="status">{{ t('games.count', { count: total }) }}</p>
      </div>

      <template v-if="phase === 'loading'">
        <p class="sr-only" role="status">{{ t('games.loading') }}</p>
        <div class="games-grid" aria-hidden="true">
          <div v-for="index in 6" :key="index" class="games-skeleton skeleton-card">
            <div class="skeleton games-cover-skeleton"></div>
            <div class="skeleton skeleton-line skeleton-line--lg"></div>
            <div class="skeleton skeleton-line"></div>
            <div class="skeleton skeleton-line skeleton-line--md"></div>
          </div>
        </div>
      </template>

      <StatePanel
        v-else-if="phase === 'error'"
        tone="error"
        icon="alert-circle"
        :title="t('games.error.title')"
        :description="errorMessage"
        :retry-label="t('common.retry')"
        @retry="list.reload"
      />

      <StatePanel
        v-else-if="cards.length === 0"
        tone="empty"
        icon="gamepad"
        :title="t('games.empty.title')"
        :description="t('games.empty.description')"
      />

      <div v-else-if="filterScanPending" class="games-scan">
        <p class="games-scan-status" role="status">
          <AppIcon name="refresh" :size="16" />
          <span>{{ t('games.filterScanning') }}</span>
        </p>
        <p v-if="loadMoreError" class="games-more-error" role="alert">
          <AppIcon name="alert-circle" :size="16" />
          <span>{{ loadMoreError }}</span>
        </p>
        <button
          v-if="loadMoreError"
          type="button"
          class="btn btn-secondary btn-compact"
          @click="retryLoadMore"
        >
          <AppIcon name="refresh" :size="16" />
          <span>{{ t('common.retry') }}</span>
        </button>
      </div>

      <StatePanel
        v-else-if="statusFilter !== 'ALL' && matchingCards.length === 0"
        tone="empty"
        icon="gamepad"
        :title="t('games.filteredEmpty.title')"
        :description="t('games.filteredEmpty.description')"
      >
        <button type="button" class="btn btn-secondary btn-compact" @click="clearFilter">
          {{ t('games.clearFilter') }}
        </button>
      </StatePanel>

      <template v-else>
        <ul class="games-grid">
          <li v-for="game in matchingCards" :key="game.id" v-reveal>
            <article class="games-card" :class="`games-card--${game.playStatus.toLowerCase()}`">
              <div class="games-cover-wrap">
                <img
                  v-if="game.coverUrl"
                  class="games-cover"
                  :src="game.coverUrl"
                  :alt="t('games.coverAlt', { title: game.title })"
                  loading="lazy"
                  decoding="async"
                  @error="onCoverError(game.id)"
                />
                <div v-else class="games-cover games-cover--fallback" aria-hidden="true">
                  <AppIcon name="gamepad" :size="40" />
                </div>
                <span class="games-status" :class="`games-status--${game.playStatus.toLowerCase()}`">
                  {{ game.statusLabel }}
                </span>
              </div>

              <div class="games-body">
                <div class="games-title-row">
                  <h2 class="games-title">{{ game.title }}</h2>
                  <p v-if="game.score" class="games-rating" :aria-label="t('games.rating', { score: game.score })">
                    <AppIcon name="star" :size="15" />
                    <span>{{ game.score }}</span>
                  </p>
                </div>

                <p class="games-meta">
                  <span v-if="!game.score" class="games-meta-item">{{ t('games.ratingUnrated') }}</span>
                  <span v-if="game.hoursLabel" class="games-meta-item">
                    <AppIcon name="clock" :size="15" />
                    <span>{{ t('games.hours', { hours: game.hoursLabel }) }}</span>
                  </span>
                </p>

                <p v-if="game.description" class="games-description">{{ game.description }}</p>

                <blockquote v-if="game.review" class="games-review">
                  <span class="games-review-label">{{ t('games.reviewTitle') }}</span>
                  <p>{{ game.review }}</p>
                </blockquote>

                <p v-if="game.steamAppId" class="games-steam">
                  {{ t('games.steamHint', { id: game.steamAppId }) }}
                </p>
              </div>
            </article>
          </li>
        </ul>

        <div v-if="hasMore || loadMoreError" class="games-more">
          <p v-if="loadMoreError" class="games-more-error" role="alert">
            <AppIcon name="alert-circle" :size="16" />
            <span>{{ loadMoreError }}</span>
          </p>
          <button
            v-if="hasMore"
            type="button"
            class="btn btn-secondary"
            :disabled="loadingMore || loadingAll"
            @click="retryLoadMore"
          >
            <AppIcon name="refresh" :size="16" />
            <span>
              {{ loadingMore || loadingAll ? t('common.loading') : loadMoreError ? t('common.retry') : t('games.loadMore') }}
            </span>
          </button>
        </div>
      </template>
    </section>
  </div>
</template>
