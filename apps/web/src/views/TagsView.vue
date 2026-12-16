<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue';
import { listTags, type CountedTerm } from '@/api/articles';
import { isAbortError } from '@/api/http';
import AppIcon from '@/components/AppIcon.vue';
import StatePanel from '@/components/StatePanel.vue';
import { useI18n } from '@/i18n';
import { describeApiError } from '@/lib/errors';

type Phase = 'loading' | 'ready' | 'error';

const { t } = useI18n();
const phase = ref<Phase>('loading');
const errorMessage = ref('');
const tags = ref<CountedTerm[]>([]);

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
    const list = await listTags({ signal: nextController.signal });
    if (current !== token) return;
    tags.value = list;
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
      <p class="section-eyebrow">{{ t('nav.tags') }}</p>
      <h1 class="page-title">{{ t('tags.title') }}</h1>
      <p class="page-lead">{{ t('tags.lead') }}</p>
    </header>

    <section aria-labelledby="tags-heading" :aria-busy="phase === 'loading'">
      <div class="results-head">
        <h2 id="tags-heading" class="results-title sr-only">{{ t('tags.title') }}</h2>
        <p v-if="phase === 'ready'" class="results-count" role="status">
          {{ t('tags.count', { count: tags.length }) }}
        </p>
      </div>

      <template v-if="phase === 'loading'">
        <p class="sr-only" role="status">{{ t('tags.loading') }}</p>
        <div class="taxonomy-grid" aria-hidden="true">
          <div v-for="index in 6" :key="index" class="glass-surface taxonomy-card skeleton-card">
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
        :title="t('tags.error.title')"
        :description="errorMessage"
        :retry-label="t('common.retry')"
        @retry="load"
      />

      <StatePanel
        v-else-if="tags.length === 0"
        tone="empty"
        icon="tag"
        :title="t('tags.empty.title')"
        :description="t('tags.empty.description')"
      />

      <ul v-else class="taxonomy-grid">
        <li v-for="item in tags" :key="item.id">
          <RouterLink
            :to="{ name: 'articles', query: { tagId: item.id } }"
            class="glass-surface taxonomy-card"
            :aria-label="t('tags.openAria', { name: item.name, count: item.articleCount })"
          >
            <span class="taxonomy-icon" aria-hidden="true">
              <AppIcon name="tag" :size="20" />
            </span>
            <span class="taxonomy-body">
              <span class="taxonomy-name">#{{ item.name }}</span>
              <span class="taxonomy-count">{{ t('tags.articleCount', { count: item.articleCount }) }}</span>
            </span>
            <AppIcon name="arrow-right" :size="18" />
          </RouterLink>
        </li>
      </ul>
    </section>
  </div>
</template>
