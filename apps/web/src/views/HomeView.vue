<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import {
  listArchives,
  listArticles,
  listCategories,
  type ArchiveMonth,
  type CountedTerm,
  type Summary,
} from '@/api/articles';
import { MOMENT_MAX_IMAGES, listMoments, type Moment } from '@/api/content';
import AppIcon from '@/components/AppIcon.vue';
import ArticleCard from '@/components/ArticleCard.vue';
import HealthPanel from '@/components/HealthPanel.vue';
import StatePanel from '@/components/StatePanel.vue';
import { useI18n, type MessageKey } from '@/i18n';
import { monthLabel } from '@/lib/articles';
import { formatProfileDate, safeMediaUrl } from '@/lib/content';
import { describeApiError } from '@/lib/errors';
import { resolveVisibleModules, type ImplementedModule } from '@/lib/navigation';
import { resolvePageBackground, type SiteSettings } from '@/lib/settings';
import { useSettingsStore } from '@/stores/settings';

type Phase = 'loading' | 'ready' | 'error';
type TaxonomyPanel = 'categories' | 'archives';

interface LatestBlock {
  key: 'latest';
  kind: 'latest';
  anchor: 'latest';
}

interface TaxonomyBlock {
  key: string;
  kind: 'taxonomy';
  anchor: string;
  panels: TaxonomyPanel[];
}

interface MomentsBlock {
  key: 'moments';
  kind: 'moments';
  anchor: 'moments';
}

interface CollectionsBlock {
  key: 'collections';
  kind: 'collections';
  anchor: 'collections';
}

type HomeBlock = LatestBlock | TaxonomyBlock | MomentsBlock | CollectionsBlock;

interface CollectionEntry {
  key: 'music' | 'games' | 'albums' | 'projects';
  routeName: 'music' | 'games' | 'albums' | 'projects';
  icon: 'music' | 'gamepad' | 'image' | 'rocket';
  titleKey: MessageKey;
  descriptionKey: MessageKey;
  tone: string;
}

const LATEST_SIZE = 5;
const HOME_MOMENTS_SIZE = 5;
const HOME_CATEGORY_LIMIT = 5;
const HOME_ARCHIVE_LIMIT = 4;

const COLLECTION_ENTRIES: readonly CollectionEntry[] = [
  {
    key: 'music',
    routeName: 'music',
    icon: 'music',
    titleKey: 'home.collections.music.title',
    descriptionKey: 'home.collections.music.description',
    tone: 'music',
  },
  {
    key: 'games',
    routeName: 'games',
    icon: 'gamepad',
    titleKey: 'home.collections.games.title',
    descriptionKey: 'home.collections.games.description',
    tone: 'games',
  },
  {
    key: 'albums',
    routeName: 'albums',
    icon: 'image',
    titleKey: 'home.collections.albums.title',
    descriptionKey: 'home.collections.albums.description',
    tone: 'albums',
  },
  {
    key: 'projects',
    routeName: 'projects',
    icon: 'rocket',
    titleKey: 'home.collections.projects.title',
    descriptionKey: 'home.collections.projects.description',
    tone: 'projects',
  },
];

const { t, locale } = useI18n();
const settingsStore = useSettingsStore();

const settings = computed<SiteSettings | null>(() => settingsStore.settings);
const brandName = computed(() => settings.value?.name ?? t('brand.name'));
const signatureText = computed(() =>
  settings.value ? settings.value.signature : t('hero.signature'),
);
const avatarUrl = computed(() => settings.value?.avatar ?? '');
const avatarFailed = ref(false);
watch(avatarUrl, () => {
  avatarFailed.value = false;
});
const showAvatar = computed(() => Boolean(avatarUrl.value) && !avatarFailed.value);

const heroBackground = computed(() => resolvePageBackground(settings.value, 'home'));
const heroStyle = computed<Record<string, string>>(() => {
  const style: Record<string, string> = {};
  if (heroBackground.value) {
    style['--home-art-image'] = `url("${heroBackground.value}")`;
  }
  return style;
});
const heroClasses = computed(() => ({ 'home-hero--custom': Boolean(heroBackground.value) }));

const visibleModules = computed(() => resolveVisibleModules(settings.value));

