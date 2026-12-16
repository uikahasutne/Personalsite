<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import MusicIcon from './MusicIcon.vue';
import { useMusicI18n } from '@/i18n/music';
import { DEFAULT_SETTINGS } from '@/lib/settings';
import { usePlayerStore } from '@/stores/player';
import { useSettingsStore } from '@/stores/settings';

// Registered once by App.vue outside RouterView. It owns the only <audio>
// element of the site, so route changes never recreate it or reset playback.

const { t } = useMusicI18n();
const settingsStore = useSettingsStore();
const player = usePlayerStore();

const audioEl = ref<HTMLAudioElement | null>(null);
let unbindAudio: (() => void) | null = null;

const sitePlayer = computed(() => settingsStore.settings?.player ?? DEFAULT_SETTINGS.player);

watch(
  sitePlayer,
  (next) => {
    player.applySettings(next);
  },
  { immediate: true },
);

onMounted(() => {
  if (audioEl.value) unbindAudio = player.bindAudio(audioEl.value);
});

onBeforeUnmount(() => {
  unbindAudio?.();
  unbindAudio = null;
});

const dockVisible = computed(
  () => player.enabled && player.currentTrack !== null,
);

const track = computed(() => player.currentTrack);
const showError = computed(() => player.playback === 'error');
const showLoading = computed(() => player.playback === 'loading');
const isPlaying = computed(() => player.playback === 'playing');
const progressMax = computed(() => (player.duration > 0 ? player.duration : 0));
const progressDisabled = computed(() => progressMax.value <= 0 || showError.value);
const volumeValue = computed(() => (player.muted ? 0 : player.volume));
const displayVolume = computed(() => (player.muted ? 0 : player.volume));

const errorMessage = computed(() => {
  const code = player.errorCode;
  switch (code) {
    case 'network':
      return t('music.player.error.network');
    case 'unsupported':
      return t('music.player.error.unsupported');
    case 'blocked':
      return t('music.player.error.blocked');
    case 'timeout':
      return t('music.player.error.timeout');
    default:
      return t('music.player.error.unknown');
  }
});

// Reserve page space equal to the dock's real height so the fixed bar never
// covers content on any viewport (including mobile).
const dockHeight = ref(0);
let resizeObserver: ResizeObserver | null = null;
const dockRef = ref<HTMLElement | null>(null);

function syncDockSpace(): void {
  const root = document.body;
  const height = dockVisible.value && dockRef.value ? Math.ceil(dockRef.value.getBoundingClientRect().height) : 0;
  dockHeight.value = height;
  if (height > 0) {
    root.dataset.musicDock = 'on';
    root.style.setProperty('--music-dock-height', `${height}px`);
  } else {
    delete root.dataset.musicDock;
    root.style.removeProperty('--music-dock-height');
  }
}

watch(
  dockVisible,
  () => {
    // Wait for v-show/layout, then measure on the next frame.
    window.requestAnimationFrame(syncDockSpace);
  },
  { flush: 'post' },
);

watch(
  () => player.playback,
  () => {
    window.requestAnimationFrame(syncDockSpace);
  },
);

onMounted(() => {
  if (typeof ResizeObserver !== 'undefined' && dockRef.value) {
    resizeObserver = new ResizeObserver(() => {
      syncDockSpace();
    });
    resizeObserver.observe(dockRef.value);
  }
  window.addEventListener('resize', syncDockSpace);
  syncDockSpace();
});

onBeforeUnmount(() => {
  resizeObserver?.disconnect();
  resizeObserver = null;
  window.removeEventListener('resize', syncDockSpace);
  delete document.body.dataset.musicDock;
  document.body.style.removeProperty('--music-dock-height');
});

function formatTime(value: number): string {
  if (!Number.isFinite(value) || value < 0) return '0:00';
  const total = Math.floor(value);
  const hours = Math.floor(total / 3600);
  const minutes = Math.floor((total % 3600) / 60);
  const seconds = total % 60;
  const pad = (n: number): string => String(n).padStart(2, '0');
  if (hours > 0) return `${hours}:${pad(minutes)}:${pad(seconds)}`;
  return `${minutes}:${pad(seconds)}`;
}

const currentTimeLabel = computed(() => formatTime(player.currentTime));
const durationLabel = computed(() => (player.duration > 0 ? formatTime(player.duration) : '--:--'));
const progressValueText = computed(() =>
  t('music.player.progressValue', { current: currentTimeLabel.value, total: durationLabel.value }),
);

function onSeek(event: Event): void {
  const input = event.target;
  if (!(input instanceof HTMLInputElement)) return;
  player.seek(Number(input.value));
}

function onVolume(event: Event): void {
  const input = event.target;
  if (!(input instanceof HTMLInputElement)) return;
  player.setVolume(Number(input.value));
}

function onToggle(): void {
  if (showError.value) {
    player.retry();
    return;
  }
  player.togglePlay();
}
</script>

