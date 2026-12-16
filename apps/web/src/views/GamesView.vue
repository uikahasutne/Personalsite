<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue';
import {
  GAME_STATUSES,
  listGames,
  type Game,
  type GamePlayStatus,
} from '@/api/content';
import { isAbortError } from '@/api/http';
import AppIcon from '@/components/AppIcon.vue';
import StatePanel from '@/components/StatePanel.vue';
import { useI18n, type MessageKey } from '@/i18n';
import { formatGameScore, formatHours, safeMediaUrl } from '@/lib/content';
import { describeApiError } from '@/lib/errors';

type Phase = 'loading' | 'ready' | 'error';
type StatusFilter = 'ALL' | GamePlayStatus;

const PAGE_SIZE = 24;

const { t } = useI18n();
const phase = ref<Phase>('loading');
const errorMessage = ref('');
const games = ref<Game[]>([]);
const total = ref(0);
const statusFilter = ref<StatusFilter>('ALL');
const brokenCovers = ref<Record<string, boolean>>({});

let token = 0;
let controller: AbortController | null = null;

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

const visibleCards = computed(() =>
  statusFilter.value === 'ALL'
    ? cards.value
    : cards.value.filter((card) => card.playStatus === statusFilter.value),
);

const filterAvailable = computed(() => statusFilter.value === 'ALL' || visibleCards.value.length > 0);

async function load(): Promise<void> {
  const current = ++token;
  controller?.abort();
  const next = new AbortController();
  controller = next;
  phase.value = 'loading';
  errorMessage.value = '';
  try {
    const result = await listGames({ page: 1, size: PAGE_SIZE }, { signal: next.signal });
    if (current !== token || next.signal.aborted) return;
    games.value = result.items;
    total.value = result.total;
    phase.value = 'ready';
  } catch (error) {
    if (current !== token || isAbortError(error)) return;
    errorMessage.value = describeApiError(error, t);
    phase.value = 'error';
  }
}

function onCoverError(id: string): void {
  brokenCovers.value = { ...brokenCovers.value, [id]: true };
}

function setFilter(value: StatusFilter): void {
  statusFilter.value = value;
}

function clearFilter(): void {
  statusFilter.value = 'ALL';
}

onMounted(() => {
  void load();
});

onBeforeUnmount(() => {
  token += 1;
  controller?.abort();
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
        @retry="load"
      />

      <StatePanel
        v-else-if="cards.length === 0"
        tone="empty"
        icon="gamepad"
        :title="t('games.empty.title')"
        :description="t('games.empty.description')"
      />

      <StatePanel
        v-else-if="!filterAvailable"
        tone="empty"
        icon="gamepad"
        :title="t('games.filteredEmpty.title')"
        :description="t('games.filteredEmpty.description')"
      >
        <button type="button" class="btn btn-secondary btn-compact" @click="clearFilter">
          {{ t('games.clearFilter') }}
        </button>
      </StatePanel>

      <ul v-else class="games-grid">
        <li v-for="game in visibleCards" :key="game.id" v-reveal>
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
    </section>
  </div>
</template>
