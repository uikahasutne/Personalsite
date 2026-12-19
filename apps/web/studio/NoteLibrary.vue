<script setup lang="ts">
import { computed, defineAsyncComponent, nextTick, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { groupNotes, studyLabels, type Study } from './notebooks';
import { author, section, type Post } from './edition';
const NotePage = defineAsyncComponent(() => import('./NotePage.vue'));
const props = defineProps<{ rows:Post[]; mode:string; phase:string; scene:string; still:boolean }>();
defineEmits<{retry:[]}>();
const route = useRoute();
const router = useRouter();
const live = computed(() => props.mode === 'api');
const notes = computed(() => props.rows.filter(p => section(p,props.mode) === 1));
const books = computed(() => groupNotes(notes.value,live.value));
const slug = computed(() => typeof route.query.note === 'string' ? route.query.note : '');
const current = computed(() => notes.value.find(p => p.slug === slug.value));
const query = ref('');
const filter = ref('');
const key = 'studio.study.' + (live.value?'api':'demo');
function load(): Record<string,Study> {
  try {
    const data = JSON.parse(localStorage.getItem(key) || '{}');
    if (data && typeof data === 'object' && !Array.isArray(data)) return data;
  } catch { /* Keep the session usable without storage. */ }
  return {};
}
const states = ref(load());
const temporary = ref(false);
function state(id:string):Study {
  const value = states.value[id];
  return value && Object.hasOwn(studyLabels,value) ? value : 'new';
}
function record(value:Study) {
  states.value = {...states.value,[slug.value]:value};
  try { localStorage.setItem(key,JSON.stringify(states.value)); }
  catch { temporary.value = true; }
}
const shown = computed(() => {
  const term = query.value.trim().toLowerCase();
  return books.value.map(book => ({
    ...book,items:book.items.filter(p => (!filter.value || state(p.slug) === filter.value)
      && [book.name,p.title,p.excerpt,p.markdown].some(t => t.toLowerCase().includes(term))),
  })).filter(b => b.items.length);
});
const studyCount = (items:Post[]) => items.filter(p => state(p.slug)==='done').length;
function target(note?:string) {
  return {path:'/d/notes',query:{...route.query,note}};
}
function open(id:string) {void router.push(target(id));}
const library = ref<HTMLElement>();
let lastOpened = '';
watch(slug, async (id,previous) => {
  if (!previous) lastOpened = id;
  await nextTick();
  if (!id && lastOpened) {
    const links = library.value?.querySelectorAll<HTMLElement>('.book');
    Array.from(links ?? []).find(link=>link.dataset.note===lastOpened)?.focus();
  }
});
watch(current, post => {
  if (route.path === '/d/notes') document.title = (post?.title ?? '笔记')+' · '+author.site;
}, {immediate:true});
</script>
<template>
  <NotePage
    v-if="current && phase==='ready'" :key="current.slug" :post="current" :notes="notes" :live="live"
    :still="still" :state="state(current.slug)" :temporary="temporary" @open="open" @record="record"
  />
  <main v-else ref="library" class="notebooks">
    <div class="study-image">
      <img :src="scene==='bay'?'/hill.png':'/desk.png'" alt="" />
      <div>
        <h1>笔记本</h1>
        <p v-if="notes.length">{{ books.length }} 本&emsp;{{ notes.length }} 篇笔记</p>
      </div>
    </div>
    <section class="volumes">
      <div v-if="phase==='loading'" role="status">正在打开书架…</div>
      <div v-else-if="phase==='error'" role="alert">笔记加载失败。<button @click="$emit('retry')">重试</button></div>
      <div v-else-if="slug" role="status">未找到这篇笔记。<RouterLink class="shelf-back" :to="target()">返回书架</RouterLink></div>
      <p v-else-if="!notes.length" role="status">暂无公开笔记</p>
      <template v-else>
        <div class="find">
          <label>
            <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="10" cy="10" r="7" /><path d="m15 15 6 6" /></svg>
            <input v-model="query" type="search" aria-label="搜索笔记" :placeholder="live?'搜索标题和摘要':'搜索笔记本、标题或正文'" />
          </label>
          <select v-model="filter" aria-label="筛选学习状态">
            <option value="">全部状态</option>
            <option v-for="(text,id) in studyLabels" :key="id" :value="id">{{ text }}</option>
          </select>
        </div>
        <div v-if="!shown.length" role="status">没有匹配的笔记。<button @click="query='';filter=''">清除筛选</button></div>
        <div class="books">
          <div v-for="book in shown" :key="book.name" class="volume">
            <RouterLink aria-current-value="false" :to="target(book.items[0]!.slug)" class="book" :data-note="book.items[0]!.slug" :style="{'--cloth':book.color}">
              <div class="binding">
                <img v-if="book.cover" :src="book.cover" alt="" />
                <h2 v-if="scene!=='window'">{{ book.name }}</h2>
              </div>
              <div class="index">
                <h2 v-if="scene==='window'">{{ book.name }}</h2>
                <span>{{ book.items.length }} 篇<span v-if="studyCount(book.items)">&emsp;已掌握 {{ studyCount(book.items) }} 篇</span></span>
                <time>{{ book.items[0]!.date }}</time>
              </div>
            </RouterLink>
            <div class="titles">
              <RouterLink v-for="item in book.items" :key="item.slug" aria-current-value="false" :to="target(item.slug)">{{ item.title }}</RouterLink>
            </div>
          </div>
        </div>
      </template>
    </section>
  </main>
</template>
<style scoped>
.notebooks {min-height:80svh}
.study-image {position:relative;isolation:isolate;color:#fff}
.study-image img,.study-image::after {position:absolute;inset:0;width:100%;height:100%;z-index:-2}
.study-image::after {content:'';background:linear-gradient(15deg,#081e2dd9,transparent 73%);z-index:-1}
.study-image p {color:inherit;font-size:15px;margin-top:12px}
.study-image>div {width:min(88%,1080px);margin:auto;padding:clamp(70px,6vw,96px) 0 30px}
h1 {font-size:clamp(34px,4vw,56px)}
.volumes {width:min(88%,1080px);margin:32px auto 86px}
.find,.find label,.index {display:flex;align-items:center;gap:12px}
.find {justify-content:space-between;border-bottom:1px solid var(--edge);margin-bottom:36px;padding-bottom:6px}
.find label {flex:1;min-width:0;color:var(--muted)}
.find input {width:100%;min-width:0;color:var(--ink);background:none;border:0;font:inherit}
.find input::placeholder {color:var(--muted)}
.find select {background:var(--paper)}
.books {display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:clamp(30px,6vw,92px)}
@media(min-width:961px){
  .bay .volumes, .bay .study-image>div {max-width:974px}
  .bay .binding {aspect-ratio:.9}
  .bay .volumes {margin-top:20px}
  .bay .find {margin-bottom:28px}
}
.volume {min-width:0}
.book {display:block}
.binding {position:relative;aspect-ratio:.84;margin:0 auto 24px;background:var(--cloth);color:#fffaf0;border-radius:3px 9px 9px 3px;box-shadow:inset 1px 0 #fff6,0 3px #ece3cf,0 4px var(--cloth),0 10px 18px #112e4024;overflow:hidden;transition:transform .28s}
.binding::before {content:'';position:absolute;inset:0 auto 0 0;width:8%;background:linear-gradient(90deg,#001c3540,#ffffff17 40%,#0002 86%,#0004);border-right:1px solid #fff3}
.binding img {width:100%;height:65%}
.binding h2 {position:absolute;bottom:11%;left:14%;font:normal clamp(21px,2vw,30px)/1.2 var(--title);letter-spacing:.1em}
.book:is(:hover,:focus-visible) .binding {transform:translateY(-5px)}
.index {justify-content:space-between;font-size:13px;color:var(--muted)}
time {font:14px Georgia}
.titles {margin-top:10px}
.titles a {display:block;white-space:nowrap;text-overflow:ellipsis;overflow:hidden;font-size:14px;padding:5px 0}
.window .notebooks {width:min(90%,1240px);margin:22px auto 80px;display:grid;grid-template-columns:40% minmax(0,1fr);gap:7%;align-items:start}
.window .study-image {height:clamp(520px,74svh,820px);display:flex;align-items:end;border-radius:12px;overflow:hidden}
.window .study-image>div {margin:0 auto;padding:44px 0}
.window .volumes {width:100%;margin:0}
.window .books {display:block}
.window .volume {position:relative;min-height:146px;padding:0 0 25px 140px;border-bottom:1px solid var(--edge);margin-bottom:26px}
.window .binding {position:absolute;left:0;top:0;width:100px;aspect-ratio:.82}
.window .binding img {height:88%}
.window .index {display:grid;grid-template-columns:auto 1fr;gap:4px 20px}
.window .index h2 {grid-column:1/-1;color:var(--ink);font-size:23px}
@media(max-width:960px) {
  .window .notebooks {display:block;margin-top:6px}
  .window .study-image {height:240px;margin-bottom:18px}
  .books {gap:24px}
  .index {flex-wrap:wrap;gap:4px}
  .binding h2 {font-size:19px}
}
@media(max-width:650px){
  .volumes {width:90%;margin-top:16px}
  .books {grid-template-columns:repeat(2,minmax(0,1fr));gap:24px 19px}
  .find {font-size:14px;margin-bottom:24px}
  .find label {gap:6px}
  .study-image>div {padding:74px 0 20px}
  .window .study-image {height:190px}
  .window .study-image>div {padding:22px 0}
  .binding {margin-bottom:17px}
  .binding h2 {font-size:clamp(15px,4.4vw,21px);letter-spacing:.03em}
  .window .volume {padding-left:100px;min-height:116px;margin-bottom:18px}
  .window .binding {width:79px}

  .window .index h2 {font-size:19px}
  .window .index {display:flex;align-items:start;gap:4px 10px}
  .window .index h2 {width:100%}
  .titles a {font-size:13px}
}
</style>
