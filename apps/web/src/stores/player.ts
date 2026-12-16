import { defineStore } from 'pinia';
import { computed, ref } from 'vue';
import type { MusicTrack } from '@/api/music';

export type PlaybackState = 'idle' | 'loading' | 'playing' | 'paused' | 'error';
export type PlaybackErrorCode = 'network' | 'unsupported' | 'blocked' | 'timeout' | 'unknown';

// A track that neither finishes loading nor starts playing within this window
// is treated as failed so the listener can retry instead of staring at a
// spinner forever (e.g. an unreachable external host).
export const LOAD_TIMEOUT_MS = 15000;
export const MIN_VOLUME = 0;
export const MAX_VOLUME = 100;
export const DEFAULT_VOLUME = 50;

function clampVolume(value: number): number {
  if (!Number.isFinite(value)) return DEFAULT_VOLUME;
  return Math.min(MAX_VOLUME, Math.max(MIN_VOLUME, Math.round(value)));
}

function isPlayable(track: MusicTrack): boolean {
  return track.audioUrl !== '';
}

function mediaErrorCode(el: HTMLAudioElement): PlaybackErrorCode {
  const code = el.error?.code;
  if (code === 2) return 'network';
  if (code === 3 || code === 4) return 'unsupported';
  return 'unknown';
}

/**
 * Global player state. The single <audio> element lives in GlobalPlayer.vue
 * (mounted outside RouterView) and registers itself here, so navigation never
 * recreates the element, resets currentTime or interrupts playback.
 *
 * Nothing is fetched or played until the visitor explicitly presses play:
 * `preload="none"` on the element and no `src` until the first request.
 */