<template>
  <div class="music-player-root">
    <audio ref="audioEl" preload="none" class="music-player-audio"></audio>

    <div
      v-show="dockVisible"
      ref="dockRef"
      class="music-player-dock"
      role="region"
      :aria-label="t('music.player.ariaLabel')"
      :aria-busy="showLoading ? 'true' : 'false'"
    >
      <div class="music-player-inner">
        <div class="music-player-track">
          <div class="music-player-cover" aria-hidden="true">
            <img v-if="track?.cover" :src="track.cover" alt="" />
            <span v-else class="music-player-cover-fallback">♪</span>
          </div>
          <div class="music-player-meta">
            <p class="music-player-title" :title="track?.title ?? ''">
              {{ track?.title || t('music.player.unknownTrack') }}
            </p>
            <p class="music-player-artist" :title="track?.artist ?? ''">
              {{ track?.artist || t('music.player.unknownArtist') }}
            </p>
          </div>
        </div>

        <div class="music-player-controls" role="group" :aria-label="t('music.player.ariaLabel')">
          <button
            type="button"
            class="music-player-btn music-player-skip"
            :disabled="!player.canPrev || showError"
            :aria-label="t('music.player.prevAria')"
            :title="t('music.player.prevAria')"
            @click="player.previous()"
          >
            <MusicIcon name="prev" :size="18" />
          </button>
          <button
            type="button"
            class="music-player-btn music-player-main"
            :class="{ 'is-error': showError }"
            :aria-label="showError ? t('music.player.retryAria') : isPlaying || showLoading ? t('music.player.pauseAria') : t('music.player.playAria')"
            :aria-pressed="isPlaying || showLoading ? 'true' : 'false'"
            @click="onToggle"
          >
            <span v-if="showLoading" class="music-player-spinner" aria-hidden="true"></span>
            <MusicIcon v-else-if="showError" name="refresh" :size="20" />
            <MusicIcon v-else-if="isPlaying" name="pause" :size="20" />
            <MusicIcon v-else name="play" :size="20" />
          </button>
          <button
            type="button"
            class="music-player-btn music-player-skip"
            :disabled="!player.canNext || showError"
            :aria-label="t('music.player.nextAria')"
            :title="t('music.player.nextAria')"
            @click="player.next()"
          >
            <MusicIcon name="next" :size="18" />
          </button>
        </div>

        <div class="music-player-progress">
          <span class="music-player-time" aria-hidden="true">{{ currentTimeLabel }}</span>
          <input
            type="range"
            class="music-player-range music-player-seek"
            min="0"
            :max="progressMax > 0 ? progressMax : 1"
            step="0.1"
            :value="progressMax > 0 ? Math.min(player.currentTime, progressMax) : 0"
            :disabled="progressDisabled"
            :aria-label="t('music.player.progressLabel')"
            :aria-valuetext="progressValueText"
            @input="onSeek"
          />
          <span class="music-player-time" aria-hidden="true">{{ durationLabel }}</span>
        </div>

        <div class="music-player-volume">
          <button
            type="button"
            class="music-player-btn music-player-mute"
            :aria-label="player.muted ? t('music.player.unmuteAria') : t('music.player.muteAria')"
            :title="player.muted ? t('music.player.unmuteAria') : t('music.player.muteAria')"
            :aria-pressed="player.muted ? 'true' : 'false'"
            @click="player.toggleMute()"
          >
            <MusicIcon :name="displayVolume === 0 ? 'volume-x' : 'volume-2'" :size="18" />
          </button>
          <input
            type="range"
            class="music-player-range music-player-volume-range"
            min="0"
            max="100"
            step="1"
            :value="volumeValue"
            :aria-label="t('music.player.volumeLabel')"
            :aria-valuetext="t('music.player.volumeValue', { value: displayVolume })"
            @input="onVolume"
          />
        </div>

        <p v-if="showError" class="music-player-status music-player-error" role="alert">
          <MusicIcon name="alert-circle" :size="16" />
          <span>{{ errorMessage }}</span>
        </p>
        <p v-else-if="showLoading" class="music-player-status music-player-loading sr-only" role="status" aria-live="polite">
          {{ t('music.player.loading') }}
        </p>
      </div>
    </div>
  </div>
</template>

<style scoped>
/* Reserve space at the end of the app shell equal to the docked player so the
   fixed bar never covers page content or the footer on any viewport. The rule
   only applies while a track is loaded (body[data-music-dock="on"]). */
:global(body[data-music-dock='on'] .site-shell) {
  padding-bottom: var(--music-dock-height, 0px);
}

.music-player-audio {
  display: none;
}

.music-player-dock {
  position: fixed;
  right: 0;
  bottom: 0;
  left: 0;
  z-index: 40;
  padding-bottom: env(safe-area-inset-bottom, 0px);
  border-top: 1px solid color-mix(in srgb, var(--edge) 78%, transparent);
  background: var(--glass-overlay, var(--glass));
  box-shadow: 0 -8px 28px color-mix(in srgb, var(--ink) 10%, transparent);
  -webkit-backdrop-filter: blur(var(--blur));
  backdrop-filter: blur(var(--blur));
  color: var(--ink);
}

