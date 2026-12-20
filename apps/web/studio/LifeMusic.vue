<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue';
import { listMusic } from '../src/api/music';
import { getSettings } from '../src/api/settings';
import { usePlayerStore } from '../src/stores/player';

const props = defineProps<{ mode: string; still: boolean; active: boolean }>();
const player = usePlayerStore();
const audio = ref<HTMLAudioElement>();
const phase = ref<'loading' | 'ready' | 'error'>('loading');
const motion = ref(true);
const rotating = computed(
  () => props.active && !props.still && motion.value && !player.buffering && player.playback === 'playing',
);
const track = computed(() => player.currentTrack ?? player.playableTracks[0]);
const demo = computed(() => !['api', 'empty', 'loading'].includes(props.mode));
const page = ref(1);
const total = ref(0);
const loadingMore = ref(false);
const moreFailed = ref(false);
const pageSize = 20;
let release: (() => void) | undefined;

async function load(retried=false) {
  phase.value = 'loading';
  if (props.mode === 'loading') return;
  if (props.mode === 'error' && !retried) {
    phase.value = 'error';
    return;
  }
  if (demo.value) {
    player.setPlaylist([
      {
        id: 'demo',
        title: '午后，沿海线',
        artist: '演示曲',
        album: '海风来信',
        cover: '/desk.png',
        audioUrl: '/coast.wav',
        externalUrl: '',
      },
    ]);
  } else if (props.mode === 'api') {
    try {
      const settings = await getSettings();
      player.applySettings(settings.player);
      if (settings.player.enabled) {
        const result = await listMusic({ page: 1, size: pageSize });
        player.setPlaylist(result.items);
        page.value = result.page;
        total.value = result.total;
      }
    } catch {
      phase.value = 'error';
      return;
    }
  }
  phase.value = 'ready';
}

async function more() {
  if (loadingMore.value) return;
  loadingMore.value = true;
  moreFailed.value = false;
  try {
    const result = await listMusic({ page: page.value + 1, size: pageSize });
    player.setPlaylist([...player.tracks, ...result.items]);
    page.value = result.page;
    total.value = result.total;
  } catch {
    moreFailed.value = true;
  } finally {
    loadingMore.value = false;
  }
}

function play(item = track.value) {
  if (!item) return;
  if (player.currentTrack?.id !== item.id) void player.playTrack(item);
  else if (player.playback === 'error') player.retry();
  else player.togglePlay();
}

function time(seconds: number) {
  return Math.floor(seconds / 60) + ':' + String(Math.floor(seconds % 60)).padStart(2, '0');
}

function value(event: Event) {
  return Number((event.target as HTMLInputElement).value);
}

onMounted(() => {
  if (audio.value) release = player.bindAudio(audio.value);
  void load();
});
onUnmounted(() => release?.());
</script>

<template>
  <section class="life-music" aria-label="音乐">
    <audio ref="audio" preload="none" />

    <p v-if="phase === 'loading'" role="status">正在加载音乐…</p>
    <div v-else-if="phase === 'error'" class="music-message">
      <p role="alert">音乐加载失败</p>
      <button type="button" @click="load(true)">重新加载</button>
    </div>
    <p v-else-if="!player.enabled">音乐播放已关闭。</p>
    <p v-else-if="!player.tracks.length">还没有收藏曲目。</p>
    <template v-else>
      <div v-if="track" class="music-deck">
        <div class="music-art">
          <div class="vinyl" :class="{ rotating }" aria-hidden="true">
            <span class="vinyl-label">
              <img v-if="track.cover" :src="track.cover" alt="" />
            </span>
          </div>
          <img v-if="track.cover" :src="track.cover" alt="" />
          <div v-else class="cover-placeholder" aria-hidden="true">♫</div>
        </div>
        <div class="music-console">
          <p class="music-caption">{{ demo ? '演示曲目' : '随身听' }}</p>
          <h2>{{ track.title }}</h2>
          <p>{{ [track.artist, track.album].filter(Boolean).join(' · ') }}</p>
          <input
            type="range"
            aria-label="播放进度"
            min="0"
            step="0.1"
            :max="player.duration || 1"
            :value="player.currentTime"
            :disabled="!player.duration || player.playback === 'error'"
            @input="player.seek(value($event))"
          />
          <div class="music-time">
            <span>{{ time(player.currentTime) }}</span>
            <span>{{ time(player.duration) }}</span>
          </div>
          <div class="music-transport">
            <button type="button" :disabled="!player.currentTrack || !player.canPrev" @click="player.previous">上一首</button>
            <button class="music-play" type="button" @click="play()">
              {{ player.playback === 'error' ? '重试播放' : player.isPlaying ? '暂停' : '播放' }}
            </button>
            <button type="button" :disabled="!player.currentTrack || !player.canNext" @click="player.next">下一首</button>
          </div>
          <p v-if="player.playback === 'error'" role="alert">这首曲目暂时无法播放。</p>
          <p v-else-if="player.playback === 'loading' || player.buffering" role="status">正在缓冲…</p>
          <div class="music-options">
            <label>音量 <input type="range" min="0" max="100" :value="player.volume" @input="player.setVolume(value($event))" /></label>
            <label v-if="!still"><input v-model="motion" type="checkbox" /> 唱片转动</label>
          </div>
        </div>
      </div>
      <p v-else>当前收藏均需前往原站收听。</p>
      <section class="music-list" aria-labelledby="music-list-heading">
        <h2 id="music-list-heading">曲目</h2>
        <ol>
          <li v-for="item in player.tracks" :key="item.id" :class="{ selected: player.currentTrack?.id === item.id }">
            <div><strong>{{ item.title }}</strong><small>{{ [item.artist, item.album].filter(Boolean).join(' · ') }}</small></div>
            <button v-if="item.audioUrl" type="button" :aria-label="(player.currentTrack?.id === item.id && player.isPlaying ? '暂停 ' : '播放 ') + item.title" @click="play(item)">
              {{ player.currentTrack?.id === item.id && player.isPlaying ? '暂停' : '播放' }}
            </button>
            <a v-if="item.externalUrl" :href="item.externalUrl" target="_blank" rel="noopener noreferrer">原站</a>
            <small v-if="!item.audioUrl && !item.externalUrl">暂无音源</small>
          </li>
        </ol>
        <p v-if="moreFailed" role="alert">更多曲目加载失败。</p>
        <button v-if="player.tracks.length < total" type="button" :disabled="loadingMore" @click="more">
          {{ loadingMore ? '加载中…' : moreFailed ? '重新加载更多' : '加载更多' }}
        </button>
      </section>
    </template>
  </section>
