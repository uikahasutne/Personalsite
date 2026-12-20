<script setup lang="ts">
import LifeJournal from './LifeJournal.vue';
import { computed, ref, watch } from 'vue';
import { GAME_STATUSES, listGames, type GamePlayStatus } from '../src/api/content';
import { COLLECTIONS_PAGE_SIZE, formatGameScore, formatHours, safeMediaUrl } from '../src/lib/content';

const props = defineProps<{ mode: string; kind: 'screen' | 'games' }>();

interface Entry {
  id: string;
  title: string;
  genre: string;
  status: GamePlayStatus;
  cover: string;
  review: string;
  description: string;
  score?: string;
  hours?: string;
}

const copy = {
  screen: {
    title: '追番影视',
    statuses: { WISHLIST: '想看', PLAYING: '在看', COMPLETED: '看完', PAUSED: '暂搁', DROPPED: '弃看' },
    tabs: ['动漫', '影视'],
  },
  games: {
    title: '游戏',
    statuses: { WISHLIST: '想玩', PLAYING: '在玩', COMPLETED: '通关', PAUSED: '暂搁', DROPPED: '弃玩' },
  },
  all: '全部',
  demo: '虚构示例',
  loading: '正在读取收藏…',
  error: '收藏暂时无法加载。',
  retry: '重试',
  unavailable: '追番影视尚未接入数据接口。',
  empty: '这里还没有收藏。',
  noMatch: '这个状态下暂无收藏。',
  review: '短评',
  noReview: '暂无短评',
  details: '查看详情',
};

const samples: Record<string, Entry[]> = {
  动漫: [
    { id: 'coast', title: '潮声邮局', genre: '动漫 · 原创故事', status: 'PLAYING', cover: '/hill.png', review: '信里的海比画面里的更近。', description: '在海边小镇，邮递员替旅人保管没寄出去的信。' },
    { id: 'cloud', title: '云上的夜班车', genre: '动漫 · 公路故事', status: 'COMPLETED', cover: '/train.png', review: '末班车靠站时，许多事情刚刚开始。', description: '一辆深夜列车从城里开向云层，沿途停靠无人写进地图的小站。' },
    { id: 'summer', title: '长夏标本', genre: '动漫 · 日常', status: 'WISHLIST', cover: '', review: '', description: '放暑假前的最后一堂课，三个同学约好去寻找同一种蝉。' },
  ],
  影视: [
    { id: 'window', title: '开向海边的窗', genre: '电影 · 剧情', status: 'COMPLETED', cover: '/desk.png', review: '屋里听见的每一声海浪，都像来自窗外。', description: '两姐妹回到祖母住过的房子，决定在那里度过一个周末。' },
    { id: 'station', title: '昨日的站牌', genre: '剧集 · 都市', status: 'WISHLIST', cover: '/train.png', review: '', description: '一家站前洗衣店收到了一件十年前就该被领走的外套。' },
  ],
  games: [
    { id: 'garden', title: '雨天栽培簿', genre: '经营模拟', status: 'PLAYING', cover: '/desk.png', review: '今天只做了一件事，把兰花挪去窗边。', description: '整理一间旧温室，记下植物和天气的变化。', hours: '12' },
    { id: 'lantern', title: '灯塔外一步', genre: '探索解谜', status: 'COMPLETED', cover: '/hill.png', review: '灯照不到的地方，也有值得去看一眼的东西。', description: '在潮汐涨落之间寻找离岛上的旧航标。', hours: '8.5' },
    { id: 'train', title: '夜车以北', genre: '叙事冒险', status: 'WISHLIST', cover: '', review: '', description: '在一趟穿过山间的夜车上，追寻未完成的旅程。' },
  ],
};

const category = ref(copy.screen.tabs[0] ?? '');
const filter = ref<GamePlayStatus | ''>('');
const records = ref<Entry[]>([]);
const broken = ref<Record<string, boolean>>({});
const phase = ref<'loading' | 'error' | 'ready' | 'unavailable'>('ready');
const attempt = ref(0);
const labels = computed(() => copy[props.kind]);

watch([() => props.kind, () => props.mode, attempt], async ([kind, mode], _, onCleanup) => {
  const controller = new AbortController();
  onCleanup(() => controller.abort());
  records.value = [];
  broken.value = {};
  filter.value = '';
  phase.value = 'ready';
  if (mode === 'loading' || (mode === 'error' && !attempt.value)) {
    phase.value = mode;
    return;
  }
  if (mode !== 'api') return;
  if (kind === 'screen') {
    phase.value = 'unavailable';
    return;
  }
  phase.value = 'loading';
  try {
    const entries: Entry[] = [];
    for (let page = 1; ; page += 1) {
      const result = await listGames({ page, size: COLLECTIONS_PAGE_SIZE }, { signal: controller.signal });
      if (controller.signal.aborted) return;
      entries.push(...result.items.map((game) => ({
        id: game.id,
        title: game.title,
        genre: '游戏',
        status: game.playStatus,
        cover: safeMediaUrl(game.cover),
        review: game.review,
        description: game.description,
        score: formatGameScore(game.rating),
        hours: formatHours(game.hours),
      })));
      if (!result.items.length || page * result.size >= result.total) break;
    }
    records.value = entries;
    phase.value = 'ready';
  } catch {
    if (!controller.signal.aborted) phase.value = 'error';
  }
}, { immediate: true });

