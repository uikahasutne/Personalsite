<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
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
import { setDetailTitle } from '@/lib/page-meta';
import type { TocItem } from '@/types/markdown';
import { useSettingsStore } from '@/stores/settings';

type Phase = 'loading' | 'ready' | 'not-found' | 'error';

const { t, locale } = useI18n();
const route = useRoute();
const router = useRouter();
const settingsStore = useSettingsStore();
const brandName = computed(() => settingsStore.settings?.name ?? t('brand.name'));

const phase = ref<Phase>('loading');
const detail = ref<Detail | null>(null);
const errorMessage = ref('');
const toc = ref<TocItem[]>([]);
const activeTocId = ref('');
const progress = ref(0);
const contentRef = ref<HTMLElement | null>(null);
const mobileTocRef = ref<HTMLDetailsElement | null>(null);
const copyrightYear = new Date().getFullYear();

let loadToken = 0;
let loadController: AbortController | null = null;
let viewController: AbortController | null = null;
let scrollFrame = 0;

const slug = computed(() => (typeof route.params['slug'] === 'string' ? route.params['slug'] : ''));

// Absolute original-article address for the copyright block: current origin,
// canonical article route, with any query string or hash removed.
const originalUrl = computed(() => {
  const current = detail.value;
  if (!current) return '';
  const resolved = router.resolve({
    name: 'article-detail',
    params: { slug: current.slug },
  });
  const origin = typeof window === 'undefined' ? '' : window.location.origin;
  if (!origin) return resolved.href;
  const url = new URL(resolved.href, origin);
  url.search = '';
  url.hash = '';
  return url.href;
});

type CopyState = 'idle' | 'copied' | 'failed';
const copyrightCopyState = ref<CopyState>('idle');
let copyrightCopyTimer: ReturnType<typeof setTimeout> | null = null;

const copyrightCopyLabel = computed(() => {
  if (copyrightCopyState.value === 'copied') return t('article.copyright.copied');
  if (copyrightCopyState.value === 'failed') return t('article.copyright.copyFailed');
  return t('article.copyright.copy');
});

const copyrightCopyStatus = computed(() => {
  if (copyrightCopyState.value === 'copied') return t('article.copyright.copied');
  if (copyrightCopyState.value === 'failed') return t('article.copyright.copyFailed');
  return '';
});

function fallbackCopyText(text: string): boolean {
  if (typeof document === 'undefined' || !document.body) return false;
  const textarea = document.createElement('textarea');
  textarea.value = text;
  textarea.setAttribute('readonly', '');
  textarea.setAttribute('aria-hidden', 'true');
  textarea.style.position = 'fixed';
  textarea.style.top = '-1000px';
  textarea.style.left = '-1000px';
  textarea.style.opacity = '0';
  document.body.appendChild(textarea);
  let ok: boolean;
  try {
    textarea.select();
    textarea.setSelectionRange(0, text.length);
    ok = typeof document.execCommand === 'function' && document.execCommand('copy');
  } catch {
    ok = false;
  }
  textarea.remove();
  return ok;
}

async function copyTextToClipboard(text: string): Promise<boolean> {
  try {
    if (navigator.clipboard && typeof navigator.clipboard.writeText === 'function') {
      await navigator.clipboard.writeText(text);
      return true;
    }
  } catch {
    // Permission or insecure-context failure: try the legacy path below.
  }
  try {
    return fallbackCopyText(text);
  } catch {
    return false;
  }
}

async function copyOriginalUrl(): Promise<void> {
  const url = originalUrl.value;
  if (!url) return;
  const ok = await copyTextToClipboard(url);
  copyrightCopyState.value = ok ? 'copied' : 'failed';
  if (copyrightCopyTimer !== null) clearTimeout(copyrightCopyTimer);
  copyrightCopyTimer = setTimeout(() => {
    copyrightCopyTimer = null;
    copyrightCopyState.value = 'idle';
  }, 2500);
}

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

watch(
  detail,
  (value) => {
    setDetailTitle(value ? value.title : null);
  },
  { immediate: true },
);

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

function anchorTarget(hash: string): HTMLElement | null {
  if (!hash || hash === '#') return null;
  const encoded = hash.startsWith('#') ? hash.slice(1) : hash;
  let id: string;
  try {
    id = decodeURIComponent(encoded);
  } catch {
    id = encoded;
  }
  if (!id) return null;
  return document.getElementById(id);
}

function scrollAnchorIntoView(target: HTMLElement): void {
  const margin = Number.parseFloat(window.getComputedStyle(target).scrollMarginTop) || 0;
  const top = target.getBoundingClientRect().top + window.scrollY - margin;
  window.scrollTo({
    top: Math.max(0, top),
    left: 0,
    behavior: 'instant',
  });
}

let anchorFrame = 0;
let anchorTimer: ReturnType<typeof setTimeout> | null = null;
let anchorObserver: ResizeObserver | null = null;
let anchorAbort: AbortController | null = null;
let anchorUntil = 0;

function stopAnchorRestore(): void {
  if (anchorFrame !== 0) {
    window.cancelAnimationFrame(anchorFrame);
    anchorFrame = 0;
  }
  if (anchorTimer !== null) {
    clearTimeout(anchorTimer);
    anchorTimer = null;
  }
  if (anchorObserver) {
    anchorObserver.disconnect();
    anchorObserver = null;
  }
  if (anchorAbort) {
    anchorAbort.abort();
    anchorAbort = null;
  }
  anchorUntil = 0;
}

