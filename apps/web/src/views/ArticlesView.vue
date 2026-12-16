<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import {
  listArchives,
  listArticles,
  listCategories,
  listTags,
  type ArchiveMonth,
  type CountedTerm,
  type Summary,
} from '@/api/articles';
import { isAbortError } from '@/api/http';
import AppIcon from '@/components/AppIcon.vue';
import ArticleCard from '@/components/ArticleCard.vue';
import StatePanel from '@/components/StatePanel.vue';
import { useI18n } from '@/i18n';
import {
  ARTICLES_PAGE_SIZE,
  MAX_SEARCH_LENGTH,
  buildListRouteQuery,
  hasActiveListFilters,
  isSameRouteQuery,
  monthLabel,
  parseListQuery,
  type ArticleListQuery,
  type ListFilterKey,
} from '@/lib/articles';
import { describeApiError } from '@/lib/errors';

type Phase = 'loading' | 'ready' | 'error';
type SelectFilterKey = 'categoryId' | 'tagId' | 'month';

interface ActiveFilter {
  key: ListFilterKey;
  label: string;
}

interface PaginationEntry {
  key: string;
  page: number | null;
}

const { t, locale } = useI18n();
const route = useRoute();
const router = useRouter();

const listPhase = ref<Phase>('loading');
const listError = ref('');
const items = ref<Summary[]>([]);
const pageInfo = ref({ page: 1, size: ARTICLES_PAGE_SIZE, total: 0 });

const categories = ref<CountedTerm[]>([]);
const tags = ref<CountedTerm[]>([]);
const archives = ref<ArchiveMonth[]>([]);
const taxonomyError = ref('');

const state = computed<ArticleListQuery>(() => parseListQuery(route.query));
const searchInput = ref(state.value.q);

let listToken = 0;
let listController: AbortController | null = null;
let taxonomyController: AbortController | null = null;

watch(
  () => state.value.q,
  (q) => {
    searchInput.value = q;
  },
);

async function loadList(query: ArticleListQuery): Promise<void> {
  const token = ++listToken;
  listController?.abort();
  const controller = new AbortController();
  listController = controller;
  listPhase.value = 'loading';
  listError.value = '';
  try {
    const result = await listArticles(
      {
        page: query.page,
        size: ARTICLES_PAGE_SIZE,
        q: query.q || undefined,
        categoryId: query.categoryId || undefined,
        tagId: query.tagId || undefined,
        month: query.month || undefined,
      },
      { signal: controller.signal },
    );
    if (token !== listToken) return;
    items.value = result.items;
    pageInfo.value = { page: result.page, size: result.size, total: result.total };
    listPhase.value = 'ready';
  } catch (error) {
    if (token !== listToken || isAbortError(error)) return;
    listError.value = describeApiError(error, t);
    listPhase.value = 'error';
  }
}

watch(
  () => route.query,
  () => {
    void loadList(parseListQuery(route.query));
  },
  { immediate: true },
);

async function loadTaxonomies(): Promise<void> {
  taxonomyController?.abort();
  const controller = new AbortController();
  taxonomyController = controller;
  taxonomyError.value = '';
  try {
    const [categoryList, tagList, archiveList] = await Promise.all([
      listCategories({ signal: controller.signal }),
      listTags({ signal: controller.signal }),
      listArchives({ signal: controller.signal }),
    ]);
    if (controller.signal.aborted) return;
    categories.value = categoryList;
    tags.value = tagList;
    archives.value = archiveList;
  } catch (error) {
    if (controller.signal.aborted || isAbortError(error)) return;
    taxonomyError.value = describeApiError(error, t);
  }
}

onMounted(() => {
  void loadTaxonomies();
});

onBeforeUnmount(() => {
  listToken += 1;
  listController?.abort();
  taxonomyController?.abort();
});

function applyQuery(patch: Partial<ArticleListQuery>): void {
  const next: ArticleListQuery = { ...state.value, ...patch };
  const nextQuery = buildListRouteQuery(next);
  const currentQuery = buildListRouteQuery(state.value);
  if (isSameRouteQuery(nextQuery, currentQuery)) return;
  void router.push({ name: 'articles', query: nextQuery });
}

function submitSearch(): void {
  const q = searchInput.value.trim().slice(0, MAX_SEARCH_LENGTH);
  searchInput.value = q;
  applyQuery({ q, page: 1 });
}

