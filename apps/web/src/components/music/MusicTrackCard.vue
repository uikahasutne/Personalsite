<script setup lang="ts">
import { computed } from 'vue';
import type { MusicTrack } from '@/api/music';
import MusicIcon from './MusicIcon.vue';
import { useMusicI18n } from '@/i18n/music';

const props = withDefaults(
  defineProps<{
    track: MusicTrack;
    active?: boolean;
    loading?: boolean;
    playing?: boolean;
    error?: boolean;
    disabled?: boolean;
    busyLabel?: string;
  }>(),
  {
    active: false,
    loading: false,
    playing: false,
    error: false,
    disabled: false,
    busyLabel: '',
  },
);

const emit = defineEmits<{ toggle: []; link: [] }>();

const { t } = useMusicI18n();

function onMainAction(): void {
  if (props.disabled) return;
  emit('toggle');
}

const actionLabel = computed(() => {
  if (props.error) return t('music.track.retryAria', { title: props.track.title });
  if (props.active && (props.playing || props.loading)) return t('music.track.pauseAria', { title: props.track.title });
  if (props.disabled) return t('music.track.playDisabledAria', { title: props.track.title });
  return t('music.track.playAria', { title: props.track.title });
});

const actionText = computed(() => {
  if (props.error) return t('music.track.retry');
  if (props.active && (props.playing || props.loading)) return t('music.track.pause');
  return t('music.track.play');
});
</script>

<template>
  <article
    class="music-card"
    :class="{
      'is-active': active,
      'is-playing': active && playing,
      'is-error': error,
      'has-audio': track.audioUrl !== '',
    }"
  >
    <div class="music-card-cover">
      <img
        v-if="track.cover"
        :src="track.cover"
        :alt="t('music.track.coverAlt', { title: track.title })"
        loading="lazy"
        decoding="async"
      />
      <div v-else class="music-card-cover-fallback" role="img" :aria-label="t('music.track.coverFallback')">
        <span class="music-note" aria-hidden="true">♪</span>
        <span class="music-card-cover-caption" aria-hidden="true">{{ t('music.track.coverFallback') }}</span>
      </div>
      <span v-if="active && playing" class="music-card-badge">
        <span class="music-eq" aria-hidden="true">
          <span></span><span></span><span></span>
        </span>
        <span class="music-card-badge-text">{{ t('music.track.nowPlaying') }}</span>
      </span>
    </div>

    <div class="music-card-body">
      <div class="music-card-heading">
        <h2 class="music-card-title">{{ track.title }}</h2>
        <p class="music-card-artist">{{ track.artist }}</p>
      </div>
      <p v-if="track.album" class="music-card-album">{{ t('music.track.albumLabel', { album: track.album }) }}</p>

      <div class="music-card-actions">
        <button
          v-if="track.audioUrl"
          type="button"
          class="btn btn-primary btn-compact music-card-action"
          :class="{ 'is-error-action': error }"
          :disabled="disabled || loading"
          :aria-label="actionLabel"
          :aria-pressed="active && (playing || loading) ? 'true' : 'false'"
          :title="disabled ? t('music.track.playDisabledAria', { title: track.title }) : actionLabel"
          @click="onMainAction"
        >
          <span v-if="loading" class="music-spinner" aria-hidden="true"></span>
          <MusicIcon v-else-if="error" name="refresh" :size="16" />
          <MusicIcon v-else-if="active && playing" name="pause" :size="16" />
          <MusicIcon v-else name="play" :size="16" />
          <span>{{ busyLabel || actionText }}</span>
        </button>
        <span v-else class="music-card-hint">{{ t('music.track.externalOnly') }}</span>

        <a
          v-if="track.externalUrl"
          class="btn btn-secondary btn-compact music-card-action"
          :href="track.externalUrl"
          target="_blank"
          rel="noopener noreferrer"
          :aria-label="t('music.track.openExternalAria', { title: track.title })"
          @click="emit('link')"
        >
          <MusicIcon name="external-link" :size="16" />
          <span>{{ t('music.track.openExternal') }}</span>
        </a>
      </div>
    </div>
  </article>
</template>

<style scoped>
.music-card {
  position: relative;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  height: 100%;
  border: 1px solid color-mix(in srgb, var(--edge) 78%, transparent);
  border-radius: 1.25rem;
  background: color-mix(in srgb, var(--glass) 82%, transparent);
  box-shadow: var(--shadow);
  -webkit-backdrop-filter: blur(var(--blur));
  backdrop-filter: blur(var(--blur));
  transition:
    border-color var(--motion-base) ease,
    box-shadow var(--motion-base) ease,
    transform var(--motion-base) var(--ease-out);
}