function repositionAnchor(hash: string): boolean {
  if (phase.value !== 'ready' || slug.value === '' || route.hash !== hash) return false;
  const target = anchorTarget(hash);
  if (!target) return false;
  scrollAnchorIntoView(target);
  recomputeScrollState();
  return true;
}

function watchAnchorSettle(hash: string, durationMs: number): void {
  stopAnchorRestore();
  const slugAtStart = slug.value;
  anchorUntil = performance.now() + durationMs;
  const schedule = (): void => {
    if (anchorFrame !== 0) return;
    anchorFrame = window.requestAnimationFrame(() => {
      anchorFrame = 0;
      if (slug.value !== slugAtStart || route.hash !== hash) {
        stopAnchorRestore();
        return;
      }
      repositionAnchor(hash);
      if (performance.now() >= anchorUntil) stopAnchorRestore();
    });
  };

  const content = contentRef.value;
  if (typeof ResizeObserver !== 'undefined' && content) {
    anchorObserver = new ResizeObserver(schedule);
    anchorObserver.observe(content);
  }

  // Any explicit user interaction ends the automatic re-alignment window.
  const controller = new AbortController();
  anchorAbort = controller;
  const cancel = (): void => stopAnchorRestore();
  window.addEventListener('pointerdown', cancel, { passive: true, signal: controller.signal });
  window.addEventListener('wheel', cancel, { passive: true, signal: controller.signal });
  window.addEventListener('touchstart', cancel, { passive: true, signal: controller.signal });
  window.addEventListener('keydown', cancel, { signal: controller.signal });

  anchorTimer = setTimeout(() => {
    anchorTimer = null;
    stopAnchorRestore();
  }, durationMs);
  schedule();
}

function restoreRouteAnchor(durationMs = 6000): void {
  const hash = route.hash;
  if (!hash || hash === '#') return;
  if (!repositionAnchor(hash)) return;
  watchAnchorSettle(hash, durationMs);
}

function onTocSelect(item: TocItem): void {
  const details = mobileTocRef.value;
  const wasOpen = Boolean(details?.open);
  if (details && details.open) details.open = false;
  if (!wasOpen) return;
  void nextTick(() => {
    if (phase.value !== 'ready') return;
    const target = document.getElementById(item.id);
    if (!target) return;
    // Re-align after the collapsed <details> returns space to the page.
    scrollAnchorIntoView(target);
    recomputeScrollState();
    if (!target.hasAttribute('tabindex')) target.setAttribute('tabindex', '-1');
    target.focus({ preventScroll: true });
  });
}

async function load(slugValue: string): Promise<void> {
  const token = ++loadToken;
  loadController?.abort();
  viewController?.abort();
  loadController = new AbortController();
  viewController = new AbortController();

  stopAnchorRestore();
  if (mobileTocRef.value) mobileTocRef.value.open = false;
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
    if (token !== loadToken) return;
    restoreRouteAnchor();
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
  void nextTick(() => {
    if (phase.value !== 'ready') return;
    restoreRouteAnchor();
    recomputeScrollState();
  });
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

watch(
  () => route.hash,
  (hash, previous) => {
    if (hash === previous) return;
    if (phase.value !== 'ready') return;
    if (!hash || hash === '#') {
      stopAnchorRestore();
      recomputeScrollState();
      return;
    }
    void nextTick(() => {
      if (phase.value !== 'ready') return;
      restoreRouteAnchor(4000);
    });
  },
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
  stopAnchorRestore();
  if (copyrightCopyTimer !== null) {
    clearTimeout(copyrightCopyTimer);
    copyrightCopyTimer = null;
  }
  window.removeEventListener('scroll', onScroll);
  window.removeEventListener('resize', onScroll);
  if (scrollFrame !== 0) {
    window.cancelAnimationFrame(scrollFrame);
    scrollFrame = 0;
  }
  setDetailTitle(null);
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
      <!-- Teleport out of .site-main's stacking context so the fixed bar paints above the sticky header. -->
      <Teleport to="body">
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
      </Teleport>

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

          <details ref="mobileTocRef" class="article-toc-mobile glass-surface">
            <summary class="article-toc-mobile-summary">
              <AppIcon name="list" :size="18" />
              <span>{{ t('article.toc') }}</span>
              <AppIcon name="chevron-down" :size="16" />
            </summary>
            <ArticleToc :items="toc" :active-id="activeTocId" @select="onTocSelect" />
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
                {{ t('article.copyright', { year: copyrightYear, brand: brandName }) }}
              </p>
              <p class="article-copyright-source">
                <span class="article-copyright-source-label">
                  {{ t('article.copyright.sourceLabel') }}
                </span>
                <a
                  :href="originalUrl"
                  class="article-copyright-link"
                  :aria-label="t('article.copyright.sourceAria', { url: originalUrl })"
                  data-copyright-link
                >{{ originalUrl }}</a>
              </p>
              <div class="article-copyright-actions">
                <button
                  type="button"
                  class="btn btn-quiet btn-compact article-copyright-copy"
                  data-copyright-copy
                  @click="copyOriginalUrl"
                >
                  {{ copyrightCopyLabel }}
                </button>
                <span class="sr-only" role="status" aria-live="polite">
                  {{ copyrightCopyStatus }}
                </span>
              </div>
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