function clearSearch(): void {
  searchInput.value = '';
  applyQuery({ q: '', page: 1 });
}

function onFilterSelect(key: SelectFilterKey, event: Event): void {
  const value = event.target instanceof HTMLSelectElement ? event.target.value : '';
  const patch: Partial<ArticleListQuery> = { page: 1 };
  patch[key] = value;
  applyQuery(patch);
}

function clearFilters(): void {
  searchInput.value = '';
  if (Object.keys(buildListRouteQuery(state.value)).length === 0) {
    void loadList(state.value);
    return;
  }
  void router.push({ name: 'articles' });
}

function removeFilter(key: ListFilterKey): void {
  const patch: Partial<ArticleListQuery> = { page: 1 };
  patch[key] = '';
  if (key === 'q') searchInput.value = '';
  applyQuery(patch);
}

function categoryName(id: string): string {
  return (
    categories.value.find((item) => item.id === id)?.name ??
    t('articles.filter.unknownCategory', { id })
  );
}

function tagName(id: string): string {
  return (
    tags.value.find((item) => item.id === id)?.name ??
    t('articles.filter.unknownTag', { id })
  );
}

const categoryKnown = computed(
  () => state.value.categoryId !== '' && categories.value.some((item) => item.id === state.value.categoryId),
);
const tagKnown = computed(
  () => state.value.tagId !== '' && tags.value.some((item) => item.id === state.value.tagId),
);
const monthKnown = computed(
  () => state.value.month !== '' && archives.value.some((item) => item.month === state.value.month),
);

const activeFilters = computed<ActiveFilter[]>(() => {
  const current = state.value;
  const filters: ActiveFilter[] = [];
  if (current.q) {
    filters.push({ key: 'q', label: t('articles.filter.searchChip', { value: current.q }) });
  }
  if (current.categoryId) {
    filters.push({
      key: 'categoryId',
      label: t('articles.filter.categoryChip', { value: categoryName(current.categoryId) }),
    });
  }
  if (current.tagId) {
    filters.push({
      key: 'tagId',
      label: t('articles.filter.tagChip', { value: tagName(current.tagId) }),
    });
  }
  if (current.month) {
    filters.push({
      key: 'month',
      label: t('articles.filter.monthChip', { value: monthLabel(current.month, locale.value) }),
    });
  }
  return filters;
});

const hasFilters = computed(() => hasActiveListFilters(state.value));
const totalPages = computed(() =>
  Math.max(1, Math.ceil(pageInfo.value.total / Math.max(1, pageInfo.value.size))),
);
const outOfRange = computed(
  () =>
    listPhase.value === 'ready' &&
    items.value.length === 0 &&
    pageInfo.value.total > 0 &&
    state.value.page > totalPages.value,
);

const paginationItems = computed<PaginationEntry[]>(() => {
  const total = totalPages.value;
  const current = Math.min(Math.max(state.value.page, 1), total);
  const entries: PaginationEntry[] = [];

  if (total <= 7) {
    for (let page = 1; page <= total; page += 1) {
      entries.push({ key: `page-${page}`, page });
    }
    return entries;
  }

  const pages = new Set<number>([1, total, current]);
  if (current > 1) pages.add(current - 1);
  if (current < total) pages.add(current + 1);
  if (current <= 3) {
    pages.add(2);
    pages.add(3);
    pages.add(4);
  }
  if (current >= total - 2) {
    pages.add(total - 1);
    pages.add(total - 2);
    pages.add(total - 3);
  }

  const sorted = [...pages].filter((page) => page >= 1 && page <= total).sort((a, b) => a - b);
  let previous = 0;
  for (const page of sorted) {
    if (previous > 0) {
      if (page - previous === 2) {
        entries.push({ key: `page-${previous + 1}`, page: previous + 1 });
      } else if (page - previous > 2) {
        entries.push({ key: `gap-${previous}`, page: null });
      }
    }
    entries.push({ key: `page-${page}`, page });
    previous = page;
  }
  return entries;
});

function pageLink(page: number): { name: 'articles'; query: Record<string, string> } {
  return {
    name: 'articles',
    query: buildListRouteQuery({ ...state.value, page }),
  };
}
</script>