</template>

<style scoped>
.life-music {
  width: min(100%,980px);
  margin-inline: auto;
  padding-block: 12px;
  color: var(--ink);
}
.music-console p, .music-time, small { color: var(--muted); }
.music-deck {
  display: grid;
  grid-template-columns: 1.15fr 1fr;
  align-items: center;
  gap: clamp(24px, 5vw, 64px);
  padding: 12px 0 32px;
  background: var(--paper);
}
.music-art { display: grid; align-items: center; isolation: isolate; }
.music-art > * { grid-area: 1 / 1; }
.music-art > img, .cover-placeholder {
  z-index: 1;
  width: 62%;
  aspect-ratio: 1;
  object-fit: cover;
  box-shadow: 5px 10px 22px #17151436;
}
.cover-placeholder {
  display: grid;
  place-items: center;
  font-size: 3rem;
  color: var(--paper);
  background: var(--accent);
}
.vinyl {
  justify-self: end;
  display: grid;
  place-items: center;
  width: 72%;
  aspect-ratio: 1;
  border-radius: 50%;
  background:
    conic-gradient(from 28deg, transparent, #fff4 10%, transparent 18%, transparent 52%, #fff3 61%, transparent 68%),
    repeating-radial-gradient(circle, #171a1a 0 2px, #252828 3px 4px);
  box-shadow: 4px 8px 22px #17151438;
  animation: music-spin 9s linear infinite paused;
}
.vinyl.rotating { animation-play-state: running; }
.vinyl-label {
  position: relative;
  width: 38%;
  aspect-ratio: 1;
  border-radius: 50%;
  overflow: hidden;
  background: linear-gradient(135deg, var(--accent) 40%, #f6e2bc 40% 54%, var(--accent) 54%);
  box-shadow: 0 0 0 2px #141616, 0 0 0 3px #ffffff38;
}
.vinyl-label img { width: 100%; height: 100%; object-fit: cover; }
.vinyl-label::after {
  content: '';
  position: absolute;
  inset: 0;
  background: radial-gradient(circle, #171a1a 0 7%, #f8e8ce 8% 10%, transparent 11% 62%, #fff9 63% 64%, transparent 65%);
}
@keyframes music-spin { to { transform: rotate(360deg); } }
@media (prefers-reduced-motion: reduce) {
  .vinyl { animation: none; }
  .music-options label:has([type='checkbox']) { display: none; }
}
.music-console { min-width: 0; overflow-wrap: anywhere; }
.music-caption { font-size: 0.85rem; }
.music-console h2 { margin: 0; font-size: clamp(1.7rem, 4vw, 3rem); }
.music-console > input { width: 100%; }
input { accent-color: var(--accent); }
.music-time, .music-transport, .music-options { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; }
.music-time { justify-content: space-between; font-variant-numeric: tabular-nums; font-size: 0.85rem; }
.music-transport { margin-top: 16px; }
.music-options { margin-top: 24px; }
.music-options label { display: inline-flex; align-items: center; gap: 8px; }
.music-options input[type='range'] { width: 90px; }
button {
  padding: 6px 12px;
  border: 1px solid var(--edge);
  border-radius: 3px;
  color: var(--ink);
  background: var(--paper);
  cursor: pointer;
}
button.music-play { background: var(--accent); color: var(--paper); border-color: transparent; }
button:disabled { opacity: 0.5; cursor: default; }
.music-list { margin-top: 36px; }
.music-list ol { margin: 0 0 16px; padding: 0; list-style: none; }
.music-list li {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px;
  border-block-end: 1px solid var(--edge);
}
.music-list li > div { flex: 1; min-width: 0; overflow-wrap: anywhere; }
.music-list small { display: block; }
.music-list .selected { box-shadow: inset 2px 0 var(--accent); background: var(--paper); }
.music-list a { color: var(--accent); white-space: nowrap; }
@media (max-width: 690px) {
  .life-music { width: 100%; }
  .music-deck { grid-template-columns: 1fr; }
  .music-art { width: min(100%, 380px); margin-inline: auto; }
}
</style>
