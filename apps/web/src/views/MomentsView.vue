<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue';
import { MOMENT_MAX_IMAGES, listMoments, type Moment } from '@/api/content';
import { isAbortError } from '@/api/http';
import AppIcon from '@/components/AppIcon.vue';
import StatePanel from '@/components/StatePanel.vue';
import { useI18n } from '@/i18n';
import { formatProfileDate, safeMediaUrl } from '@/lib/content';
import { describeApiError } from '@/lib/errors';

type Phase = 'loading' | 'ready' | 'error';

const PAGE_SIZE = 10;

const { t, locale } = useI18n();
const phase = ref<Phase>('loading');
const errorMessage = ref('');
const items = ref<Moment[]>([]);
const page = ref(1);
const total = ref(0);
const loadingMore = ref(false);
const loadMoreError = ref('');

let token = 0;
let controller: AbortController | null = null;
let moreController: AbortController | null = null;

const hasMore = computed(() => items.value.length < total.value);

const timelineItems = computed(() =>
  items.value.map((moment) => ({
    id: moment.id,
    text: moment.text,
    publishedAt: moment.publishedAt ?? moment.createdAt,
    images: moment.images
      .slice(0, MOMENT_MAX_IMAGES)
      .map((url) => safeMediaUrl(url))
      .filter((url) => url.length > 0),
  })),
);

async function load(): Promise<void> {
  const current = ++token;
  controller?.abort();
  moreController?.abort();
  const next = new AbortController();
  controller = next;
  phase.value = 'loading';
  errorMessage.value = '';
  loadMoreError.value = '';
  loadingMore.value = false;
  try {
    const result = await listMoments({ page: 1, size: PAGE_SIZE }, { signal: next.signal });
    if (current !== token || next.signal.aborted) return;
    items.value = result.items;
    page.value = result.page;
    total.value = result.total;
    phase.value = 'ready';
  } catch (error) {
    if (current !== token || isAbortError(error)) return;
    errorMessage.value = describeApiError(error, t);
    phase.value = 'error';
  }
}

async function loadMore(): Promise<void> {
  if (loadingMore.value || !hasMore.value) return;
  loadingMore.value = true;
  loadMoreError.value = '';
  moreController?.abort();
  const next = new AbortController();
  moreController = next;
  try {
    const result = await listMoments({ page: page.value + 1, size: PAGE_SIZE }, { signal: next.signal });
    if (next.signal.aborted) return;
    const known = new Set(items.value.map((item) => item.id));
    items.value = [...items.value, ...result.items.filter((item) => !known.has(item.id))];
    page.value = result.page;
    total.value = result.total;
  } catch (error) {
    if (isAbortError(error)) return;
    loadMoreError.value = describeApiError(error, t);
  } finally {
    if (!next.signal.aborted) loadingMore.value = false;
  }
}

function imageAlt(index: number, totalImages: number): string {
  return t('moments.imagesAlt', { index: index + 1, total: totalImages });
}

onMounted(() => {
  void load();
});

onBeforeUnmount(() => {
  token += 1;
  controller?.abort();
  moreController?.abort();
});
</script>

<template>
  <div class="page-shell moments-view">
    <div class="moments-atmosphere" aria-hidden="true">
      <span class="moments-glow moments-glow--one"></span>
      <span class="moments-glow moments-glow--two"></span>
      <span class="moments-stars"></span>
    </div>

    <header class="page-head moments-head">
      <p class="section-eyebrow">{{ t('nav.moments') }}</p>
      <h1 class="page-title">{{ t('moments.title') }}</h1>
      <p class="page-lead">{{ t('moments.lead') }}</p>
      <p v-if="phase === 'ready'" class="results-count moments-count" role="status">
        {{ t('moments.count', { count: total }) }}
      </p>
    </header>

    <section
      class="moments-timeline"
      :aria-label="t('moments.timelineAria')"
      :aria-busy="phase === 'loading'"
    >
      <template v-if="phase === 'loading'">
        <p class="sr-only" role="status">{{ t('moments.loading') }}</p>
        <div v-for="index in 3" :key="index" class="moments-item" aria-hidden="true">
          <span class="moments-dot"></span>
          <div class="moments-card skeleton-card">
            <div class="skeleton skeleton-line skeleton-line--sm"></div>
            <div class="skeleton skeleton-line"></div>
            <div class="skeleton skeleton-line skeleton-line--md"></div>
          </div>
        </div>
      </template>

      <StatePanel
        v-else-if="phase === 'error'"
        tone="error"
        icon="alert-circle"
        :title="t('moments.error.title')"
        :description="errorMessage"
        :retry-label="t('common.retry')"
        @retry="load"
      />

      <StatePanel
        v-else-if="timelineItems.length === 0"
        tone="empty"
        icon="message"
        :title="t('moments.empty.title')"
        :description="t('moments.empty.description')"
      />

      <template v-else>
        <ol class="moments-list">
          <li
            v-for="(moment, index) in timelineItems"
            :key="moment.id"
            v-reveal
            class="moments-item"
          >
            <span class="moments-dot" aria-hidden="true"></span>
            <article class="moments-card">
              <time
                v-if="moment.publishedAt"
                class="moments-time"
                :datetime="moment.publishedAt"
              >
                <AppIcon name="clock" :size="15" />
                <span>{{ formatProfileDate(moment.publishedAt, locale) }}</span>
              </time>
              <p v-if="moment.text" class="moments-text">{{ moment.text }}</p>
              <div
                v-if="moment.images.length > 0"
                class="moments-gallery"
                :class="`moments-gallery--${Math.min(moment.images.length, 4)}`"
              >
                <figure
                  v-for="(image, imageIndex) in moment.images"
                  :key="`${moment.id}-${imageIndex}`"
                  class="moments-figure"
                >
                  <img
                    class="moments-image"
                    :src="image"
                    :alt="imageAlt(imageIndex, moment.images.length)"
                    loading="lazy"
                    decoding="async"
                  />
                </figure>
              </div>
              <span class="sr-only">{{ t('moments.count', { count: total }) }}·{{ index + 1 }}</span>
            </article>
          </li>
        </ol>

        <div class="moments-more">
          <p v-if="loadMoreError" class="moments-more-error" role="alert">
            <AppIcon name="alert-circle" :size="16" />
            <span>{{ loadMoreError }}</span>
          </p>
          <button
            v-if="hasMore"
            type="button"
            class="btn btn-secondary"
            :disabled="loadingMore"
            @click="loadMore"
          >
            <AppIcon name="refresh" :size="16" />
            <span>
              {{ loadingMore ? t('common.loading') : loadMoreError ? t('common.retry') : t('moments.pagination.loadMore') }}
            </span>
          </button>
        </div>
      </template>
    </section>
  </div>
</template>