const demo = computed(() => ['demo', 'long', 'error'].includes(props.mode));
const entries = computed(() => {
  if (!demo.value) return records.value;
  const list = samples[props.kind === 'games' ? 'games' : category.value] ?? [];
  if (props.mode !== 'long') return list;
  return list.map((entry, index) => index === 0 ? {
    ...entry,
    title: entry.title + '：写给第一次乘坐沿海慢车去看日出、又在到站之前睡着的旅人',
  } : entry);
});
const filtered = computed(() => entries.value.filter((entry) => !filter.value || entry.status === filter.value));

function chooseCategory(tab: string) {
  category.value = tab;
  filter.value = '';
}
</script>

<template>
  <section class="life-collection" :data-collection="kind" :aria-label="labels.title">
    <p v-if="demo" class="collection-demo">{{ copy.demo }}</p>
    <div v-if="kind === 'screen'" class="collection-categories" role="group" :aria-label="copy.screen.title">
      <button
        v-for="tab in copy.screen.tabs" :key="tab" type="button" :aria-pressed="tab === category"
        @click="chooseCategory(tab)"
      >
        {{ tab }}
      </button>
    </div>
    <LifeJournal :category="kind==='games'?'游戏':category" />
    <div v-if="phase === 'ready' && entries.length" class="collection-filters" role="group" aria-label="状态筛选">
      <button type="button" :aria-pressed="filter === ''" @click="filter = ''">{{ copy.all }}</button>
      <button
        v-for="status in GAME_STATUSES.filter(value=>entries.some(item=>item.status===value))" :key="status" type="button" :aria-pressed="filter === status"
        @click="filter = status"
      >
        {{ labels.statuses[status] }}
      </button>
    </div>
    <div v-if="phase !== 'ready' || !filtered.length" class="collection-state" role="status">
      <p v-if="phase === 'loading'">{{ copy.loading }}</p>
      <template v-else-if="phase === 'error'">
        <p>{{ copy.error }}</p>
        <button type="button" @click="attempt += 1">{{ copy.retry }}</button>
      </template>
      <p v-else-if="phase === 'unavailable'">{{ copy.unavailable }}</p>
      <p v-else>{{ filter ? copy.noMatch : copy.empty }}</p>
    </div>
    <div v-else class="collection-grid">
      <article v-for="entry in filtered" :key="entry.id" class="collection-card">
        <div class="collection-cover" aria-hidden="true">
          <img
            v-if="entry.cover && !broken[entry.id]" :src="entry.cover" alt="" loading="lazy"
            @error="broken[entry.id] = true"
          />
          <span v-else>{{ entry.title }}</span>
        </div>
        <div class="collection-body">
          <div class="collection-meta">
            <span>{{ entry.genre }}</span>
            <span>{{ labels.statuses[entry.status] }}</span>
          </div>
          <h2>{{ entry.title }}</h2>
          <p class="collection-review">{{ copy.review }} · {{ entry.review || copy.noReview }}</p>
          <details v-if="entry.description || entry.hours || entry.score">
            <summary>{{ copy.details }}</summary>
            <p v-if="entry.description">{{ entry.description }}</p>
            <p v-if="entry.hours || entry.score" class="collection-stats">
              <span v-if="entry.hours">{{ entry.hours }} 小时</span>
              <span v-if="entry.score">评分 {{ entry.score }}</span>
            </p>
          </details>
        </div>
      </article>
    </div>
  </section>
</template>

<style scoped>
.life-collection {
  color: var(--ink);
  padding-bottom:30px;
}
.collection-meta, .collection-state { color: var(--muted); margin: 0; }
.collection-demo {float:right;color:var(--muted);font-size:13px;line-height:44px}
.collection-categories, .collection-filters { display: flex; flex-wrap: wrap; gap: 8px; }
.collection-categories { margin-top: 22px; }
.collection-filters { margin-top: 16px; }
.life-collection button {
  background: transparent;
  border: 0;
  border-radius: 4px;
  color: var(--ink);
  cursor: pointer;
  padding: 7px 13px;
}
.life-collection button:hover,
.life-collection button[aria-pressed='true'] {
  background: color-mix(in srgb, var(--accent) 13%, transparent);
  color: var(--accent);
}
.collection-state {
  border-bottom: 1px solid var(--edge);
  min-height: 140px;
  padding-block: 36px;
}
.collection-grid {
  align-items: start;
  display: grid;
  gap: 22px;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 245px), 1fr));
  margin-top: 24px;
}
.collection-card {
  background: var(--paper);
  border: 0;
  min-width: 0;
  overflow: hidden;
}
.collection-cover {
  align-items: center;
  aspect-ratio: 1.25; border-radius:9px;
  background: linear-gradient(145deg, color-mix(in srgb, var(--accent) 21%, var(--paper)), var(--paper));
  display: flex;
  font-family: 'Noto Serif SC', 'Songti SC', serif;
  font-size: 1.45rem;
  justify-content: center;
  overflow: hidden;
}
.collection-cover img { display: block; height: 100%; object-fit: cover; width: 100%; }
.collection-cover span { display: block; overflow-wrap: anywhere; padding: 15px 24px; text-align: center; }
.collection-body { overflow-wrap: anywhere; padding: 16px 0; }
.collection-meta { display: flex; flex-wrap: wrap; font-size: .8rem; gap: 6px 18px; justify-content: space-between; }
.collection-body h2 { font-size: 1.3rem; margin: 12px 0; }
.collection-review { line-height: 1.7; margin: 0 0 14px; }
.collection-body details { margin-top:10px;border:0;padding:0; }
.collection-body summary { cursor: pointer; font-size: .85rem; }
.collection-body details p { font-size: .875rem; line-height: 1.7; }
.collection-stats { display: flex; flex-wrap: wrap; gap: 5px 18px; }
</style>
