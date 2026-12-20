<script setup lang="ts">
import { onActivated, computed, onMounted, onUnmounted, ref } from 'vue';
import { listArchives, listArticles, type ArchiveMonth, type Summary } from '../src/api/articles';
import { listMoments, listProjects } from '../src/api/content';
import { author } from './edition';

const emit = defineEmits<{ open: [section: 'write' | 'theme'] }>();
const orderKey='studio.overview.layout';
const widgets=['最新文章','发布日历','本机草稿'];
const order=ref([0,1,2]);
const dragging=ref(-1);
const warning=ref('');
const drafts=ref<{id:string;title:string;updatedAt:number}[]>([]);
onActivated(()=>{
  try {
    const saved=JSON.parse(localStorage.getItem(orderKey)??'null');
    if(Array.isArray(saved)&&saved.length===3&&order.value.every(i=>saved.includes(i)))order.value=saved;
    const records=JSON.parse(localStorage.getItem('personalsite:studio:drafts:v8')??'[]');
    if(Array.isArray(records))drafts.value=records.filter(item=>typeof item?.title==='string').slice(0,5);
  }catch{warning.value='无法读取本机布局和草稿。'}
});
function move(id:number,to:number){
  const from=order.value.indexOf(id);
  if(from<0||to<0||to>=order.value.length)return;
  order.value.splice(from,1);
  order.value.splice(to,0,id);
  dragging.value=-1;
  try{localStorage.setItem(orderKey,JSON.stringify(order.value))}
  catch{warning.value='布局仅在当前页面有效。'}
}
const copy = {
  welcome: '欢迎回到工作台', introduction: '查看站点的公开内容和发布记录。',
  write: '去写作', theme: '去主题', articles: '已发布文章', projects: '公开项目',
  moments: '公开动态', recent: '最近发布', calendar: '更新日历', calendarHint: '按月统计文章发布数量',
  noArticles: '发布第一篇文章后，它会出现在这里。', loading: '正在读取站点内容…',
  failed: '部分内容暂时无法读取。', retry: '重新加载', noArchive: '发布文章后，日历会显示对应月份。',
  previous: '上一年', next: '下一年', count: '篇',
};
const counts = ref<Record<'articles' | 'projects' | 'moments', number | null>>({
  articles: null, projects: null, moments: null,
});
const recent = ref<Summary[] | null>(null);
const archives = ref<ArchiveMonth[] | null>(null);
const loading = ref(true);
const failed = ref(false);
const currentYear = new Date().getFullYear();
const year = ref(currentYear);
const earliestYear = computed(() => Math.min(currentYear, ...(archives.value ?? []).map(
  (archive) => Number(archive.month.slice(0, 4)),
)));
const latestYear = computed(() => Math.max(currentYear, ...(archives.value ?? []).map(
  (archive) => Number(archive.month.slice(0, 4)),
)));
const calendar = computed(() => {
  const totals = new Map(archives.value?.map((archive) => [archive.month, archive.articleCount]));
  return Array.from({ length: 12 }, (_, i) => ({
    month: i + 1,
    total: totals.get(`${year.value}-${String(i + 1).padStart(2, '0')}`) ?? 0,
  }));
});
const dateFormat = new Intl.DateTimeFormat('zh-CN', { dateStyle: 'medium' });
const controller = new AbortController();

async function load() {
  loading.value = true;
  failed.value = false;
  const options = { signal: controller.signal };
  const results = await Promise.allSettled([
    listArticles({ size: 5 }, options),
    listProjects({ size: 1 }, options),
    listMoments({ size: 1 }, options),
    listArchives(options),
  ] as const);
  if (controller.signal.aborted) return;

  const [articles, projects, moments, months] = results;
  if (articles.status === 'fulfilled') {
    counts.value.articles = articles.value.total;
    recent.value = articles.value.items;
  }
  if (projects.status === 'fulfilled') counts.value.projects = projects.value.total;
  if (moments.status === 'fulfilled') counts.value.moments = moments.value.total;
  if (months.status === 'fulfilled') archives.value = months.value;
  failed.value = results.some((result) => result.status === 'rejected');
  loading.value = false;
}

function articleDate(article: Summary) {
  const date = new Date(article.publishedAt ?? article.updatedAt);
  return Number.isNaN(date.getTime()) ? '' : dateFormat.format(date);
}

onMounted(load);
onUnmounted(() => controller.abort());
</script>