export const usePlayerStore = defineStore('player', () => {
  const tracks = ref<MusicTrack[]>([]);
  const currentTrack = ref<MusicTrack | null>(null);
  const playback = ref<PlaybackState>('idle');
  const buffering = ref(false);
  const currentTime = ref(0);
  const duration = ref(0);
  const volume = ref(DEFAULT_VOLUME);
  const muted = ref(false);
  const errorCode = ref<PlaybackErrorCode | null>(null);
  // Mirrors site settings `player.enabled`; false stops playback and hides UI.
  const enabled = ref(true);

  let audio: HTMLAudioElement | null = null;
  let loadTimer: number | null = null;
  // Incremented whenever a new load starts or the current one is cancelled so
  // stale play() settlements never overwrite a newer state.
  let playToken = 0;
  let lastSiteVolume: number | null = null;

  const playableTracks = computed(() => tracks.value.filter(isPlayable));
  const currentIndex = computed(() => {
    const id = currentTrack.value?.id;
    if (id === undefined) return -1;
    return playableTracks.value.findIndex((track) => track.id === id);
  });
  const isPlaying = computed(() => playback.value === 'playing' || playback.value === 'loading');
  // A single playable track that is also the active one has no neighbour. When
  // the active track is not on the listed page, switching moves to the first
  // playable item of the page.
  const canSwitch = computed(
    () =>
      playableTracks.value.length > 0 &&
      !(playableTracks.value.length === 1 && currentIndex.value === 0),
  );
  const canNext = canSwitch;
  const canPrev = canSwitch;

  function clearLoadTimer(): void {
    if (loadTimer !== null) {
      window.clearTimeout(loadTimer);
      loadTimer = null;
    }
  }

  function startLoadTimer(token: number): void {
    clearLoadTimer();
    loadTimer = window.setTimeout(() => {
      loadTimer = null;
      if (token !== playToken) return;
      if (playback.value === 'loading' || playback.value === 'playing') {
        audio?.pause();
        fail('timeout');
      }
    }, LOAD_TIMEOUT_MS);
  }

  function fail(code: PlaybackErrorCode): void {
    clearLoadTimer();
    buffering.value = false;
    errorCode.value = code;
    playback.value = 'error';
  }

  function onPlaying(): void {
    clearLoadTimer();
    buffering.value = false;
    errorCode.value = null;
    playback.value = 'playing';
  }

  function onWaiting(): void {
    if (playback.value === 'playing') buffering.value = true;
  }

  function onCanPlay(): void {
    buffering.value = false;
  }

  function onPause(): void {
    if (playback.value === 'playing') playback.value = 'paused';
  }

  function onTimeUpdate(): void {
    if (!audio) return;
    currentTime.value = Number.isFinite(audio.currentTime) ? audio.currentTime : 0;
  }

  function onDurationChange(): void {
    if (!audio) return;
    const next = audio.duration;
    duration.value = Number.isFinite(next) && next > 0 ? next : 0;
  }

  function onEnded(): void {
    const next = adjacentTrack(1, false);
    if (next) {
      void playTrack(next);
      return;
    }
    clearLoadTimer();
    buffering.value = false;
    currentTime.value = duration.value;
    playback.value = 'paused';
  }

  function onError(): void {
    const el = audio;
    if (!el) return;
    // Errors without a source (e.g. after removeAttribute in stop()) are not failures.
    if (!el.getAttribute('src')) return;
    if (!currentTrack.value || !currentTrack.value.audioUrl) return;
    if (playback.value === 'idle') return;
    fail(mediaErrorCode(el));
  }

  function bindAudio(el: HTMLAudioElement): () => void {
    audio = el;
    el.volume = volume.value / 100;
    el.muted = muted.value;
    el.addEventListener('playing', onPlaying);
    el.addEventListener('waiting', onWaiting);
    el.addEventListener('canplay', onCanPlay);
    el.addEventListener('pause', onPause);
    el.addEventListener('timeupdate', onTimeUpdate);
    el.addEventListener('durationchange', onDurationChange);
    el.addEventListener('ended', onEnded);
    el.addEventListener('error', onError);

    return () => {
      el.removeEventListener('playing', onPlaying);
      el.removeEventListener('waiting', onWaiting);
      el.removeEventListener('canplay', onCanPlay);
      el.removeEventListener('pause', onPause);
      el.removeEventListener('timeupdate', onTimeUpdate);
      el.removeEventListener('durationchange', onDurationChange);
      el.removeEventListener('ended', onEnded);
      el.removeEventListener('error', onError);
      playToken += 1;
      clearLoadTimer();
      el.pause();
      if (audio === el) audio = null;
    };
  }

  function setPlaylist(next: MusicTrack[]): void {
    tracks.value = next;
    // Refresh the active track reference so it reflects the latest server data.
    const current = currentTrack.value;
    if (!current) return;
    const updated = next.find((track) => track.id === current.id);
    if (updated) currentTrack.value = updated;
  }

  async function playTrack(track: MusicTrack): Promise<void> {
    if (!enabled.value || !track.audioUrl) return;
    const el = audio;
    if (!el) return;
    const token = ++playToken;
    clearLoadTimer();
    currentTrack.value = track;
    errorCode.value = null;
    buffering.value = false;

    if (el.getAttribute('src') !== track.audioUrl) {
      el.src = track.audioUrl;
      currentTime.value = 0;
      duration.value = 0;
      el.load();
    } else if (el.ended) {
      el.currentTime = 0;
      currentTime.value = 0;
    }

    playback.value = 'loading';
    startLoadTimer(token);
    try {
      await el.play();
      if (token !== playToken) return;
      // The 'playing' event normally fires first; settle state either way.
      onPlaying();
    } catch (error) {
      if (token !== playToken) return;
      // A media error event may already have moved the state to 'error'.
      if ((playback.value as PlaybackState) === 'error') return;
      const name = error instanceof DOMException ? error.name : '';
      if (name === 'AbortError') return;
      if (name === 'NotAllowedError') fail('blocked');
      else if (name === 'NotSupportedError') fail('unsupported');
      else fail('unknown');
    }
  }

  function pause(): void {
    const el = audio;
    playToken += 1;
    clearLoadTimer();
    buffering.value = false;
    if (el) el.pause();
    if (playback.value === 'playing' || playback.value === 'loading') {
      playback.value = 'paused';
    }
  }

  function togglePlay(): void {
    if (!enabled.value) return;
    const track = currentTrack.value;
    if (!track) return;
    if (playback.value === 'playing' || playback.value === 'loading') {
      pause();
      return;
    }
    void playTrack(track);
  }

  function retry(): void {
    if (!enabled.value) return;
    const track = currentTrack.value;
    if (!track || !track.audioUrl) return;
    const el = audio;
    if (el) el.removeAttribute('src');
    void playTrack(track);
  }

  function adjacentTrack(step: 1 | -1, wrap: boolean): MusicTrack | null {
    const list = playableTracks.value;
    if (list.length === 0) return null;
    let index = currentIndex.value;
    if (index === -1) {
      // Active track is not on this page: move to the first playable item.
      return list[0] ?? null;
    }
    index += step;
    if (index < 0) {
      if (!wrap) return null;
      index = list.length - 1;
    } else if (index >= list.length) {
      if (!wrap) return null;
      index = 0;
    }
    return list[index] ?? null;
  }

  function next(): void {
    if (!enabled.value) return;
    const track = adjacentTrack(1, true);
    if (track) void playTrack(track);
  }

  function previous(): void {
    if (!enabled.value) return;
    const track = adjacentTrack(-1, true);
    if (track) void playTrack(track);
  }

  function seek(seconds: number): void {
    const el = audio;
    if (!el || playback.value === 'error') return;
    if (!currentTrack.value) return;
    const limit = duration.value > 0 ? duration.value : 0;
    const target = Math.min(limit, Math.max(0, Number.isFinite(seconds) ? seconds : 0));
    if (limit <= 0) return;
    try {
      el.currentTime = target;
      currentTime.value = target;
    } catch {
      // Seeking before the media is seekable is ignored by the browser.
    }
  }

  function setVolume(value: number): void {
    const next = clampVolume(value);
    volume.value = next;
    if (audio) audio.volume = next / 100;
    if (next > 0 && muted.value) {
      muted.value = false;
      if (audio) audio.muted = false;
    }
  }

  function toggleMute(): void {
    muted.value = !muted.value;
    if (audio) audio.muted = muted.value;
  }

  function stop(): void {
    const el = audio;
    playToken += 1;
    clearLoadTimer();
    buffering.value = false;
    if (el) {
      el.pause();
      el.removeAttribute('src');
      el.load();
    }
    playback.value = 'idle';
    errorCode.value = null;
    currentTime.value = 0;
    duration.value = 0;
  }

  /**
   * Apply public site settings. The configured volume acts as the initial
   * volume and is re-applied whenever the saved setting itself changes, while a
   * visitor's own adjustment survives ordinary navigation re-reads.
   */
  function applySettings(player: { enabled: boolean; volume: number }): void {
    enabled.value = player.enabled;
    if (player.volume !== lastSiteVolume) {
      lastSiteVolume = player.volume;
      setVolume(player.volume);
    }
    if (!player.enabled) {
      stop();
      currentTrack.value = null;
    }
  }

  return {
    tracks,
    currentTrack,
    playback,
    buffering,
    currentTime,
    duration,
    volume,
    muted,
    errorCode,
    enabled,
    playableTracks,
    isPlaying,
    canNext,
    canPrev,
    bindAudio,
    setPlaylist,
    playTrack,
    pause,
    togglePlay,
    retry,
    next,
    previous,
    seek,
    setVolume,
    toggleMute,
    stop,
    applySettings,
  };
});