<template>
  <div class="page-shell articles-view">
    <header class="page-head">
      <p class="section-eyebrow">{{ t('nav.articles') }}</p>
      <h1 class="page-title">{{ t('articles.title') }}</h1>
      <p class="page-lead">{{ t('articles.lead') }}</p>
    </header>

    <section class="articles-toolbar glass-surface" :aria-label="t('articles.toolbarLabel')">
      <form class="search-form" role="search" @submit.prevent="submitSearch">
        <div class="search-field">
          <AppIcon name="search" :size="18" class="search-field-icon" />
          <label for="articles-search" class="sr-only">{{ t('articles.search.label') }}</label>
          <input
            id="articles-search"
            v-model="searchInput"
            type="search"
            class="search-input"
            :placeholder="t('articles.search.placeholder')"
            :maxlength="MAX_SEARCH_LENGTH"
            autocomplete="off"
            enterkeyhint="search"
          />
          <button
            v-if="searchInput"
            type="button"
            class="search-clear"
            :aria-label="t('articles.search.clear')"
            @click="clearSearch"
          >
            <AppIcon name="close" :size="16" />
          </button>
        </div>
        <button type="submit" class="btn btn-primary btn-compact search-submit">
          <AppIcon name="search" :size="16" />
          <span>{{ t('articles.search.submit') }}</span>
        </button>
      </form>

      <div class="filter-grid">
        <label class="filter-field">
          <span class="filter-label">{{ t('articles.filter.category') }}</span>
          <select
            class="filter-select"
            :value="state.categoryId"
            @change="onFilterSelect('categoryId', $event)"
          >
            <option value="">{{ t('articles.filter.allCategories') }}</option>
            <option
              v-if="state.categoryId && !categoryKnown"
              :value="state.categoryId"
            >
              {{ t('articles.filter.unknownCategory', { id: state.categoryId }) }}
            </option>
            <option v-for="item in categories" :key="item.id" :value="item.id">
              {{ item.name }} ({{ item.articleCount }})
            </option>
          </select>
        </label>

        <label class="filter-field">
          <span class="filter-label">{{ t('articles.filter.tag') }}</span>
          <select
            class="filter-select"
            :value="state.tagId"
            @change="onFilterSelect('tagId', $event)"
          >
            <option value="">{{ t('articles.filter.allTags') }}</option>
            <option v-if="state.tagId && !tagKnown" :value="state.tagId">
              {{ t('articles.filter.unknownTag', { id: state.tagId }) }}
            </option>
            <option v-for="item in tags" :key="item.id" :value="item.id">
              {{ item.name }} ({{ item.articleCount }})
            </option>
          </select>
        </label>

        <label class="filter-field">
          <span class="filter-label">{{ t('articles.filter.month') }}</span>
          <select
            class="filter-select"
            :value="state.month"
            @change="onFilterSelect('month', $event)"
          >
            <option value="">{{ t('articles.filter.allMonths') }}</option>
            <option v-if="state.month && !monthKnown" :value="state.month">
              {{ monthLabel(state.month, locale) }}
            </option>
            <option v-for="item in archives" :key="item.month" :value="item.month">
              {{ monthLabel(item.month, locale) }} ({{ item.articleCount }})
            </option>
          </select>
        </label>
      </div>

      <p v-if="taxonomyError" class="toolbar-notice" role="status">
        <AppIcon name="alert-circle" :size="16" />
        <span>{{ t('articles.filter.taxonomyError') }}</span>
        <button type="button" class="link-button" @click="loadTaxonomies">
          {{ t('common.retry') }}
        </button>
      </p>

      <div v-if="activeFilters.length > 0" class="active-filters">
        <span class="active-filters-label">{{ t('articles.filter.activeLabel') }}</span>
        <ul class="active-filter-list">
          <li v-for="filter in activeFilters" :key="filter.key" class="active-filter-chip">
            <span>{{ filter.label }}</span>
            <button
              type="button"
              class="active-filter-remove"
              :aria-label="t('articles.filter.remove', { label: filter.label })"
              @click="removeFilter(filter.key)"
            >
              <AppIcon name="close" :size="14" />
            </button>
          </li>
        </ul>
        <button type="button" class="link-button" @click="clearFilters">
          {{ t('articles.filter.clearAll') }}
        </button>
      </div>
    </section>

    <section class="articles-results" aria-labelledby="articles-list-heading" :aria-busy="listPhase === 'loading'">
      <div class="results-head">
        <h2 id="articles-list-heading" class="results-title">{{ t('articles.list.heading') }}</h2>
        <p v-if="listPhase === 'ready'" class="results-count" role="status">
          {{ t('articles.count', { count: pageInfo.total }) }}
        </p>
      </div>

      <template v-if="listPhase === 'loading'">
        <p class="sr-only" role="status">{{ t('articles.loading') }}</p>
        <div class="article-list" aria-hidden="true">
          <div v-for="index in 3" :key="index" class="glass-surface list-skeleton">
            <div class="skeleton skeleton-line skeleton-line--sm"></div>
            <div class="skeleton skeleton-line skeleton-line--lg"></div>
            <div class="skeleton skeleton-line"></div>
            <div class="skeleton skeleton-line skeleton-line--md"></div>
          </div>
        </div>
      </template>

      <StatePanel
        v-else-if="listPhase === 'error'"
        tone="error"
        icon="alert-circle"
        :title="t('articles.error.title')"
        :description="listError"
        :retry-label="t('common.retry')"
        @retry="loadList(state)"
      />

      <StatePanel
        v-else-if="outOfRange"
        tone="empty"
        icon="book-open"
        :title="t('articles.pagination.outOfRange.title')"
        :description="t('articles.pagination.outOfRange.description')"
      >
        <RouterLink :to="pageLink(1)" class="btn btn-secondary btn-compact">
          {{ t('articles.pagination.backToFirst') }}
        </RouterLink>
      </StatePanel>

      <StatePanel
        v-else-if="items.length === 0"
        tone="empty"
        icon="book-open"
        :title="hasFilters ? t('articles.emptyFiltered.title') : t('articles.empty.title')"
        :description="hasFilters ? t('articles.emptyFiltered.description') : t('articles.empty.description')"
      >
        <button v-if="hasFilters" type="button" class="btn btn-secondary btn-compact" @click="clearFilters">
          {{ t('articles.filter.clearAll') }}
        </button>
      </StatePanel>

      <template v-else>
        <div class="article-list">
          <ArticleCard v-for="article in items" :key="article.id" :article="article" variant="list" />
        </div>

        <nav
          v-if="totalPages > 1"
          class="pagination"
          :aria-label="t('articles.pagination.ariaLabel')"
        >
          <RouterLink
            v-if="pageInfo.page > 1"
            :to="pageLink(pageInfo.page - 1)"
            class="pagination-link pagination-step"
            rel="prev"
          >
            <AppIcon name="chevron-left" :size="16" />
            <span>{{ t('articles.pagination.prev') }}</span>
          </RouterLink>
          <span v-else class="pagination-link pagination-step is-disabled" aria-disabled="true">
            <AppIcon name="chevron-left" :size="16" />
            <span>{{ t('articles.pagination.prev') }}</span>
          </span>

          <ol class="pagination-pages">
            <li v-for="entry in paginationItems" :key="entry.key">
              <RouterLink
                v-if="entry.page !== null"
                :to="pageLink(entry.page)"
                class="pagination-page"
                :class="{ 'is-current': entry.page === state.page }"
                :aria-current="entry.page === state.page ? 'page' : undefined"
                :aria-label="t('articles.pagination.page', { page: entry.page })"
              >
                {{ entry.page }}
              </RouterLink>
              <span v-else class="pagination-gap" aria-hidden="true">…</span>
            </li>
          </ol>

          <RouterLink
            v-if="pageInfo.page < totalPages"
            :to="pageLink(pageInfo.page + 1)"
            class="pagination-link pagination-step"
            rel="next"
          >
            <span>{{ t('articles.pagination.next') }}</span>
            <AppIcon name="chevron-right" :size="16" />
          </RouterLink>
          <span v-else class="pagination-link pagination-step is-disabled" aria-disabled="true">
            <span>{{ t('articles.pagination.next') }}</span>
            <AppIcon name="chevron-right" :size="16" />
          </span>

          <p class="pagination-summary">
            {{ t('articles.pagination.summary', { page: pageInfo.page, pages: totalPages, total: pageInfo.total }) }}
          </p>
        </nav>
      </template>
    </section>
  </div>
</template>
