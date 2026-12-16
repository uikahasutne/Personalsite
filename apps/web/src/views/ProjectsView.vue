<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue';
import { listProjects, type Project, type ProjectStatus } from '@/api/content';
import { isAbortError } from '@/api/http';
import AppIcon from '@/components/AppIcon.vue';
import StatePanel from '@/components/StatePanel.vue';
import { useI18n, type MessageKey } from '@/i18n';
import { safeExternalUrl, safeMediaUrl } from '@/lib/content';
import { describeApiError } from '@/lib/errors';

type Phase = 'loading' | 'ready' | 'error';

const PAGE_SIZE = 24;

const { t } = useI18n();
const phase = ref<Phase>('loading');
const errorMessage = ref('');
const projects = ref<Project[]>([]);
const total = ref(0);
const brokenCovers = ref<Record<string, boolean>>({});

let token = 0;
let controller: AbortController | null = null;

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

async function load(): Promise<void> {
  const current = ++token;
  controller?.abort();
  const next = new AbortController();
  controller = next;
  phase.value = 'loading';
  errorMessage.value = '';
  try {
    const result = await listProjects({ page: 1, size: PAGE_SIZE }, { signal: next.signal });
    if (current !== token || next.signal.aborted) return;
    projects.value = result.items;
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

onMounted(() => {
  void load();
});

onBeforeUnmount(() => {
  token += 1;
  controller?.abort();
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
        @retry="load"
      />

      <StatePanel
        v-else-if="cards.length === 0"
        tone="empty"
        icon="rocket"
        :title="t('projects.empty.title')"
        :description="t('projects.empty.description')"
      />

      <div v-else class="projects-grid">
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
    </section>
  </div>
</template>
