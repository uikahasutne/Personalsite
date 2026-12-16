import { computed, onBeforeUnmount, ref, type Ref } from 'vue';
import { isAbortError } from '@/api/http';
import type { Page } from '@/api/records';

export type PagedPhase = 'loading' | 'ready' | 'error';

export interface PagedListOptions<T> {
  pageSize: number;
  /** Upper bound on page requests, protecting against malformed paging data. */
  maxPages?: number;
  fetchPage: (page: number, size: number, signal: AbortSignal) => Promise<Page<T>>;
  getId: (item: T) => string;
  describeError: (error: unknown) => string;
}

export interface PagedList<T> {
  phase: Ref<PagedPhase>;
  errorMessage: Ref<string>;
  items: Ref<T[]>;
  total: Ref<number>;
  /** Highest page number merged into `items` (0 when nothing is loaded). */
  loadedPage: Ref<number>;
  hasMore: Ref<boolean>;
  loadingMore: Ref<boolean>;
  loadingAll: Ref<boolean>;
  loadMoreError: Ref<string>;
  reload: () => Promise<void>;
  loadMore: () => Promise<boolean>;
  /** Sequentially fetch remaining pages until exhausted, a request fails, or `stopWhen()` is true. */
  loadAll: (stopWhen?: () => boolean) => Promise<void>;
  cancelLoadAll: () => void;
  clearLoadMoreError: () => void;
  dispose: () => void;
}

const DEFAULT_MAX_PAGES = 200;

function dedupeById<T>(items: T[], getId: (item: T) => string): T[] {
  const seen = new Set<string>();
  const result: T[] = [];
  for (const item of items) {
    const id = getId(item);
    if (seen.has(id)) continue;
    seen.add(id);
    result.push(item);
  }
  return result;
}

// Shared paginated list controller for collection pages. Loads page one on
// demand, appends later pages one request at a time (deduped by id), ignores
// stale responses from earlier generations, and exposes loadAll() for views
// that must scan every page (for example a client-side status filter).
export function usePagedList<T>(options: PagedListOptions<T>): PagedList<T> {
  const maxPages = options.maxPages ?? DEFAULT_MAX_PAGES;

  const phase = ref<PagedPhase>('loading') as Ref<PagedPhase>;
  const errorMessage = ref('');
  const items = ref([]) as Ref<T[]>;
  const total = ref(0);
  const loadedPage = ref(0);
  const exhausted = ref(false);
  const loadingMore = ref(false);
  const loadingAll = ref(false);
  const loadMoreError = ref('');

  let generation = 0;
  let allRun = 0;
  let listController: AbortController | null = null;
  let moreController: AbortController | null = null;

  const pageCeiling = computed(() => {
    if (options.pageSize <= 0) return 0;
    const serverPages = Math.max(0, Math.ceil(total.value / options.pageSize));
    return Math.min(serverPages, maxPages);
  });

  const hasMore = computed(() => {
    if (phase.value !== 'ready' || exhausted.value) return false;
    if (loadedPage.value <= 0) return false;
    if (items.value.length >= total.value) return false;
    return loadedPage.value < pageCeiling.value;
  });

  function abortMore(): void {
    moreController?.abort();
    moreController = null;
  }

  async function reload(): Promise<void> {
    const current = ++generation;
    allRun += 1;
    listController?.abort();
    abortMore();
    const controller = new AbortController();
    listController = controller;
    phase.value = 'loading';
    errorMessage.value = '';
    loadMoreError.value = '';
    loadingMore.value = false;
    loadingAll.value = false;
    exhausted.value = false;
    loadedPage.value = 0;
    items.value = [];
    total.value = 0;
    try {
      const result = await options.fetchPage(1, options.pageSize, controller.signal);
      if (current !== generation || controller.signal.aborted) return;
      items.value = dedupeById(result.items, options.getId);
      total.value = result.total;
      loadedPage.value = 1;
      exhausted.value = result.items.length === 0 && result.total > 0;
      phase.value = 'ready';
    } catch (error) {
      if (current !== generation || isAbortError(error)) return;
      errorMessage.value = options.describeError(error);
      phase.value = 'error';
    }
  }

  async function requestNextPage(): Promise<boolean> {
    if (phase.value !== 'ready' || loadingMore.value || !hasMore.value) return false;
    const current = generation;
    const pageToFetch = loadedPage.value + 1;
    abortMore();
    const controller = new AbortController();
    moreController = controller;
    loadingMore.value = true;
    loadMoreError.value = '';
    try {
      const result = await options.fetchPage(pageToFetch, options.pageSize, controller.signal);
      if (current !== generation || controller.signal.aborted) return false;
      const known = new Set(items.value.map(options.getId));
      const fresh = result.items.filter((item) => {
        const id = options.getId(item);
        if (known.has(id)) return false;
        known.add(id);
        return true;
      });
      if (fresh.length > 0) items.value = [...items.value, ...fresh];
      total.value = result.total;
      loadedPage.value = pageToFetch;
      if (result.items.length === 0) exhausted.value = true;
      return true;
    } catch (error) {
      if (current !== generation || controller.signal.aborted || isAbortError(error)) return false;
      loadMoreError.value = options.describeError(error);
      return false;
    } finally {
      if (current === generation && moreController === controller) {
        moreController = null;
        loadingMore.value = false;
      }
    }
  }

  async function loadMore(): Promise<boolean> {
    if (loadingAll.value) return false;
    return requestNextPage();
  }

  async function loadAll(stopWhen?: () => boolean): Promise<void> {
    if (phase.value !== 'ready' || loadingAll.value) return;
    const current = generation;
    const run = ++allRun;
    loadingAll.value = true;
    try {
      while (current === generation && run === allRun && hasMore.value) {
        if (stopWhen?.()) break;
        const ok = await requestNextPage();
        if (!ok) break;
      }
    } finally {
      if (current === generation && run === allRun) loadingAll.value = false;
    }
  }

  function cancelLoadAll(): void {
    allRun += 1;
    if (loadingAll.value) {
      loadingAll.value = false;
      abortMore();
      loadingMore.value = false;
    }
  }

  function clearLoadMoreError(): void {
    loadMoreError.value = '';
  }

  function dispose(): void {
    generation += 1;
    allRun += 1;
    listController?.abort();
    listController = null;
    abortMore();
    loadingMore.value = false;
    loadingAll.value = false;
    phase.value = 'loading';
    items.value = [];
    total.value = 0;
    loadedPage.value = 0;
  }

  onBeforeUnmount(dispose);

  return {
    phase,
    errorMessage,
    items,
    total,
    loadedPage,
    hasMore,
    loadingMore,
    loadingAll,
    loadMoreError,
    reload,
    loadMore,
    loadAll,
    cancelLoadAll,
    clearLoadMoreError,
    dispose,
  };
}
