<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import { getArticle, recordArticleView, type Detail } from '@/api/articles';
import { ApiError, isAbortError } from '@/api/http';
import AppIcon from '@/components/AppIcon.vue';
import { MarkdownReader } from '@blog/markdown';
import ArticleCard from '@/components/ArticleCard.vue';
import ArticleToc from '@/components/ArticleToc.vue';
import StatePanel from '@/components/StatePanel.vue';
import { useI18n } from '@/i18n';
import {
  estimateReadingMinutes,
  formatArticleDate,
  shanghaiDateKey,
} from '@/lib/articles';
import { describeApiError } from '@/lib/errors';
import type { TocItem } from '@/types/markdown';

type Phase = 'loading' | 'ready' | 'not-found' | 'error';

const { t, locale } = useI18n();
const route = useRoute();

const phase = ref<Phase>('loading');
const detail = ref<Detail | null>(null);
const errorMessage = ref('');
const toc = ref<TocItem[]>([]);
const activeTocId = ref('');
const progress = ref(0);
const contentRef = ref<HTMLElement | null>(null);
const copyrightYear = new Date().getFullYear();

let loadToken = 0;
let loadController: AbortController | null = null;
let viewController: AbortController | null = null;
let scrollFrame = 0;

const slug = computed(() => (typeof route.params['slug'] === 'string' ? route.params['slug'] : ''));

const publishedLabel = computed(() => {
  const current = detail.value;
  return current ? formatArticleDate(current.publishedAt, locale.value) : '';
});

const updatedLabel = computed(() => {
  const current = detail.value;
  if (!current || !current.publishedAt || !current.updatedAt) return '';
  if (shanghaiDateKey(current.updatedAt) === shanghaiDateKey(current.publishedAt)) return '';
  return formatArticleDate(current.updatedAt, locale.value);
});

const readingMinutes = computed(() =>
  detail.value ? estimateReadingMinutes(detail.value.markdown) : 1,
);

watch(detail, (value) => {
  if (value) {
    document.title = `${value.title} · ${t('brand.name')}`;
  }
});

async function trackView(slugValue: string, token: number): Promise<void> {
  try {
    const response = await recordArticleView(slugValue, {
      signal: viewController?.signal,
    });
    if (token !== loadToken || !detail.value) return;
    detail.value = { ...detail.value, viewCount: response.viewCount };
  } catch {
    // View counting happens once per successful detail load and never blocks reading.
  }
}

async function load(slugValue: string): Promise<void> {
  const token = ++loadToken;
  loadController?.abort();
  viewController?.abort();
  loadController = new AbortController();
  viewController = new AbortController();

  phase.value = 'loading';
  detail.value = null;
  errorMessage.value = '';
  toc.value = [];
  activeTocId.value = '';
  progress.value = 0;

  if (!slugValue) {
    phase.value = 'not-found';
    return;
  }

  try {
    const result = await getArticle(slugValue, { signal: loadController.signal });
    if (token !== loadToken) return;
    detail.value = result;
    phase.value = 'ready';
    void trackView(slugValue, token);
    await nextTick();
    recomputeScrollState();
  } catch (error) {
    if (token !== loadToken || isAbortError(error)) return;
    if (error instanceof ApiError && error.status === 404) {
      phase.value = 'not-found';
      return;
    }
    errorMessage.value = describeApiError(error, t);
    phase.value = 'error';
  }
}

function onToc(items: TocItem[]): void {
  toc.value = items;
  void nextTick(() => recomputeScrollState());
}

