<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue';
import { listCategories, type CountedTerm } from '@/api/articles';
import { isAbortError } from '@/api/http';
import AppIcon from '@/components/AppIcon.vue';
import StatePanel from '@/components/StatePanel.vue';
import { useI18n } from '@/i18n';
import { describeApiError } from '@/lib/errors';

type Phase = 'loading' | 'ready' | 'error';

const { t } = useI18n();
const phase = ref<Phase>('loading');
const errorMessage = ref('');
const categories = ref<CountedTerm[]>([]);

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
    const list = await listCategories({ signal: nextController.signal });
    if (current !== token) return;
    categories.value = list;
    phase.value = 'ready';
  } catch (error) {
    if (current !== token || isAbortError(error)) return;
    errorMessage.value = describeApiError(error, t);
    phase.value = 'error';
  }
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
  <div class="page-shell taxonomy-view">
    <header class="page-head">
      <p class="section-eyebrow">{{ t('nav.categories') }}</p>
      <h1 class="page-title">{{ t('categories.title') }}</h1>
      <p class="page-lead">{{ t('categories.lead') }}</p>
    </header>

    <section aria-labelledby="categories-heading" :aria-busy="phase === 'loading'">
      <div class="results-head">
        <h2 id="categories-heading" class="results-title sr-only">{{ t('categories.title') }}</h2>
        <p v-if="phase === 'ready'" class="results-count" role="status">
          {{ t('categories.count', { count: categories.length }) }}
        </p>
      </div>

      <template v-if="phase === 'loading'">
        <p class="sr-only" role="status">{{ t('categories.loading') }}</p>
        <div class="taxonomy-grid" aria-hidden="true">
          <div v-for="index in 4" :key="index" class="glass-surface taxonomy-card skeleton-card">
            <div class="skeleton skeleton-line skeleton-line--sm"></div>
            <div class="skeleton skeleton-line skeleton-line--lg"></div>
            <div class="skeleton skeleton-line skeleton-line--md"></div>
          </div>
        </div>
      </template>

      <StatePanel
        v-else-if="phase === 'error'"
        tone="error"
        icon="alert-circle"
        :title="t('categories.error.title')"
        :description="errorMessage"
        :retry-label="t('common.retry')"
        @retry="load"
      />

      <StatePanel
        v-else-if="categories.length === 0"
        tone="empty"
        icon="folder"
        :title="t('categories.empty.title')"
        :description="t('categories.empty.description')"
      />

      <ul v-else class="taxonomy-grid">
        <li v-for="item in categories" :key="item.id">
          <RouterLink
            :to="{ name: 'articles', query: { categoryId: item.id } }"
            class="glass-surface taxonomy-card"
            :aria-label="t('categories.openAria', { name: item.name, count: item.articleCount })"
          >
            <span class="taxonomy-icon" aria-hidden="true">
              <AppIcon name="folder" :size="20" />
            </span>
            <span class="taxonomy-body">
              <span class="taxonomy-name">{{ item.name }}</span>
              <span class="taxonomy-count">{{ t('categories.articleCount', { count: item.articleCount }) }}</span>
            </span>
            <AppIcon name="arrow-right" :size="18" />
          </RouterLink>
        </li>
      </ul>
    </section>
  </div>
</template>
