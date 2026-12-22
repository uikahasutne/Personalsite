<script setup lang="ts">
import { computed, defineAsyncComponent, nextTick, onUnmounted, ref, watch } from 'vue';
import { listMoments, MOMENT_MAX_IMAGES } from '../src/api/content';
import { safeMediaUrl } from '../src/lib/content';
import { publishedPostsOnly, read, section } from './edition';
import { useRoute } from 'vue-router';
import MonthIndex from './MonthIndex.vue';
const Reader = defineAsyncComponent(async () => {
  await import('@blog/markdown/style.css');
  return (await import('@blog/markdown')).MarkdownReader;
});
const props = defineProps<{mode:string}>();
type Entry = {id:string;date:string;title:string;text:string;images:string[];body:string};
const route = useRoute();
const entries = ref<Entry[]>([]);
const phase = ref('loading');
const filter = ref('');
const page = ref(0);
const more = ref(false);
const abort = new AbortController();
onUnmounted(()=>abort.abort());
async function load(retry=false) {
  phase.value='loading';
  if (props.mode==='loading') return;
  try {
    if (publishedPostsOnly) {
      const moments: {id:string;publishedAt:string;createdAt:string;text:string;images:string[]}[] =
        await (await fetch('/moments.json',{signal:abort.signal})).json();
      entries.value = moments.map(m=>({
        id:m.id,date:(m.publishedAt || m.createdAt).slice(0,10),title:'',body:'',text:m.text,images:m.images,
      }));
    } else if (props.mode==='api') {
      const data = await listMoments({page:page.value+1,size:12},{signal:abort.signal});
      entries.value.push(...data.items.map(m=>({
        id:m.id,date:(m.publishedAt||m.createdAt).slice(0,10),title:'',body:'',text:m.text,
        images:m.images.slice(0,MOMENT_MAX_IMAGES).map(safeMediaUrl).filter(Boolean),
      })));
      page.value=data.page;
      more.value=data.items.length>0 && entries.value.length<data.total;
    } else {
      const rows = await read(props.mode,'',retry);
      entries.value=rows.filter(p=>section(p,props.mode)===2).map(p=>({
        id:p.slug,date:p.date,title:p.title,text:p.excerpt,body:p.markdown,
        images:p.cover?[p.cover]:p.slug==='forty-minutes-on-tram'?['/train.png']:[],
      }));
    }
    phase.value='ready';
    if (page.value<=1) await openTarget();
  } catch {phase.value='error';}
}

const months = computed(()=>[...new Set(entries.value.map(p=>p.date.slice(0,7)))]);
const visible = computed(()=>entries.value.filter(p=>p.date.startsWith(filter.value)));
const selected = ref<Entry>();
const dialog = ref<HTMLDialogElement>();
const index = ref(0);
async function openTarget(){
  const target=entries.value.find(p=>p.id===route.query.entry);
  if(target){
    filter.value='';
    await show(target);
  }else dialog.value?.close();
}
watch(()=>route.query.entry,openTarget);
async function show(entry:Entry, at=-1) {
  selected.value=entry;
  index.value=at;
  await nextTick();
  dialog.value?.showModal();
  dialog.value?.scrollTo(0,0);
}
function step(n:number){
  const length=selected.value?.images.length??0;
  if (index.value>=0 && length) index.value=(index.value+n+length)%length;
}
const calendar = ref(false);
const start = ref<HTMLElement>();
function pick(value:string){
  calendar.value=false;
  filter.value=value;
  if (start.value && start.value.getBoundingClientRect().top<0) start.value.scrollIntoView();
}
void load();
</script>
<template>
  <div ref="start" class="timeline">
    <aside v-if="entries.length">
      <button class="calendar-toggle" :aria-expanded="calendar" @click="calendar=!calendar">{{ calendar?'收起日历':'按日期查找' }}</button>
      <MonthIndex v-if="calendar" class="expanded" :dates="entries.map(p=>p.date)" :selected="filter" @pick="pick" />
      <template v-else>
        <img class="room" src="/desk.png" alt="" />
        <div class="months" role="group" aria-label="月份">
          <button :aria-pressed="!filter" @click="pick('')">全部</button>
          <button v-for="m in months" :key="m" :aria-pressed="filter===m" @click="pick(m)">{{ m.replace('-', ' 年 ') }} 月</button>
        </div>
      </template>
      <button v-if="filter" class="clear" @click="pick('')">{{ filter }}&emsp;清除筛选 ×</button>
    </aside>
    <div class="stream">
      <article v-for="item in visible" :key="item.id">
        <time :datetime="item.date"><b>{{ item.date.slice(8) }}</b>{{ item.date.slice(0,7).replace('-',' / ') }}</time>
        <div class="letter">
          <h2 v-if="item.title">
            <button @click="show(item)">{{ item.title }}</button>
          </h2>
          <Reader v-if="item.text && (publishedPostsOnly || mode==='api')" :source="item.text" />
          <p v-else>{{ item.text }}</p>
          <div v-if="item.images.length" class="prints" :class="{single:item.images.length===1}">
            <button v-for="(image,i) in item.images" :key="i" :aria-label="'查看图片 '+(i+1)" @click="show(item,i)">
              <img :src="image" loading="lazy" alt="" />
            </button>
          </div>
          <button v-if="item.body" class="full" @click="show(item)">阅读全文 ↗</button>
        </div>
      </article>
      <p v-if="phase==='loading'" role="status">正在加载动态…</p>
      <div v-else-if="phase==='error'" role="alert">动态加载失败。<button @click="load(true)">重试</button></div>
      <p v-else-if="!entries.length" role="status">暂无公开动态</p>
      <button v-else-if="more" @click="load()">载入更早的动态</button>
    </div>
    <dialog ref="dialog" :aria-label="index<0?'动态全文':'查看图片'" @keydown.left="step(-1)" @keydown.right="step(1)" @close="selected=undefined">
      <template v-if="selected">
        <div class="controls">
          <span>{{ selected.date }}</span>
          <template v-if="index>=0 && selected.images.length>1">
            <button @click="step(-1)">上一张</button>
            <button @click="step(1)">下一张</button>
          </template>
          <button autofocus @click="dialog?.close()">关闭 ×</button>
        </div>
        <img v-if="index>=0" class="zoom" :src="selected.images[index]" :alt="selected.title" />
        <div v-else class="text">
          <h2>{{ selected.title }}</h2>
          <Reader v-if="selected.body" :source="selected.body" />
          <Reader v-else :source="selected.text" />
        </div>
      </template>
    </dialog>
  </div>