<template>
  <div class="overview">
    <section class="welcome">
      <div class="welcome-copy">
        <p class="signature">{{ author.name }} · {{ author.site }}</p>
        <h1>{{ copy.welcome }}</h1>
        <p>{{ copy.introduction }}</p>
        <div class="actions">
          <button class="primary" type="button" @click="emit('open', 'write')">{{ copy.write }}</button>
          <button type="button" @click="emit('open', 'theme')">{{ copy.theme }}</button>
        </div>
      </div>
    </section>

    <dl class="stats">
      <div v-for="(total, key) in counts" :key="key" class="panel stat">
        <dt>{{ copy[key] }}</dt>
        <dd>{{ total ?? '—' }}</dd>
      </div>
    </dl>

    <p v-if="loading" class="muted" role="status">{{ copy.loading }}</p>
    <div v-else-if="failed" class="notice" role="status">
      <span>{{ copy.failed }}</span>
      <button type="button" @click="load">{{ copy.retry }}</button>
    </div>

    <p v-if="warning" role="status">{{ warning }}</p>
    <div class="details">
      <section v-for="(id,i) in order" :key="id" class="panel" @dragover.prevent @drop.prevent="move(dragging,i)">
        <div class="sort">
          <span draggable="true" title="拖动排列模块" @dragstart="dragging=id" @dragend="dragging=-1">⠿</span>
          <button :aria-label="'前移'+widgets[id]" :disabled="!i" @click="move(id,i-1)">←</button>
          <button :aria-label="'后移'+widgets[id]" :disabled="i===order.length-1" @click="move(id,i+1)">→</button>
        </div>
        <template v-if="id===0">
          <h2>{{ copy.recent }}</h2>
          <ul v-if="recent?.length" class="recent">
            <li v-for="article in recent" :key="article.id">
              <a :href="`/d/articles?mode=api&post=${encodeURIComponent(article.slug)}`">{{ article.title }}</a>
              <time v-if="articleDate(article)" :datetime="article.publishedAt ?? article.updatedAt">
                {{ articleDate(article) }}
              </time>
            </li>
          </ul>
          <p v-else-if="recent" class="muted">{{ copy.noArticles }}</p>
          <p v-else class="muted">—</p>
        </template>
        <template v-else-if="id===1">
          <h2>{{ copy.calendar }}</h2>
          <p class="muted">{{ copy.calendarHint }}</p>
          <template v-if="archives?.length">
            <div class="year">
              <button type="button" :aria-label="copy.previous" :disabled="year <= earliestYear" @click="year--">‹</button>
              <strong aria-live="polite">{{ year }}</strong>
              <button type="button" :aria-label="copy.next" :disabled="year >= latestYear" @click="year++">›</button>
            </div>
            <ol class="months">
              <li v-for="{ month, total } in calendar" :key="month" :class="{ active: total > 0 }">
                <span>{{ month }}月</span>
                <strong>{{ total }} {{ copy.count }}</strong>
              </li>
            </ol>
          </template>
          <p v-else-if="archives" class="muted">{{ copy.noArchive }}</p>
          <p v-else class="muted">—</p>
        </template>
        <template v-else>
          <h2>本机草稿</h2>
          <ul v-if="drafts.length" class="recent">
            <li v-for="draft in drafts" :key="draft.id"><span>{{ draft.title||'未命名草稿' }}</span><time>{{ new Date(draft.updatedAt).toLocaleDateString() }}</time></li>
          </ul>
          <p v-else class="muted">当前浏览器暂无草稿。</p>
          <button @click="emit('open','write')">进入稿件 →</button>
        </template>
      </section>
    </div>
  </div>
</template>

<style scoped>
.sort {display:flex;align-items:center;margin-bottom:12px;gap:6px}
.sort span {cursor:grab;color:#668077;font-size:20px;margin-right:auto;user-select:none}
.sort button {width:32px;height:32px;color:#286355}
.details .panel {min-width:0;overflow-wrap:anywhere}

.overview { color: #253832; max-width: 1200px; margin-inline: auto; }
.welcome {
  min-height: 252px;
  display: flex;
  align-items: center;
  border-radius: 16px;
  background: linear-gradient(90deg, rgb(15 42 36 / 94%), rgb(15 42 36 / 68%) 65%, rgb(15 42 36 / 14%)),
    url('/desk.png') 53% 48% / cover #214c41;
  color: white;
}
.welcome-copy { padding: clamp(20px, 4vw, 52px); }
.signature { font-size: 13px; font-weight: 600; }
h1 { font-size: clamp(26px, 4vw, 40px); margin: 8px 0; }
h2 { margin: 0; font-size: 19px; }
.actions, .notice, .year { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; }
.actions { margin-top: 24px; }
button {
  cursor: pointer;
  border: 1px solid #c7d7d0;
  background: #fff;
  color: #286355;
  border-radius: 7px;
  padding: 8px 13px;
  font: inherit;
  font-weight: 600;
}
button:hover:not(:disabled) { background: #eaf3ef; }
button:disabled { cursor: default; opacity: .45; }
.primary { background: #286355; color: white; }
.primary:hover { background: #1c5145; }
.stats, .details { display: grid; gap: 14px; margin: 16px 0; }
.stats { grid-template-columns: repeat(3, minmax(0, 1fr)); }
.details { grid-template-columns: repeat(auto-fit, minmax(min(100%, 300px), 1fr)); }
.panel { padding: clamp(12px, 2vw, 22px); border: 1px solid #e0e8e3; border-radius: 12px; min-width: 0; }
.stat dt, .muted, time { color: #526963; }
.stat dd { margin: 5px 0 0; color: #286355; font-weight: 700; font-size: clamp(22px, 3vw, 32px); }
.recent, .months { margin: 12px 0 0; padding: 0; list-style: none; }
.recent li {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: 5px 14px;
  padding: 11px 0;
  border-bottom: 1px solid #e0e8e3;
  overflow-wrap: anywhere;
}
.recent a { color: #286355; }
time { font-size: 12px; }
.year { justify-content: space-between; }
.months { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 6px; }
.months li { text-align: center; padding: 8px 2px; background: #f5f7f6; border-radius: 6px; }
.months strong { display: block; font-size: 12px; }
.months .active { background: #deeee6; color: #24574b; }
.notice { color: #6f3b22; }
</style>