function recomputeScrollState(): void {
  const element = contentRef.value;
  if (!element || phase.value !== 'ready') {
    progress.value = 0;
    activeTocId.value = '';
    return;
  }

  const rect = element.getBoundingClientRect();
  const top = rect.top + window.scrollY;
  const bottom = top + rect.height;
  const viewport = window.innerHeight;
  const start = top - viewport * 0.25;
  const end = bottom - viewport * 0.75;
  const span = Math.max(1, end - start);
  const ratio = (window.scrollY - start) / span;
  progress.value = Math.round(Math.min(1, Math.max(0, ratio)) * 100);

  let active = '';
  for (const item of toc.value) {
    const heading = document.getElementById(item.id);
    if (!heading) continue;
    if (heading.getBoundingClientRect().top <= 140) active = item.id;
  }
  activeTocId.value = active;
}

function onScroll(): void {
  if (scrollFrame !== 0) return;
  scrollFrame = window.requestAnimationFrame(() => {
    scrollFrame = 0;
    recomputeScrollState();
  });
}

watch(
  slug,
  (value) => {
    void load(value);
  },
  { immediate: true },
);

onMounted(() => {
  window.addEventListener('scroll', onScroll, { passive: true });
  window.addEventListener('resize', onScroll, { passive: true });
  recomputeScrollState();
});

onBeforeUnmount(() => {
  loadToken += 1;
  loadController?.abort();
  viewController?.abort();
  window.removeEventListener('scroll', onScroll);
  window.removeEventListener('resize', onScroll);
  if (scrollFrame !== 0) {
    window.cancelAnimationFrame(scrollFrame);
    scrollFrame = 0;
  }
});
</script>

