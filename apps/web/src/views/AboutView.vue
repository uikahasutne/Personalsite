<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { MarkdownReader } from '@blog/markdown';
import AppIcon from '@/components/AppIcon.vue';
import StatePanel from '@/components/StatePanel.vue';
import { getProfile, isSafeHttpsUrl, type Profile } from '@/api/profile';
import { isAbortError } from '@/api/http';
import { useI18n } from '@/i18n';
import { describeApiError } from '@/lib/errors';
import { isValidMediaUrl } from '@/lib/settings';
import { useSettingsStore } from '@/stores/settings';

type Phase = 'loading' | 'ready' | 'error';

const { t, locale } = useI18n();
const settingsStore = useSettingsStore();

const phase = ref<Phase>('loading');
const errorMessage = ref('');
const profile = ref<Profile | null>(null);
const avatarFailed = ref(false);

let token = 0;
let controller: AbortController | null = null;

const settings = computed(() => settingsStore.settings);

const brandName = computed(() => settings.value?.name ?? t('brand.name'));

// Avatar and socials inherit the site settings when the profile leaves them empty.
const avatarUrl = computed(() => {
  if (avatarFailed.value) return '';
  const own = profile.value?.avatar ?? '';
  if (own) return own;
  const fallback = settings.value?.avatar ?? '';
  return isValidMediaUrl(fallback) ? fallback : '';
});

const socials = computed(() => {
  const own = profile.value?.socials ?? [];
  if (own.length > 0) {
    return own.filter((item) => isSafeHttpsUrl(item.url));
  }
  return (settings.value?.socials ?? []).filter((item) => isSafeHttpsUrl(item.url));
});

const techStack = computed(() => profile.value?.techStack ?? []);
const intro = computed(() => profile.value?.intro ?? '');
const hasIntro = computed(() => intro.value.trim().length > 0);

watch(avatarUrl, () => {
  avatarFailed.value = false;
});

async function load(): Promise<void> {
  const current = ++token;
  controller?.abort();
  const next = new AbortController();
  controller = next;
  phase.value = 'loading';
  errorMessage.value = '';
  try {
    const result = await getProfile({ signal: next.signal });
    if (current !== token || next.signal.aborted) return;
    profile.value = result;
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
  <div class="page-shell about-view">
    <header class="about-hero">
      <div class="about-identity">
        <div class="about-avatar-wrap">
          <img
            v-if="avatarUrl"
            class="about-avatar"
            :src="avatarUrl"
            :alt="t('about.avatarAlt', { name: brandName })"
            decoding="async"
            @error="avatarFailed = true"
          />
          <span v-else class="about-avatar about-avatar--fallback" aria-hidden="true">
            <AppIcon name="user" :size="38" />
          </span>
        </div>
        <div class="about-identity-copy">
          <p class="section-eyebrow">{{ t('about.statusLabel') }}</p>
          <h1 class="page-title">{{ t('about.title') }}</h1>
          <p class="page-lead">{{ t('about.lead') }}</p>
        </div>
      </div>
      <div class="about-hero-ornament" aria-hidden="true">
        <AppIcon name="sparkles" :size="64" />
      </div>
    </header>

    <section class="about-grid" :aria-busy="phase === 'loading'">
      <template v-if="phase === 'loading'">
        <p class="sr-only" role="status">{{ t('about.loading') }}</p>
        <div class="glass-surface about-bio skeleton-card" aria-hidden="true">
          <div class="skeleton skeleton-line skeleton-line--sm"></div>
          <div class="skeleton skeleton-line skeleton-line--xl"></div>
          <div class="skeleton skeleton-line"></div>
          <div class="skeleton skeleton-line skeleton-line--md"></div>
        </div>
        <div class="about-side">
          <div class="glass-surface about-side-card skeleton-card" aria-hidden="true">
            <div class="skeleton skeleton-line skeleton-line--sm"></div>
            <div class="skeleton skeleton-line skeleton-line--md"></div>
          </div>
          <div class="glass-surface about-side-card skeleton-card" aria-hidden="true">
            <div class="skeleton skeleton-line skeleton-line--sm"></div>
            <div class="skeleton skeleton-line skeleton-line--md"></div>
          </div>
        </div>
      </template>

      <StatePanel
        v-else-if="phase === 'error'"
        class="about-error"
        tone="error"
        icon="alert-circle"
        :title="t('about.error.title')"
        :description="errorMessage"
        :retry-label="t('common.retry')"
        @retry="load"
      />

      <template v-else>
        <article class="glass-surface about-bio">
          <div v-if="hasIntro" class="about-markdown">
            <MarkdownReader :source="intro" :locale="locale" />
          </div>
          <p v-else class="about-empty">{{ t('about.introEmpty') }}</p>
        </article>

        <aside class="about-side">
          <section class="glass-surface about-side-card" aria-labelledby="about-tech-heading">
            <h2 id="about-tech-heading" class="about-side-title">
              <AppIcon name="tag" :size="18" />
              <span>{{ t('about.techTitle') }}</span>
            </h2>
            <ul v-if="techStack.length > 0" class="about-tech-list">
              <li v-for="tech in techStack" :key="tech" class="about-tech-item">{{ tech }}</li>
            </ul>
            <p v-else class="about-empty about-empty--small">{{ t('about.techEmpty') }}</p>
          </section>

          <section class="glass-surface about-side-card" aria-labelledby="about-social-heading">
            <h2 id="about-social-heading" class="about-side-title">
              <AppIcon name="external-link" :size="18" />
              <span>{{ t('about.socialsTitle') }}</span>
            </h2>
            <ul v-if="socials.length > 0" class="about-social-list">
              <li v-for="(social, index) in socials" :key="`${index}-${social.url}`">
                <a
                  class="about-social-link"
                  :href="social.url"
                  target="_blank"
                  rel="noopener noreferrer"
                >
                  <span>{{ social.label }}</span>
                  <AppIcon name="external-link" :size="14" />
                  <span class="sr-only">{{ t('a11y.externalLink') }}</span>
                </a>
              </li>
            </ul>
            <p v-else class="about-empty about-empty--small">{{ t('about.socialsEmpty') }}</p>
          </section>
        </aside>
      </template>
    </section>
  </div>
</template>