// Group adjacent taxonomy modules into the existing two-panel grid while
// preserving the configured module order.
const blocks = computed<HomeBlock[]>(() => {
  const result: HomeBlock[] = [];
  let pending: TaxonomyPanel[] = [];
  let groupIndex = 0;

  function flushTaxonomy(): void {
    if (pending.length === 0) return;
    groupIndex += 1;
    result.push({
      key: `taxonomy-${groupIndex}`,
      kind: 'taxonomy',
      anchor: `taxonomy-${groupIndex}`,
      panels: pending,
    });
    pending = [];
  }

  for (const module of visibleModules.value) {
    if (module === 'categories' || module === 'archives') {
      pending.push(module);
      continue;
    }
    flushTaxonomy();
    if (module === 'latest') {
      result.push({ key: 'latest', kind: 'latest', anchor: 'latest' });
    } else if (module === 'moments') {
      result.push({ key: 'moments', kind: 'moments', anchor: 'moments' });
    } else if (module === 'collections') {
      result.push({ key: 'collections', kind: 'collections', anchor: 'collections' });
    }
  }
  flushTaxonomy();
  return result;
});

// Collection entries follow the navigation configuration: only pages enabled in
// the navigation appear, in that order, so hidden sections stay hidden.
const collectionEntries = computed<CollectionEntry[]>(() => {
  const navigation = settings.value?.navigation ?? [];
  const entries: CollectionEntry[] = [];
  for (const key of navigation) {
    const entry = COLLECTION_ENTRIES.find((item) => item.key === key);
    if (entry && !entries.includes(entry)) entries.push(entry);
  }
  return entries;
});

const heroScrollTarget = computed(() => `#${blocks.value[0]?.anchor ?? 'status'}`);

const enabledModules = computed<Set<ImplementedModule>>(() => new Set(visibleModules.value));

const latestPhase = ref<Phase>('loading');
const latestError = ref('');
const latest = ref<Summary[]>([]);

const categoriesPhase = ref<Phase>('loading');
const categoriesError = ref('');
const categories = ref<CountedTerm[]>([]);

const archivesPhase = ref<Phase>('loading');
const archivesError = ref('');
const archives = ref<ArchiveMonth[]>([]);

const momentsPhase = ref<Phase>('loading');
const momentsError = ref('');
const moments = ref<Moment[]>([]);

let latestToken = 0;
let categoriesToken = 0;
let archivesToken = 0;
let momentsToken = 0;

async function loadLatest(): Promise<void> {
  const token = ++latestToken;
  latestPhase.value = 'loading';
  latestError.value = '';
  try {
    const page = await listArticles({ page: 1, size: LATEST_SIZE });
    if (token !== latestToken) return;
    latest.value = page.items.slice(0, LATEST_SIZE);
    latestPhase.value = 'ready';
  } catch (error) {
    if (token !== latestToken) return;
    latestError.value = describeApiError(error, t);
    latestPhase.value = 'error';
  }
}

async function loadCategories(): Promise<void> {
  const token = ++categoriesToken;
  categoriesPhase.value = 'loading';
  categoriesError.value = '';
  try {
    const list = await listCategories();
    if (token !== categoriesToken) return;
    categories.value = list;
    categoriesPhase.value = 'ready';
  } catch (error) {
    if (token !== categoriesToken) return;
    categoriesError.value = describeApiError(error, t);
    categoriesPhase.value = 'error';
  }
}

async function loadArchives(): Promise<void> {
  const token = ++archivesToken;
  archivesPhase.value = 'loading';
  archivesError.value = '';
  try {
    const list = await listArchives();
    if (token !== archivesToken) return;
    archives.value = list;
    archivesPhase.value = 'ready';
  } catch (error) {
    if (token !== archivesToken) return;
    archivesError.value = describeApiError(error, t);
    archivesPhase.value = 'error';
  }
}

const topCategories = computed(() =>
  [...categories.value]
    .sort((a, b) => b.articleCount - a.articleCount || a.name.localeCompare(b.name, locale.value))
    .slice(0, HOME_CATEGORY_LIMIT),
);

const recentArchives = computed(() => archives.value.slice(0, HOME_ARCHIVE_LIMIT));

function bentoClass(index: number, total: number): string[] {
  if (index === 0) {
    return total === 1 ? ['bento-card--feature', 'bento-card--full'] : ['bento-card--feature'];
  }
  if (index === 1) {
    return total === 2 ? ['bento-card--secondary', 'bento-card--tall'] : ['bento-card--secondary'];
  }
  if (index === 2) return ['bento-card--secondary'];
  if (index === 3) return total >= 5 ? ['bento-card--half'] : ['bento-card--full'];
  return ['bento-card--half'];
}

async function loadMoments(): Promise<void> {
  const token = ++momentsToken;
  momentsPhase.value = 'loading';
  momentsError.value = '';
  try {
    const page = await listMoments({ page: 1, size: HOME_MOMENTS_SIZE });
    if (token !== momentsToken) return;
    moments.value = page.items.slice(0, HOME_MOMENTS_SIZE);
    momentsPhase.value = 'ready';
  } catch (error) {
    if (token !== momentsToken) return;
    momentsError.value = describeApiError(error, t);
    momentsPhase.value = 'error';
  }
}