.music-player-inner {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  grid-template-areas:
    'track controls'
    'progress progress'
    'volume volume'
    'status status';
  align-items: center;
  gap: 0.5rem 0.75rem;
  width: 100%;
  max-width: 72rem;
  margin: 0 auto;
  padding: 0.625rem 0.75rem;
}

.music-player-track {
  grid-area: track;
  display: flex;
  align-items: center;
  gap: 0.625rem;
  min-width: 0;
}

.music-player-cover {
  flex: none;
  width: 2.5rem;
  height: 2.5rem;
  overflow: hidden;
  border-radius: 0.625rem;
  background: color-mix(in srgb, var(--accent) 16%, var(--paper));
}

.music-player-cover img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.music-player-cover-fallback {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  color: color-mix(in srgb, var(--accent) 70%, var(--ink));
  font-family: var(--title);
  font-size: 1.125rem;
}

.music-player-meta {
  min-width: 0;
}

.music-player-title,
.music-player-artist {
  margin: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.music-player-title {
  font-family: var(--title);
  font-size: 0.9375rem;
  font-weight: 700;
  line-height: 1.4;
}

.music-player-artist {
  color: var(--muted);
  font-size: 0.875rem;
  line-height: 1.4;
}

.music-player-controls {
  grid-area: controls;
  display: inline-flex;
  align-items: center;
  gap: 0.25rem;
}

.music-player-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 2.75rem;
  height: 2.75rem;
  padding: 0;
  border: 1px solid transparent;
  border-radius: 999px;
  background: transparent;
  color: var(--ink);
  transition:
    background-color var(--motion-fast) ease,
    color var(--motion-fast) ease,
    border-color var(--motion-fast) ease;
}

.music-player-btn:hover:not(:disabled) {
  background: color-mix(in srgb, var(--accent) 12%, transparent);
}

.music-player-btn:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: 2px;
}

.music-player-btn:disabled {
  cursor: not-allowed;
  opacity: 0.42;
}

.music-player-main {
  color: var(--on-accent);
  background: var(--accent);
  box-shadow: 0 6px 16px color-mix(in srgb, var(--accent) 28%, transparent);
}

.music-player-main:hover:not(:disabled) {
  background: color-mix(in srgb, var(--accent) 88%, var(--ink));
}

.music-player-main.is-error {
  color: #fff;
  background: var(--danger);
  box-shadow: none;
}

:root[data-theme='dark'] .music-player-main.is-error {
  color: var(--on-accent);
}

.music-player-spinner {
  width: 1.125rem;
  height: 1.125rem;
  border: 2px solid currentColor;
  border-right-color: transparent;
  border-radius: 999px;
  animation: music-player-spin 0.8s linear infinite;
}

@keyframes music-player-spin {
  to {
    transform: rotate(360deg);
  }
}

.music-player-progress {
  grid-area: progress;
  display: flex;
  align-items: center;
  gap: 0.5rem;
  min-width: 0;
}

.music-player-time {
  flex: none;
  min-width: 2.75rem;
  color: var(--muted);
  font-family: var(--mono);
  font-size: 0.875rem;
  font-variant-numeric: tabular-nums;
  line-height: 1.4;
  text-align: center;
}

.music-player-range {
  flex: 1;
  min-width: 0;
  height: 1.5rem;
  margin: 0;
  accent-color: var(--accent);
  cursor: pointer;
}

.music-player-range:disabled {
  cursor: not-allowed;
  opacity: 0.5;
}

.music-player-range:focus-visible {
  outline: 3px solid var(--accent);
  outline-offset: 2px;
  border-radius: 0.25rem;
}

.music-player-volume {
  grid-area: volume;
  display: flex;
  align-items: center;
  gap: 0.25rem;
  min-width: 0;
}

.music-player-volume-range {
  flex: 1;
}

.music-player-status {
  grid-area: status;
  display: flex;
  align-items: flex-start;
  gap: 0.375rem;
  margin: 0;
  font-size: 0.875rem;
  line-height: 1.5;
}

.music-player-error {
  color: var(--danger);
}

.music-player-error svg {
  margin-top: 0.125rem;
}

@media (min-width: 48rem) {
  .music-player-inner {
    grid-template-columns: minmax(8rem, 1.1fr) auto minmax(8rem, 1.4fr) auto;
    grid-template-areas:
      'track controls progress volume'
      'status status status status';
    gap: 0.5rem 1rem;
    padding: 0.75rem 1rem;
  }

  .music-player-inner:not(:has(.music-player-status)) {
    padding-bottom: 0.75rem;
  }

  .music-player-cover {
    width: 3rem;
    height: 3rem;
  }

  .music-player-volume-range {
    flex: none;
    width: 5rem;
  }

  .music-player-status {
    padding-left: 4rem;
  }
}

@media (max-width: 47.99rem) {
  .music-player-inner {
    gap: 0.375rem 0.5rem;
    padding: 0.5rem 0.75rem 0.625rem;
  }

  .music-player-skip {
    width: 2.5rem;
    height: 2.5rem;
  }

  .music-player-volume-range {
    max-width: none;
  }
}

@media (prefers-reduced-motion: reduce) {
  .music-player-spinner {
    animation: none;
  }
}
</style>
