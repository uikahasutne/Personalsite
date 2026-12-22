<script setup lang="ts">
import { ref, onMounted, onUnmounted, computed } from 'vue';
import { usePlayerStore } from '../src/stores/player';
import { listMusic } from '../src/api/music';
import { publishedPostsOnly } from './edition';
import { site } from './site';
import { getSettings } from '../src/api/settings';
const props = defineProps<{ demo: boolean }>();
const player = usePlayerStore();
const audio = ref<HTMLAudioElement>();
const track = computed(() => player.currentTrack ?? player.playableTracks[0]);
const failed = ref(false);
let release: (() => void) | undefined;
async function load() {
  failed.value = false;
  if (props.demo && !publishedPostsOnly) {
    player.setPlaylist([
      {
        id: 'demo',
        artist: '演示曲',
        title: '午后，沿海线',
        album: '',
        cover: '/desk.png',
        audioUrl: '/coast.wav',
        externalUrl: '',
      },
    ]);
    return;
  }
  try {
    const settings = publishedPostsOnly ? site.value : await getSettings();
    if (!settings) return;
    player.applySettings(settings.player);
    if (settings.player.enabled) player.setPlaylist((await listMusic({ page: 1, size: 20 })).items);
  } catch {
    failed.value = true;
  }
}
function play() {
  if (player.playback === 'error') player.retry();
  else if (player.currentTrack) player.togglePlay();
  else if (track.value) void player.playTrack(track.value);
}
function time(t: number) {
  return Math.floor(t / 60) + ':' + String(Math.floor(t % 60)).padStart(2, '0');
}
onMounted(() => {
  release = player.bindAudio(audio.value!);
  void load();
});
onUnmounted(() => release?.());
</script>
<template>
  <section v-show="player.enabled" class="music">
    <audio ref="audio" preload="none" />
    <h3>随身听</h3>
    <button v-if="failed" @click="load">加载失败，重试</button>
    <template v-else-if="track">
      <div class="line">
        <img v-if="track.cover" :src="track.cover" alt="" />
        <div>
          <b>{{ track.title }}</b><small>{{ track.artist }}</small>
        </div>
        <button :aria-label="player.isPlaying ? '暂停' : '播放'" @click="play">
          <svg viewBox="0 0 24 24">
            <path v-if="player.isPlaying" d="M8 5v14M16 5v14" stroke-width="4" />
            <path v-else d="M7 4v16l13-8z" fill="currentColor" />
          </svg>
        </button>
      </div>
      <button v-if="player.playback === 'error'" @click="player.retry">播放失败，重试</button>
      <template v-else>
        <input
          type="range"
          aria-label="播放进度"
          :disabled="!player.duration"
          min="0"
          :max="player.duration || 1"
          :value="player.currentTime"
          @input="player.seek(Number(($event.target as HTMLInputElement).value))"
        />
        <small>{{ time(player.currentTime) }} / {{ time(player.duration) }}</small>
        <input
          aria-label="音量"
          type="range"
          min="0"
          max="100"
          :value="player.volume"
          @input="player.setVolume(Number(($event.target as HTMLInputElement).value))"
        />
      </template>
    </template>
    <p v-else>暂无可播放曲目</p>
  </section>
</template>
<style scoped>
.music {
  margin-top: 26px;
  border-top: 1px solid var(--edge);
  padding-top: 22px;
}
.line {
  display: flex;
  gap: 12px;
  align-items: center;
  margin: 18px 0 10px;
  font-size: 14px;
}
.line img {
  width: 50px;
  height: 50px;
  border-radius: 4px;
}
.line small {
  display: block;
  font-size: 12px;
}
.line button {
  margin-left: auto;
  display: grid;
  place-items: center;
  color: var(--accent);
  min-width: 34px;
}
input {
  width: 100%;
  margin: 0;
  accent-color: var(--accent);
  height: 14px;
  cursor: pointer;
}
input:last-child {
  float: right;
  width: 38%;
  margin-top: 8px;
}
</style>
