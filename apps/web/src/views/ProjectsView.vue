<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { listProjects, type Project, type ProjectStatus } from '@/api/content';
import AppIcon from '@/components/AppIcon.vue';
import StatePanel from '@/components/StatePanel.vue';
import { useI18n, type MessageKey } from '@/i18n';
import { COLLECTIONS_PAGE_SIZE, safeExternalUrl, safeMediaUrl } from '@/lib/content';
import { describeApiError } from '@/lib/errors';
import { usePagedList } from '@/lib/pagination';

const { t } = useI18n();
const brokenCovers = ref<Record<string, boolean>>({});

const list = usePagedList<Project>({
  pageSize: COLLECTIONS_PAGE_SIZE,
  fetchPage: (page, size, signal) => listProjects({ page, size }, { signal }),
  getId: (project) => project.id,
  describeError: (error) => describeApiError(error, t),
});
const { phase, errorMessage, items: projects, total, hasMore, loadingMore, loadMoreError } = list;

const statusLabelKeys: Record<ProjectStatus, MessageKey> = {
  PLANNED: 'projects.status.PLANNED',
  ACTIVE: 'projects.status.ACTIVE',
  COMPLETED: 'projects.status.COMPLETED',
  ARCHIVED: 'projects.status.ARCHIVED',
};

const cards = computed(() =>
  projects.value.map((project) => ({
    ...project,
    coverUrl: brokenCovers.value[project.id] ? '' : safeMediaUrl(project.cover),
    repoHref: safeExternalUrl(project.repoUrl),
    demoHref: safeExternalUrl(project.demoUrl),
    statusLabel: t(statusLabelKeys[project.status]),
  })),
);

function onCoverError(id: string): void {
  brokenCovers.value = { ...brokenCovers.value, [id]: true };
}

function loadMore(): void {
  list.clearLoadMoreError();
  void list.loadMore();
}

onMounted(() => {
  void list.reload();
});
</script>

<template>
  <div class="page-shell projects-view">
    <header class="page-head projects-head">
      <p class="section-eyebrow">{{ t('nav.projects') }}</p>
      <h1 class="page-title">{{ t('projects.title') }}</h1>
      <p class="page-lead">{{ t('projects.lead') }}</p>
      <p v-if="phase === 'ready'" class="results-count projects-count" role="status">
        {{ t('projects.count', { count: total }) }}
      </p>
    </header>

    <section :aria-busy="phase === 'loading'">
      <template v-if="phase === 'loading'">
        <p class="sr-only" role="status">{{ t('projects.loading') }}</p>
        <div class="projects-grid" aria-hidden="true">
          <div v-for="index in 4" :key="index" class="projects-skeleton skeleton-card">
            <div class="skeleton projects-cover-skeleton"></div>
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
        :title="t('projects.error.title')"
        :description="errorMessage"
        :retry-label="t('common.retry')"
        @retry="list.reload"
      />

      <StatePanel
        v-else-if="cards.length === 0"
        tone="empty"
        icon="rocket"
        :title="t('projects.empty.title')"
        :description="t('projects.empty.description')"
      />

      <template v-else>
        <div class="projects-grid">
          <article
            v-for="project in cards"
            :key="project.id"
            v-reveal
            class="projects-card"
            :class="`projects-card--${project.status.toLowerCase()}`"
          >
            <div class="projects-cover-wrap">
              <img
                v-if="project.coverUrl"
                class="projects-cover"
                :src="project.coverUrl"
                :alt="t('projects.coverAlt', { title: project.title })"
                loading="lazy"
                decoding="async"
                @error="onCoverError(project.id)"
              />
              <div v-else class="projects-cover projects-cover--fallback" aria-hidden="true">
                <AppIcon name="rocket" :size="44" />
              </div>
              <span class="projects-status" :class="`projects-status--${project.status.toLowerCase()}`">
                {{ project.statusLabel }}
              </span>
            </div>

            <div class="projects-body">
              <h2 class="projects-title">{{ project.title }}</h2>
              <p v-if="project.description" class="projects-description">{{ project.description }}</p>

              <div v-if="project.techStack.length > 0" class="projects-stack">
                <h3 class="projects-subhead">{{ t('projects.techStack') }}</h3>
                <ul class="projects-tags">
                  <li v-for="tech in project.techStack" :key="tech" class="projects-tag">{{ tech }}</li>
                </ul>
              </div>

              <div v-if="project.repoHref || project.demoHref" class="projects-links">
                <a
                  v-if="project.demoHref"
                  class="btn btn-primary btn-compact"
                  :href="project.demoHref"
                  target="_blank"
                  rel="noopener noreferrer"
                >
                  <AppIcon name="external-link" :size="16" />
                  <span>{{ t('projects.demo') }}</span>
                  <span class="sr-only">{{ t('projects.externalHint') }}</span>
                </a>
                <a
                  v-if="project.repoHref"
                  class="btn btn-secondary btn-compact"
                  :href="project.repoHref"
                  target="_blank"
                  rel="noopener noreferrer"
                >
                  <AppIcon name="external-link" :size="16" />
                  <span>{{ t('projects.repo') }}</span>
                  <span class="sr-only">{{ t('projects.externalHint') }}</span>
                </a>
              </div>
            </div>
          </article>
        </div>

        <div v-if="hasMore || loadMoreError" class="projects-more">
          <p v-if="loadMoreError" class="projects-more-error" role="alert">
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
              {{ loadingMore ? t('common.loading') : loadMoreError ? t('common.retry') : t('projects.loadMore') }}
            </span>
          </button>
        </div>
      </template>
    </section>
  </div>
</template>