const homeMoments = computed(() =>
  moments.value.map((moment) => ({
    id: moment.id,
    text: moment.text,
    publishedAt: moment.publishedAt ?? moment.createdAt,
    image: safeMediaUrl(moment.images.slice(0, MOMENT_MAX_IMAGES).find((url) => safeMediaUrl(url)) ?? ''),
  })),
);

let momentsLoaded = false;

// Settings arrive asynchronously, so the moments module starts loading as soon
// as it becomes enabled in the configured module list.
watch(
  () => enabledModules.value.has('moments'),
  (enabled) => {
    if (enabled && !momentsLoaded) {
      momentsLoaded = true;
      void loadMoments();
    }
  },
  { immediate: true },
);

onMounted(() => {
  void loadLatest();
  void loadCategories();
  void loadArchives();
});

onBeforeUnmount(() => {
  latestToken += 1;
  categoriesToken += 1;
  archivesToken += 1;
  momentsToken += 1;
});
</script>

<template>
  <div class="home-view">
    <section
      class="home-hero"
      :class="heroClasses"
      :style="heroStyle"
      aria-labelledby="hero-heading"
    >
      <div class="home-hero-scrim" aria-hidden="true"></div>
      <div class="home-hero-inner">
        <div class="home-signature">
          <img
            v-if="showAvatar"
            class="hero-avatar"
            :src="avatarUrl"
            :alt="t('hero.avatarAlt', { name: brandName })"
            decoding="async"
            @error="avatarFailed = true"
          />
          <p class="hero-kicker reveal">
            <AppIcon name="sparkles" :size="16" />
            <span>{{ t('hero.kicker') }}</span>
          </p>
          <h1 id="hero-heading" class="hero-title reveal reveal-delay-1">
            {{ t('hero.title') }}
          </h1>
          <p class="hero-lead reveal reveal-delay-2">{{ t('hero.lead') }}</p>
          <p v-if="signatureText" class="hero-signature-line reveal reveal-delay-2">
            <span class="hero-signature-rule" aria-hidden="true"></span>
            <span class="hero-signature-text">{{ signatureText }}</span>
          </p>
        </div>
      </div>
      <a class="hero-scroll" :href="heroScrollTarget" :aria-label="t('hero.scroll')">
        <span>{{ t('hero.scroll') }}</span>
        <AppIcon name="chevron-down" :size="18" />
      </a>
    </section>

    <div class="home-body">
      <template v-for="block in blocks" :key="block.key">
        <section
          v-if="block.kind === 'latest'"
          :id="block.anchor"
          class="home-section"
          aria-labelledby="latest-heading"
        >
          <header class="section-head">
            <div>
              <p class="section-eyebrow">{{ t('home.latest.eyebrow') }}</p>
              <h2 id="latest-heading" class="section-title">{{ t('home.latest.title') }}</h2>
              <p class="section-lead">{{ t('home.latest.description') }}</p>
            </div>
            <RouterLink :to="{ name: 'articles' }" class="section-more">
              <span>{{ t('home.latest.viewAll') }}</span>
              <AppIcon name="arrow-right" :size="16" />
            </RouterLink>
          </header>

          <p v-if="latestPhase === 'loading'" class="sr-only" role="status">
            {{ t('home.latest.loading') }}
          </p>
          <div v-if="latestPhase === 'loading'" class="bento-grid" aria-hidden="true">
            <div class="skeleton-card bento-card--feature">
              <div class="skeleton skeleton-line skeleton-line--sm"></div>
              <div class="skeleton skeleton-line skeleton-line--xl"></div>
              <div class="skeleton skeleton-line"></div>
              <div class="skeleton skeleton-line skeleton-line--md"></div>
            </div>
            <div class="skeleton-card bento-card--secondary">
              <div class="skeleton skeleton-line skeleton-line--sm"></div>
              <div class="skeleton skeleton-line skeleton-line--lg"></div>
              <div class="skeleton skeleton-line skeleton-line--md"></div>
            </div>
            <div class="skeleton-card bento-card--secondary">
              <div class="skeleton skeleton-line skeleton-line--sm"></div>
              <div class="skeleton skeleton-line skeleton-line--lg"></div>
              <div class="skeleton skeleton-line skeleton-line--md"></div>
            </div>
          </div>

          <StatePanel
            v-else-if="latestPhase === 'error'"
            tone="error"
            icon="alert-circle"
            :title="t('home.latest.errorTitle')"
            :description="latestError"
            :retry-label="t('common.retry')"
            @retry="loadLatest"
          />

          <StatePanel
            v-else-if="latest.length === 0"
            tone="empty"
            icon="book-open"
            :title="t('home.latest.emptyTitle')"
            :description="t('home.latest.emptyDescription')"
          />

          <div v-else class="bento-grid">
            <ArticleCard
              v-for="(article, index) in latest"
              :key="article.id"
              v-reveal
              :article="article"
              variant="bento"
              :class="bentoClass(index, latest.length)"
            />
          </div>
        </section>

        <section
          v-else-if="block.kind === 'moments'"
          :id="block.anchor"
          class="home-section home-moments"
          aria-labelledby="moments-heading"
        >
          <header class="section-head">
            <div>
              <p class="section-eyebrow">{{ t('nav.moments') }}</p>
              <h2 id="moments-heading" class="section-title">{{ t('home.moments.title') }}</h2>
            </div>
            <RouterLink :to="{ name: 'moments' }" class="section-more">
              <span>{{ t('home.moments.viewAll') }}</span>
              <AppIcon name="arrow-right" :size="16" />
            </RouterLink>
          </header>

          <p v-if="momentsPhase === 'loading'" class="sr-only" role="status">
            {{ t('home.moments.loading') }}
          </p>
          <div v-if="momentsPhase === 'loading'" class="home-moments-grid" aria-hidden="true">
            <div v-for="index in 3" :key="index" class="skeleton-card">
              <div class="skeleton skeleton-line skeleton-line--sm"></div>
              <div class="skeleton skeleton-line"></div>
              <div class="skeleton skeleton-line skeleton-line--md"></div>
            </div>
          </div>
          <StatePanel
            v-else-if="momentsPhase === 'error'"
            tone="error"
            icon="alert-circle"
            :title="t('home.moments.errorTitle')"
            :description="momentsError"
            :retry-label="t('common.retry')"
            @retry="loadMoments"
          />
          <StatePanel
            v-else-if="homeMoments.length === 0"
            tone="empty"
            icon="message"
            :title="t('home.moments.empty')"
          />
          <ul v-else class="home-moments-grid">
            <li v-for="moment in homeMoments" :key="moment.id" v-reveal class="home-moment-card">
              <time v-if="moment.publishedAt" class="home-moment-time" :datetime="moment.publishedAt">
                <AppIcon name="clock" :size="14" />
                <span>{{ formatProfileDate(moment.publishedAt, locale) }}</span>
              </time>
              <p v-if="moment.image" class="home-moment-image-wrap">
                <img
                  class="home-moment-image"
                  :src="moment.image"
                  :alt="t('moments.imagesAlt', { index: 1, total: 1 })"
                  loading="lazy"
                  decoding="async"
                />
              </p>
              <p v-if="moment.text" class="home-moment-text">{{ moment.text }}</p>
            </li>
          </ul>
        </section>

        <section
          v-else-if="block.kind === 'collections'"
          :id="block.anchor"
          class="home-section home-collections"
          aria-labelledby="collections-heading"
        >
          <header class="section-head">
            <div>
              <h2 id="collections-heading" class="section-title">{{ t('home.collections.title') }}</h2>
              <p class="section-lead">{{ t('home.collections.description') }}</p>
            </div>
          </header>

          <StatePanel
            v-if="collectionEntries.length === 0"
            compact
            tone="empty"
            icon="image"
            :title="t('home.collections.title')"
            :description="t('home.collections.description')"
          />
          <ul v-else class="home-collections-grid" :class="`home-collections-grid--${collectionEntries.length}`">
            <li
              v-for="entry in collectionEntries"
              :key="entry.key"
              v-reveal
              class="home-collection-item"
            >
              <RouterLink
                :to="{ name: entry.routeName }"
                class="glass-surface home-collection-card"
                :class="`home-collection-card--${entry.tone}`"
              >
                <span class="home-collection-icon" aria-hidden="true">
                  <AppIcon :name="entry.icon" :size="22" />
                </span>
                <span class="home-collection-copy">
                  <span class="home-collection-title">{{ t(entry.titleKey) }}</span>
                  <span class="home-collection-description">{{ t(entry.descriptionKey) }}</span>
                </span>
                <span class="home-collection-more">
                  <span>{{ t('home.collections.open') }}</span>
                  <AppIcon name="arrow-right" :size="16" />
                </span>
              </RouterLink>
            </li>
          </ul>
        </section>

        <section
          v-else
          :id="block.anchor"
          class="home-taxonomy"
          :aria-label="t('home.taxonomy.ariaLabel')"
        >
          <template v-for="panel in block.panels" :key="panel">
            <div v-if="panel === 'categories'" v-reveal class="home-panel">
              <header class="panel-head">
                <div>
                  <h2 class="section-title section-title--sm">{{ t('home.categories.title') }}</h2>
                  <p class="section-lead">{{ t('home.categories.description') }}</p>
                </div>
                <RouterLink :to="{ name: 'categories' }" class="section-more">
                  <span>{{ t('home.categories.viewAll') }}</span>
                  <AppIcon name="arrow-right" :size="16" />
                </RouterLink>
              </header>

              <p v-if="categoriesPhase === 'loading'" class="sr-only" role="status">
                {{ t('categories.loading') }}
              </p>
              <div v-if="categoriesPhase === 'loading'" class="panel-skeleton" aria-hidden="true">
                <div class="skeleton skeleton-line"></div>
                <div class="skeleton skeleton-line skeleton-line--md"></div>
                <div class="skeleton skeleton-line skeleton-line--sm"></div>
              </div>
              <StatePanel
                v-else-if="categoriesPhase === 'error'"
                compact
                tone="error"
                icon="alert-circle"
                :title="t('home.categories.errorTitle')"
                :description="categoriesError"
                :retry-label="t('common.retry')"
                @retry="loadCategories"
              />
              <StatePanel
                v-else-if="topCategories.length === 0"
                compact
                tone="empty"
                icon="folder"
                :title="t('home.categories.empty')"
              />
              <ul v-else class="tax-list">
                <li v-for="item in topCategories" :key="item.id">
                  <RouterLink
                    :to="{ name: 'articles', query: { categoryId: item.id } }"
                    class="tax-link"
                    :aria-label="t('categories.openAria', { name: item.name, count: item.articleCount })"
                  >
                    <span class="tax-link-name">{{ item.name }}</span>
                    <span class="tax-link-count">{{ t('categories.articleCount', { count: item.articleCount }) }}</span>
                    <AppIcon name="arrow-right" :size="15" />
                  </RouterLink>
                </li>
              </ul>
            </div>

            <div v-else v-reveal class="home-panel">
              <header class="panel-head">
                <div>
                  <h2 class="section-title section-title--sm">{{ t('home.archives.title') }}</h2>
                  <p class="section-lead">{{ t('home.archives.description') }}</p>
                </div>
                <RouterLink :to="{ name: 'archives' }" class="section-more">
                  <span>{{ t('home.archives.viewAll') }}</span>
                  <AppIcon name="arrow-right" :size="16" />
                </RouterLink>
              </header>

              <p v-if="archivesPhase === 'loading'" class="sr-only" role="status">
                {{ t('archives.loading') }}
              </p>
              <div v-if="archivesPhase === 'loading'" class="panel-skeleton" aria-hidden="true">
                <div class="skeleton skeleton-line"></div>
                <div class="skeleton skeleton-line skeleton-line--md"></div>
                <div class="skeleton skeleton-line skeleton-line--sm"></div>
              </div>
              <StatePanel
                v-else-if="archivesPhase === 'error'"
                compact
                tone="error"
                icon="alert-circle"
                :title="t('home.archives.errorTitle')"
                :description="archivesError"
                :retry-label="t('common.retry')"
                @retry="loadArchives"
              />
              <StatePanel
                v-else-if="recentArchives.length === 0"
                compact
                tone="empty"
                icon="archive"
                :title="t('home.archives.empty')"
              />
              <ul v-else class="tax-list tax-list--months">
                <li v-for="item in recentArchives" :key="item.month">
                  <RouterLink
                    :to="{ name: 'articles', query: { month: item.month } }"
                    class="tax-link"
                    :aria-label="t('archives.openAria', { month: monthLabel(item.month, locale), count: item.articleCount })"
                  >
                    <span class="tax-link-name">{{ monthLabel(item.month, locale) }}</span>
                    <span class="tax-link-count">{{ t('archives.monthCount', { count: item.articleCount }) }}</span>
                    <AppIcon name="arrow-right" :size="15" />
                  </RouterLink>
                </li>
              </ul>
            </div>
          </template>
        </section>
      </template>

      <section id="status" class="home-section home-status" aria-labelledby="status-heading">
        <header class="section-head">
          <div>
            <h2 id="status-heading" class="section-title section-title--sm">{{ t('status.heading') }}</h2>
          </div>
        </header>
        <HealthPanel />
      </section>
    </div>
  </div>
</template>