.music-card.is-active {
  border-color: color-mix(in srgb, var(--accent) 62%, var(--edge));
  box-shadow:
    0 0 0 1px color-mix(in srgb, var(--accent) 34%, transparent),
    var(--shadow);
}

.music-card.is-error {
  border-color: var(--danger-edge);
}

:root[data-motion='on'] .music-card:hover {
  transform: translateY(-2px);
}

.music-card-cover {
  position: relative;
  aspect-ratio: 1 / 1;
  overflow: hidden;
  background: color-mix(in srgb, var(--accent) 14%, var(--paper));
}

.music-card-cover img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform var(--motion-slow) var(--ease-out);
}

:root[data-motion='on'] .music-card:hover .music-card-cover img {
  transform: scale(1.03);
}

.music-card-cover-fallback {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 0.5rem;
  width: 100%;
  height: 100%;
  color: color-mix(in srgb, var(--accent) 70%, var(--ink));
  background:
    radial-gradient(circle at 28% 24%, color-mix(in srgb, var(--accent) 34%, transparent), transparent 62%),
    radial-gradient(circle at 78% 80%, color-mix(in srgb, var(--accent) 22%, transparent), transparent 58%),
    color-mix(in srgb, var(--paper) 70%, var(--edge));
}

.music-note {
  font-family: var(--title);
  font-size: 2.5rem;
  line-height: 1;
}

.music-card-cover-caption {
  font-size: 0.875rem;
  letter-spacing: 0.04em;
  opacity: 0.85;
}

.music-card-badge {
  position: absolute;
  top: 0.75rem;
  left: 0.75rem;
  display: inline-flex;
  align-items: center;
  gap: 0.4rem;
  padding: 0.25rem 0.625rem;
  border-radius: 999px;
  background: color-mix(in srgb, var(--ink) 82%, transparent);
  color: #fff;
  font-size: 0.875rem;
  font-weight: 600;
  line-height: 1.5;
}

.music-eq {
  display: inline-flex;
  align-items: flex-end;
  gap: 2px;
  height: 0.75rem;
}

.music-eq span {
  display: block;
  width: 2px;
  height: 100%;
  border-radius: 1px;
  background: currentColor;
  transform-origin: bottom;
  animation: music-eq-bounce 0.9s ease-in-out infinite alternate;
}

.music-eq span:nth-child(2) {
  animation-delay: -0.3s;
}

.music-eq span:nth-child(3) {
  animation-delay: -0.55s;
}

@keyframes music-eq-bounce {
  from {
    transform: scaleY(0.3);
  }
  to {
    transform: scaleY(1);
  }
}

:root[data-motion='off'] .music-eq span {
  animation: none;
  transform: scaleY(0.7);
}

.music-card-body {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 0.5rem;
  padding: 1rem 1.125rem 1.125rem;
}

.music-card-heading {
  display: flex;
  flex-direction: column;
  gap: 0.125rem;
  min-width: 0;
}

.music-card-title {
  margin: 0;
  color: var(--ink);
  font-family: var(--title);
  font-size: 1.125rem;
  font-weight: 700;
  line-height: 1.4;
  overflow-wrap: anywhere;
}

.music-card-artist {
  margin: 0;
  color: var(--muted);
  font-size: 0.9375rem;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.music-card-album {
  margin: 0;
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.music-card-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.5rem;
  margin-top: auto;
  padding-top: 0.75rem;
}

.music-card-action {
  min-width: 0;
  text-decoration: none;
}

.music-card-action:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.music-card-action.is-error-action {
  color: #fff;
  background: var(--danger);
  box-shadow: none;
}

:root[data-theme='dark'] .music-card-action.is-error-action {
  color: var(--on-accent);
}

.music-card-hint {
  color: var(--muted);
  font-size: 0.875rem;
}

.music-spinner {
  width: 1rem;
  height: 1rem;
  border: 2px solid currentColor;
  border-right-color: transparent;
  border-radius: 999px;
  animation: music-spin 0.8s linear infinite;
}

@keyframes music-spin {
  to {
    transform: rotate(360deg);
  }
}

@media (prefers-reduced-motion: reduce) {
  .music-spinner {
    animation: none;
  }
}
</style>
