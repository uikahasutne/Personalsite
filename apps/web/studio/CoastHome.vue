<script setup lang="ts">
import { computed, ref, nextTick, defineAsyncComponent } from 'vue';
import { author, type Post } from './edition';
import MonthIndex from './MonthIndex.vue';
import SideMusic from './SideMusic.vue';
import { getArticle } from '../src/api/articles';
const props = defineProps<{ rows: Post[]; mode: string; phase: string }>();
defineEmits<{ retry: [] }>();
const Reader = defineAsyncComponent(async () => {
  await import('@blog/markdown/style.css');
  return (await import('@blog/markdown')).MarkdownReader;
});
const names = ['文章', '笔记', '生活'];
const tab = ref(0);
const date = ref('');
const selected = ref<Post>();
const sheet = ref<HTMLDialogElement>();
const error = ref(false);
const demo = computed(() => !['api', 'empty'].includes(props.mode));
function section(p: Post) {
  if (!demo.value) return p.category === '笔记' ? 1 : p.category === '生活' ? 2 : 0;
  if (
    ['cache-hit-rate', 'slow-query-notes', 'cursor-pagination', 'state-machine-testing'].includes(p.slug)
  )
    return 1;
  return [
    'seaside-desk',
    'markdown-render-pipeline',
    'film-and-screen',
    'slow-tea',
    'design-tokens',
  ].includes(p.slug)
    ? 0
    : 2;
}
const group = computed(() => props.rows.filter((p) => section(p) === tab.value));
const visible = computed(() => group.value.filter((p) => !date.value || p.date === date.value));
function choose(i: number) {
  tab.value = i;
  date.value = '';
}
function jump(id: string) {
  document
    .getElementById(id)
    ?.scrollIntoView({
      behavior: matchMedia('(prefers-reduced-motion:reduce)').matches ? 'instant' : 'smooth',
    });
}
async function pick(day: string) {
  date.value = day;
  await nextTick();
  jump('journal');
}
function navigate(i: number) {
  if (i === 0) return jump('app');
  if (i === 5) return jump('utilities');
  if (i === 4) return jump('bio');
  choose(i - 1);
  jump('journal');
}
defineExpose({ navigate });
let request = 0;
async function openPost(p: Post) {
  const id = ++request;
  selected.value = p;
  error.value = false;
  await nextTick();
  sheet.value?.showModal();
  if (sheet.value) sheet.value.scrollTop = 0;
  if (!p.markdown)
    try {
      const detail = await getArticle(p.slug);
      if (request === id) selected.value = { ...p, markdown: detail.markdown };
    } catch {
      if (request === id) error.value = true;
    }
}
</script>
<template>
  <main>
    <section class="scene">
      <img src="/hill.png" alt="推着自行车，在山坡上看海" />
      <button @click="jump('journal')">
        <span>{{ author.name }}</span><em>沿海手记</em><b>↓</b>
      </button>
    </section>
    <div id="journal" class="spread">
      <aside id="bio">
        <img :src="author.avatar" alt="" />
        <div>
          <h1>{{ author.name }}</h1>
          <p v-if="demo">{{ author.intro }}</p>
          <a :href="author.github">GitHub ↗</a>
        </div>
      </aside>
      <section class="column">
        <div class="channels" aria-label="栏目">
          <button v-for="(name, i) in names" :key="name" :aria-pressed="tab === i" @click="choose(i)">
            {{ name }}
          </button>
        </div>
        <button v-if="date" class="reset" @click="date = ''">{{ date }}&emsp;清除筛选 ×</button>
        <div v-if="phase === 'error'" role="alert">
          加载失败 <button @click="$emit('retry')">重试</button>
        </div>
        <p v-else-if="!visible.length" role="status">
          {{ phase === 'loading' ? '正在加载…' : '暂无' + names[tab] }}
        </p>
        <div v-else :class="['feed', ['essays', 'notes', 'days'][tab]]">
          <a
            v-for="p in visible"
            :key="p.slug"
            :href="'/d?mode=' + mode + '&post=' + p.slug"
            @click.exact.prevent="openPost(p)"
          >
            <time>{{ p.date.replaceAll('-', ' . ') }}</time>
            <div>
              <h2>{{ p.title }}</h2>
              <img v-if="tab !== 1 && p.cover" :src="p.cover" alt="" />
              <p v-if="tab !== 1">{{ p.excerpt }}</p>
            </div>
          </a>
        </div>
      </section>
      <aside id="utilities" class="rail">
        <MonthIndex
          :key="tab"
          :dates="group.map((p) => p.date)"
          :selected="date"
          @pick="pick"
        />
        <SideMusic :demo="demo" />
      </aside>
    </div>
    <dialog ref="sheet" aria-labelledby="read-title">
      <template v-if="selected">
        <button class="return" @click="sheet?.close()">← 返回{{ names[tab] }}</button>
        <article>
          <small>{{ selected.date }}</small>
          <h1 id="read-title">{{ selected.title }}</h1>
          <button v-if="error" @click="openPost(selected)">加载失败，重试</button>
          <Reader v-else-if="selected.markdown" :source="selected.markdown" />
          <p v-else>正在加载…</p>
        </article>
      </template>
    </dialog>
  </main>
