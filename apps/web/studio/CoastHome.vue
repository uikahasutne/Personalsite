<script setup lang="ts">
import { computed, watch, ref, nextTick, defineAsyncComponent } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { section, coverFor, author, type Post } from './edition';
import MonthIndex from './MonthIndex.vue';
import SideMusic from './SideMusic.vue';
import { getArticle } from '../src/api/articles';
const props = defineProps<{ still: boolean; tab: number; rows: Post[]; mode: string; phase: string }>();
const route = useRoute();
const router = useRouter();
const variant = computed(() => route.query.scene === 'bay' || route.query.scene === 'window');
defineEmits<{ retry: [] }>();
const Reader = defineAsyncComponent(async () => {
  await import('@blog/markdown/style.css');
  return (await import('@blog/markdown')).MarkdownReader;
});
const names = ['文章', '笔记', '生活'];

const date = ref('');
const selected = ref<Post>();
const sheet = ref<HTMLDialogElement>();
const error = ref(false);
const demo = computed(() => !['api', 'empty'].includes(props.mode));
const group = computed(() => props.rows.filter((p) => section(p, props.mode) === props.tab));
const localCategory = ref('');
const category = computed(() => {
  if (!variant.value) return localCategory.value;
  return props.tab === 0 && typeof route.query.category === 'string' ? route.query.category : '';
});
function categoryName(post: Post) {
  return variant.value ? post.category || '未分类' : post.category;
}
const categories = computed(() => [...new Set(group.value.map(categoryName).filter(Boolean))]);
const filtered = computed(() =>
  group.value.filter((p) => !category.value || categoryName(p) === category.value),
);
function filterBy(name: string) {
  if (variant.value) {
    void router.push({ query: { ...route.query, category: name || undefined } });
  } else {
    localCategory.value = name;
    date.value = '';
  }
}
function postHref(post: Post) {
  if (!variant.value) return route.path + '?mode=' + props.mode + '&post=' + post.slug;
  return router.resolve({ path: route.path, query: { ...route.query, mode: props.mode, post: post.slug } }).href;
}
function readPost(event: MouseEvent, post: Post) {
  if (variant.value && props.tab === 0) return;
  event.preventDefault();
  void openPost(post);
}
const visible = computed(() => filtered.value.filter((p) => !date.value || p.date === date.value));
watch(
  () => props.tab,
  () => {
    localCategory.value = '';
    date.value = '';
    sheet.value?.close();
  },
);
watch(category, () => (date.value = ''));
function jump(id: string) {
  document.getElementById(id)?.scrollIntoView({
    behavior: props.still ? 'instant' : 'smooth',
  });
}
async function pick(day: string) {
  date.value = day;
  await nextTick();
  jump('journal');
}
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
    <div id="journal" class="spread" :class="{ library: tab === 0 }">
      <aside v-if="tab !== 0" id="bio">
        <img :src="author.avatar" alt="" />
        <div>
          <h1>{{ author.name }}</h1>
          <p v-if="demo">{{ author.intro }}</p>
          <a :href="author.github">GitHub ↗</a>
        </div>
      </aside>
      <section class="column">
        <div v-if="tab === 0" class="categories">
          <h1>{{ names[0] }}</h1>
          <div v-if="categories.length" role="group" aria-label="按栏目筛选">
            <button
              v-for="name in ['', ...categories]"
              :key="name"
              :aria-pressed="category === name"
              @click="filterBy(name)"
            >
              {{ name || '全部' }}
            </button>
          </div>
        </div>
        <h1 v-else class="channel">{{ names[tab] }}</h1>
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
            :href="postHref(p)"
            @click.exact="readPost($event, p)"
          >
            <template v-if="tab === 0">
              <img v-if="coverFor(p, mode)" :src="coverFor(p, mode)" alt="" loading="lazy" />
              <div>
                <small>{{ p.category }}&emsp;<time>{{ p.date.replaceAll('-', ' . ') }}</time></small>
                <h2>{{ p.title }}</h2>
                <p>{{ p.excerpt }}</p>
              </div>
            </template>
            <template v-else>
              <time>{{ p.date.replaceAll('-', ' . ') }}</time>
              <div>
                <h2>{{ p.title }}</h2>
                <img v-if="tab !== 1 && p.cover" :src="p.cover" alt="" />
                <p v-if="tab !== 1">{{ p.excerpt }}</p>
              </div>
            </template></a>
        </div>
      </section>
      <aside id="utilities" class="rail">
        <MonthIndex
          :key="tab + category"
          :dates="filtered.map((p) => p.date)"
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
          <img
            v-if="tab === 0 && coverFor(selected, mode)"
            class="cover"
            :src="coverFor(selected, mode)"
            alt=""
          />
          <button v-if="error" @click="openPost(selected)">加载失败，重试</button>
          <Reader v-else-if="selected.markdown" :source="selected.markdown" />
          <p v-else>正在加载…</p>
        </article>
      </template>
    </dialog>
  </main>
</template>
<style scoped>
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
.channel {
  font-size: 26px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--edge);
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
}

.library {
  max-width: 1136px;
  grid-template-columns: minmax(0, 1fr) clamp(205px, 21vw, 260px);
  gap: clamp(32px, 5vw, 78px);
  padding-top: 48px;
}
.categories,
.categories > div {
  display: flex;
  align-items: center;
  gap: 20px;
  flex-wrap: wrap;
}
.categories {
  justify-content: space-between;
  gap: 8px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--ink);
}
.categories button {
  font-size: 14px;
  color: var(--muted);
}
.categories button[aria-pressed='true'] {
  color: var(--accent);
  font-weight: bold;
  text-decoration: underline;
  text-underline-offset: 7px;
  text-decoration-color: #dfa759;
  text-decoration-thickness: 2px;
}
.essays a {
  display: flex;
  align-items: center;
  gap: 4%;
  padding: 28px 0;
}
.essays a > div {
  min-width: 0;
}
.essays img {
  width: 36%;
  flex: none;
  aspect-ratio: 1.56;
  margin: 0;
  border-radius: 4px;
}
.essays h2 {
  font-size: clamp(21px, 1.8vw, 26px);
  line-height: 1.45;
  margin: 7px 0 10px;
}
.essays small {
  color: var(--accent);
}
.essays p {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
@media (max-width: 930px) {
  .essays a {
    display: block;
  }
  .essays img {
    width: 100%;
    aspect-ratio: 2.1;
    margin-bottom: 14px;
  }
  .library {
    padding-top: 28px;
  }
}
@media (max-width: 500px) {
  .categories {
    display: block;
    padding-bottom: 4px;
  }
  .categories > div {
    gap: 22px;
  }
  .essays a {
    padding: 22px 0;
  }
  .essays img {
    aspect-ratio: 1.8;
  }
  .essays p {
    -webkit-line-clamp: 3;
  }
}
</style>
