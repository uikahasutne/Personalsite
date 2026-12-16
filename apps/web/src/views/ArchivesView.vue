<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue';
import { listArchives, type ArchiveMonth } from '@/api/articles';
import { isAbortError } from '@/api/http';
import AppIcon from '@/components/AppIcon.vue';
import StatePanel from '@/components/StatePanel.vue';
import { useI18n } from '@/i18n';
import { monthLabel } from '@/lib/articles';
import { describeApiError } from '@/lib/errors';

type Phase = 'loading' | 'ready' | 'error';

interface YearGroup {
  year: string;
  months: ArchiveMonth[];
  total: number;
}

const { t, locale } = useI18n();
const phase = ref<Phase>('loading');
const errorMessage = ref('');
const archives = ref<ArchiveMonth[]>([]);

let token = 0;
let controller: AbortController | null = null;

async function load(): Promise<void> {
  const current = ++token;
  controller?.abort();
  const nextController = new AbortController();
  controller = nextController;
  phase.value = 'loading';
  errorMessage.value = '';
  try {
    const list = await listArchives({ signal: nextController.signal });
    if (current !== token) return;
    archives.value = list;
    phase.value = 'ready';
  } catch (error) {
    if (current !== token || isAbortError(error)) return;
    errorMessage.value = describeApiError(error, t);
    phase.value = 'error';
  }
}

const yearGroups = computed<YearGroup[]>(() => {
  const groups = new Map<string, YearGroup>();
  for (const item of archives.value) {
    const year = item.month.slice(0, 4);
    let group = groups.get(year);
    if (!group) {
      group = { year, months: [], total: 0 };
      groups.set(year, group);
    }
    group.months.push(item);
    group.total += item.articleCount;
  }
  return [...groups.values()].sort((a, b) => Number(b.year) - Number(a.year));
});

const totalArticles = computed(() =>
  archives.value.reduce((sum, item) => sum + item.articleCount, 0),
);

onMounted(() => {
  void load();
});

onBeforeUnmount(() => {
  token += 1;
  controller?.abort();
});
</script>

<template>
  <div class="page-shell archive-view">
    <header class="page-head">
      <p class="section-eyebrow">{{ t('nav.archives') }}</p>
      <h1 class="page-title">{{ t('archives.title') }}</h1>
      <p class="page-lead">{{ t('archives.lead') }}</p>
    </header>

    <section :aria-label="t('archives.listAria')" :aria-busy="phase === 'loading'">
      <div class="results-head">
        <p v-if="phase === 'ready'" class="results-count" role="status">
          {{ t('archives.count', { count: archives.length, articles: totalArticles }) }}
        </p>
      </div>

      <template v-if="phase === 'loading'">
        <p class="sr-only" role="status">{{ t('archives.loading') }}</p>
        <div class="archive-years" aria-hidden="true">
          <div v-for="index in 2" :key="index" class="archive-year skeleton-card">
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
        :title="t('archives.error.title')"
        :description="errorMessage"
        :retry-label="t('common.retry')"
        @retry="load"
      />

      <StatePanel
        v-else-if="archives.length === 0"
        tone="empty"
        icon="archive"
        :title="t('archives.empty.title')"
        :description="t('archives.empty.description')"
      />

      <div v-else class="archive-years">
        <section
          v-for="group in yearGroups"
          :key="group.year"
          class="archive-year"
          :aria-labelledby="`archive-year-${group.year}`"
        >
          <header class="archive-year-head">
            <h2 :id="`archive-year-${group.year}`" class="archive-year-title">
              {{ t('archives.yearHeading', { year: group.year }) }}
            </h2>
            <span class="archive-year-count">{{ t('archives.yearTotal', { count: group.total }) }}</span>
          </header>
          <ul class="archive-months">
            <li v-for="item in group.months" :key="item.month">
              <RouterLink
                :to="{ name: 'articles', query: { month: item.month } }"
                class="archive-month"
                :aria-label="t('archives.openAria', { month: monthLabel(item.month, locale), count: item.articleCount })"
              >
                <span class="archive-month-name">{{ monthLabel(item.month, locale) }}</span>
                <span class="archive-month-count">{{ t('archives.monthCount', { count: item.articleCount }) }}</span>
                <AppIcon name="arrow-right" :size="16" />
              </RouterLink>
            </li>
          </ul>
        </section>
      </div>
    </section>
  </div>
</template>