<template>
  <div class="page-shell page-shell--reading article-view">
    <template v-if="phase === 'loading'">
      <div class="article-loading" aria-busy="true">
        <p class="sr-only" role="status">{{ t('article.loading') }}</p>
        <div class="skeleton skeleton-line skeleton-line--sm"></div>
        <div class="skeleton skeleton-line skeleton-line--xl"></div>
        <div class="skeleton skeleton-line skeleton-line--md"></div>
        <div class="glass-surface article-loading-body" aria-hidden="true">
          <div class="skeleton skeleton-line"></div>
          <div class="skeleton skeleton-line"></div>
          <div class="skeleton skeleton-line skeleton-line--md"></div>
          <div class="skeleton skeleton-line"></div>
        </div>
      </div>
    </template>

    <StatePanel
      v-else-if="phase === 'not-found'"
      class="article-state"
      tone="error"
      icon="alert-circle"
      :title="t('article.notFound.title')"
      :description="t('article.notFound.description')"
    >
      <RouterLink :to="{ name: 'articles' }" class="btn btn-primary btn-compact">
        <AppIcon name="arrow-left" :size="16" />
        <span>{{ t('article.notFound.browse') }}</span>
      </RouterLink>
      <RouterLink :to="{ name: 'home' }" class="btn btn-secondary btn-compact">
        {{ t('common.backHome') }}
      </RouterLink>
    </StatePanel>

    <StatePanel
      v-else-if="phase === 'error' || !detail"
      class="article-state"
      tone="error"
      icon="alert-circle"
      :title="t('article.error.title')"
      :description="errorMessage"
      :retry-label="t('common.retry')"
      @retry="load(slug)"
    />

    <template v-else>
      <div
        class="reading-progress"
        role="progressbar"
        :aria-label="t('article.progress.ariaLabel')"
        aria-valuemin="0"
        aria-valuemax="100"
        :aria-valuenow="progress"
      >
        <span class="reading-progress-bar" :style="{ transform: `scaleX(${progress / 100})` }"></span>
      </div>

      <article class="article-layout" aria-labelledby="article-title">
        <div class="article-main">
          <RouterLink :to="{ name: 'articles' }" class="article-back">
            <AppIcon name="arrow-left" :size="16" />
            <span>{{ t('article.backToList') }}</span>
          </RouterLink>

          <header class="article-header">
            <p v-if="detail.category" class="article-category">
              <RouterLink
                :to="{ name: 'articles', query: { categoryId: detail.category.id } }"
                class="category-chip"
              >
                {{ detail.category.name }}
              </RouterLink>
            </p>

            <h1 id="article-title" class="article-title">{{ detail.title }}</h1>

            <div class="article-meta">
              <span v-if="publishedLabel" class="meta-item">
                <AppIcon name="calendar" :size="16" />
                <time v-if="detail.publishedAt" :datetime="detail.publishedAt">
                  {{ t('article.published', { date: publishedLabel }) }}
                </time>
              </span>
              <span v-if="updatedLabel" class="meta-item">
                <AppIcon name="refresh" :size="16" />
                <span>{{ t('article.updatedAt', { date: updatedLabel }) }}</span>
              </span>
              <span class="meta-item">
                <AppIcon name="clock" :size="16" />
                <span>{{ t('article.readingTime', { minutes: readingMinutes }) }}</span>
              </span>
              <span class="meta-item">
                <AppIcon name="eye" :size="16" />
                <span>{{ t('article.views', { count: detail.viewCount }) }}</span>
              </span>
            </div>

            <ul v-if="detail.tags.length" class="tag-row article-tags">
              <li v-for="tag in detail.tags" :key="tag.id">
                <RouterLink
                  :to="{ name: 'articles', query: { tagId: tag.id } }"
                  class="tag-chip"
                >
                  #{{ tag.name }}
                </RouterLink>
              </li>
            </ul>

            <p v-if="detail.excerpt" class="article-excerpt">{{ detail.excerpt }}</p>
          </header>

          <details class="article-toc-mobile glass-surface">
            <summary class="article-toc-mobile-summary">
              <AppIcon name="list" :size="18" />
              <span>{{ t('article.toc') }}</span>
              <AppIcon name="chevron-down" :size="16" />
            </summary>
            <ArticleToc :items="toc" :active-id="activeTocId" />
          </details>

          <div ref="contentRef" class="article-content">
            <MarkdownReader :source="detail.markdown" :locale="locale" @toc="onToc" />
          </div>

          <footer class="article-footer">
            <div class="glass-surface article-copyright">
              <p class="article-copyright-title">
                <AppIcon name="book-open" :size="18" />
                <span>{{ t('article.copyright.title') }}</span>
              </p>
              <p class="article-copyright-text">
                {{ t('article.copyright', { year: copyrightYear, brand: t('brand.name') }) }}
              </p>
            </div>
          </footer>

          <nav
            v-if="detail.previous || detail.next"
            class="article-pager"
            :aria-label="t('article.pager.ariaLabel')"
          >
            <RouterLink
              v-if="detail.previous"
              :to="{ name: 'article-detail', params: { slug: detail.previous.slug } }"
              class="pager-link pager-link--prev"
            >
              <span class="pager-label">
                <AppIcon name="arrow-left" :size="16" />
                <span>{{ t('article.pager.previous') }}</span>
              </span>
              <span class="pager-title">{{ detail.previous.title }}</span>
            </RouterLink>
            <RouterLink
              v-if="detail.next"
              :to="{ name: 'article-detail', params: { slug: detail.next.slug } }"
              class="pager-link pager-link--next"
            >
              <span class="pager-label">
                <span>{{ t('article.pager.next') }}</span>
                <AppIcon name="arrow-right" :size="16" />
              </span>
              <span class="pager-title">{{ detail.next.title }}</span>
            </RouterLink>
          </nav>

          <section
            v-if="detail.related.length > 0"
            class="article-related"
            aria-labelledby="related-heading"
          >
            <header class="section-head">
              <div>
                <h2 id="related-heading" class="section-title section-title--sm">
                  {{ t('article.related.title') }}
                </h2>
              </div>
            </header>
            <div class="related-grid">
              <ArticleCard
                v-for="item in detail.related"
                :key="item.id"
                :article="item"
                variant="related"
              />
            </div>
          </section>
        </div>

        <aside class="article-aside">
          <div class="article-aside-inner glass-surface">
            <ArticleToc :items="toc" :active-id="activeTocId" />
          </div>
        </aside>
      </article>
    </template>
  </div>
</template>