</template>
<style scoped>
.scene span {
  font: italic 28px Georgia;
}
.scene em {
  font: 14px var(--title);
  letter-spacing: 0.35em;
}
.spread {
  width: min(92%, 1260px);
  margin: auto;
  display: grid;
  grid-template-columns: 18% minmax(0, 1fr) 22%;
  gap: 5%;
  align-items: start;
  min-height: 100svh;
  padding: 64px 0 100px;
}
#bio,
.rail {
  position: sticky;
  top: 36px;
  min-width: 0;
}
#bio img {
  width: 86px;
  margin-bottom: 20px;
}
#bio h1 {
  font: bold clamp(21px, 2vw, 30px) Georgia;
  letter-spacing: -0.04em;
}
#bio p {
  margin: 14px 0;
  font-size: 15px;
  max-width: 13em;
}
#bio a,
.reset,
.return {
  color: var(--accent);
}
.channels {
  display: flex;
  gap: 36px;
  border-bottom: 1px solid var(--edge);
}
.channels button {
  font: bold 23px var(--title);
  color: var(--muted);
  padding: 0 0 16px;
}
.channels [aria-pressed='true'] {
  border-bottom: 3px solid var(--accent);
  color: var(--ink);
}
.column > p {
  padding: 32px 0;
}
.feed a {
  display: block;
  padding: 30px 0;
  border-bottom: 1px solid var(--edge);
}
time {
  color: var(--muted);
  font: 14px Georgia;
  letter-spacing: 0.07em;
}
.feed h2 {
  margin: 8px 0 14px;
  font-size: clamp(23px, 2vw, 29px);
}
.feed img {
  width: 100%;
  aspect-ratio: 2.45;
  margin: 14px 0 18px;
}
.feed p {
  font-size: 15px;
  line-height: 1.95;
}
.notes a {
  display: grid;
  grid-template-columns: 108px 1fr;
  align-items: baseline;
}
.notes h2 {
  margin: 0;
  font-size: 20px;
}
.days {
  margin: 24px 0 0 6px;
  border-left: 1px solid var(--edge);
}
.days a {
  position: relative;
  padding: 6px 0 36px 26px;
  border: none;
}
.days a:before {
  content: '';
  position: absolute;
  width: 9px;
  height: 9px;
  background: var(--accent);
  border-radius: 50%;
  top: 16px;
  left: -5px;
}
.days img {
  aspect-ratio: 1.75;
}
.days h2 {
  font-size: 21px;
}
dialog {
  width: min(94vw, 830px);
  height: 92dvh;
  max-height: none;
  border: none;
  color: var(--ink);
  background: var(--paper);
  padding: 0 6%;
  overscroll-behavior: contain;
}
dialog::backdrop {
  background: #10233199;
}
.return {
  position: sticky;
  top: 0;
  background: var(--paper);
  width: 100%;
  text-align: left;
  padding: 14px 0;
  border-bottom: 1px solid var(--edge);
  z-index: 2;
}
article {
  padding: 36px 0;
}
article h1 {
  margin: 12px 0 24px;
}
@media (max-width: 1000px) {
  .spread {
    grid-template-columns: minmax(0, 1fr) 230px;
    gap: 32px 5%;
    padding-top: 36px;
  }
  #bio {
    grid-column: 1/-1;
    display: flex;
    gap: 18px;
    align-items: center;
    position: static;
  }
  #bio img {
    margin: 0;
    width: 68px;
  }
  #bio p {
    margin: 3px 0;
    max-width: none;
  }
}
@media (max-width: 700px) {
  .spread {
    width: 88%;
    display: flex;
    flex-direction: column;
    gap: 30px;
    padding-bottom: 44px;
  }
  .column,
  .rail {
    width: 100%;
    position: static;
  }
  .channels {
    gap: 32px;
  }
  .channels button {
    font-size: 21px;
  }
  .notes a {
    display: block;
    padding: 20px 0;
  }
  .notes h2 {
    margin-top: 6px;
  }
  .feed img {
    aspect-ratio: 1.7;
  }
  .rail {
    border-top: 1px solid var(--edge);
    padding-top: 20px;
  }
  .scene span {
    font-size: 22px;
  }
}
</style>