</template>
<style scoped>
.timeline {display:grid;grid-template-columns:minmax(0,1fr) 260px;gap:7%;align-items:start}
aside {grid-column:2;grid-row:1;position:sticky;top:30px;min-width:0}
.calendar-toggle {color:var(--accent);font-size:14px}
.clear,.full {font-size:14px;color:var(--accent)}
.stream {grid-column:1;grid-row:1;min-width:0}
article {display:grid;grid-template-columns:84px minmax(0,1fr);gap:26px;position:relative}
time {font:14px Georgia;color:var(--muted);text-align:right;padding-right:14px}
time b {display:block;color:var(--accent);font-size:38px;font-weight:400;margin-bottom:4px}
.letter {border-left:1px solid var(--edge);position:relative;padding:0 0 44px 36px;min-width:0}
.letter::before {content:'';position:absolute;top:17px;left:-4px;width:7px;height:7px;border-radius:50%;background:var(--accent);box-shadow:0 0 0 5px var(--paper)}
h2 {font-size:clamp(22px,2vw,29px);margin-bottom:8px}
h2 button {text-align:left;overflow-wrap:anywhere;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden}
.letter :deep(.md-reader) {width:100%;min-width:0;overflow-wrap:anywhere}
.letter :deep(.md-content img) {max-width:100%;height:auto;border-radius:8px}
.letter p {line-height:1.95;white-space:pre-wrap;color:var(--ink)}
.prints {display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:8px;margin:20px 0 4px}
.prints button {overflow:hidden;border-radius:7px;aspect-ratio:1}
.prints img {width:100%;height:100%;transition:scale .35s}
.prints button:hover img {scale:1.025}
.single {grid-template-columns:1fr}
.single button {aspect-ratio:2.18}
.window .timeline {grid-template-columns:30% minmax(0,1fr);gap:8%}
.window aside {grid-column:1}
.window .stream {grid-column:2}
.room {width:100%;aspect-ratio:.94;border-radius:10px;object-position:57% center}
.months {margin-top:18px}
.months button {display:block;width:100%;text-align:left;border-bottom:1px solid var(--edge);font-size:15px}
.months button[aria-pressed=true] {color:var(--accent);font-weight:bold}
.window article {display:block;padding-bottom:32px;margin-bottom:38px;border-bottom:1px solid var(--edge)}
.window time {display:flex;align-items:baseline;gap:10px;text-align:left}
.window time b {font-style:italic;font-size:28px}
.window .letter {padding:0;border:0;display:flex;flex-direction:column;align-items:start}
.window .letter::before {display:none}
.window .prints {width:100%;order:-1;margin:14px 0 22px;padding:8px;background:#fffcf6;box-shadow:0 4px 14px #492b161f}
.window .prints button {border-radius:0}
.window .single button {aspect-ratio:2}
dialog {padding:0;border:0;color:var(--ink);background:var(--paper);border-radius:12px;width:min(92vw,820px);max-height:88svh}
dialog::backdrop {background:#081823b8}
.controls {display:flex;align-items:center;position:sticky;top:0;background:var(--paper);padding:8px 5%;gap:12px;z-index:2;font-size:14px}
.controls span {margin-right:auto}
.text {padding:18px 7% 48px}
.text h2 {margin-bottom:22px}
.zoom {width:100%;object-fit:contain;max-height:74svh}
@media(max-width:960px){
  .timeline {gap:4%;grid-template-columns:minmax(0,1fr) 220px}
  article {gap:4px;grid-template-columns:70px minmax(0,1fr)}
  .letter {padding-left:20px}
  time {padding-right:10px;font-size:12px}
}
@media(max-width:740px){
  .timeline,.window .timeline {display:flex;flex-direction:column;gap:24px}
  aside,.stream {width:100%;position:static}
  aside :deep(.month-index) {margin:auto}
  .calendar-toggle {display:inline-block;margin-right:16px;color:var(--accent);font-size:14px}
  aside :deep(.month-index:not(.expanded)) {display:none}
  aside {order:0}
  .window aside {order:0}
  .room {display:none}
  .months {margin:0;display:flex;gap:18px;overflow:auto}
  .months button {width:auto;white-space:nowrap;font-size:13px}
  article {display:block}
  time {display:flex;gap:10px;align-items:baseline}
  time b {font-size:26px}
  .letter {padding:0 0 32px;border:0}
  .letter::before {display:none}
  .letter p {font-size:15px}
  .window .prints {margin:8px 0 16px}
}
</style>
