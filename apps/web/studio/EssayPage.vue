<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { MarkdownReader } from '@blog/markdown';
import '@blog/markdown/style.css';
import { coverFor, section, type Post } from './edition';
import ReadingTools from './ReadingTools.vue';
import { series } from './series';

const props = defineProps<{ post: Post; mode: string; still: boolean; back: string }>();
const toc = ref<{id:string;text:string}[]>([]);
const focus = ref(false);
const settings = ref(false);
const cover = computed(() => coverFor(props.post,props.mode));
const time = computed(() => Math.max(1,Math.ceil(props.post.markdown.length/420)));
const chapters = ref<Post[]>([]);
const group = props.mode === 'api' ? undefined : Object.entries(series).find(([,slugs]) => slugs.includes(props.post.slug));
const previous = ref(props.post.previous);
const next = ref(props.post.next);
if (props.mode !== 'api') {
  void import('./posts').then(({posts}) => {
    const entries = posts.filter(p => section(p,props.mode)===0);
    const index = entries.findIndex(p=>p.slug===props.post.slug);
    previous.value = entries[index - 1];
    next.value = entries[index + 1];
    if (group) chapters.value = group[1].flatMap(slug => entries.filter(p => p.slug===slug));
  });
}
function preference(name:string,min:number,max:number,initial:number) {
  const key = 'studio.reading.' + name;
  const value = Number(localStorage.getItem(key));
  const setting = ref(value >= min && value <= max ? value : initial);
  watch(setting, next => localStorage.setItem(key,String(next)));
  return setting;
}
const size = preference('size',15,23,18);
const leading = preference('leading',1.5,2.4,1.95);
const measure = preference('width',560,900,730);
function download() {
  const url = URL.createObjectURL(new Blob([props.post.markdown], {type:'text/markdown;charset=utf-8'}));
  const link = document.createElement('a');
  link.href = url;
  link.download = props.post.slug + '.md';
  link.click();
  setTimeout(()=>URL.revokeObjectURL(url),1000);
}
function printPage() { window.print(); }
</script>
<template>
  <main class="essay" :class="{focused:focus}" :style="{'--measure':measure+'px','--size':size+'px','--leading':leading}">
    <div class="mast" :class="{plain:!cover}">
      <img v-if="cover" :src="cover" alt="" />
      <div>
        <h1>{{ post.title }}</h1>
        <p>{{ [post.category,post.date,'约 '+time+' 分钟'].filter(Boolean).join('  ·  ') }}</p>
      </div>
    </div>
    <div class="sheet" :class="{serial:group}">
      <aside v-if="group" v-show="!focus" class="chapters">
        <h2>{{ group[0] }}</h2>
        <RouterLink
          v-for="item in chapters" :key="item.slug" :to="back+'&post='+encodeURIComponent(item.slug)"
          :aria-current-value="item.slug===post.slug?'page':'false'"
        >{{ item.title }}</RouterLink>
      </aside>
      <article>
        <div class="typeset">
          <button :aria-pressed="focus" @click="focus=!focus">{{ focus?'退出专注':'专注阅读' }}</button>
          <button aria-controls="font-controls" :aria-expanded="settings" @click="settings=!settings">排版设置</button>
          <button @click="download">下载原文</button>
          <button @click="printPage">打印</button>
        </div>
        <div v-show="settings" id="font-controls">
          <label>字号 {{ size }}<input v-model.number="size" type="range" min="15" max="23" /></label>
          <label>行距 {{ leading }}<input v-model.number="leading" type="range" min="1.5" max="2.4" step=".05" /></label>
          <label>宽度 {{ measure }}<input v-model.number="measure" type="range" min="560" max="900" step="10" /></label>
        </div>
        <div id="prose">
          <MarkdownReader :source="post.markdown" @toc="toc=$event" />
        </div>
        <div v-if="previous || next" class="adjacent">
          <RouterLink v-if="previous" aria-current-value="false" :to="back+'&post='+encodeURIComponent(previous.slug)"><small>上一篇</small>{{ previous.title }}</RouterLink>
          <RouterLink v-if="next" aria-current-value="false" :to="back+'&post='+encodeURIComponent(next.slug)"><small>下一篇</small>{{ next.title }}</RouterLink>
        </div>
        <RouterLink aria-current-value="false" class="back-link" :to="back">← 继续翻阅</RouterLink>
      </article>
      <aside v-show="!focus" class="reading-rail">
        <ReadingTools :slug="post.slug" :toc="toc" :still="still" />
      </aside>
    </div>
  </main>
</template>
<style scoped>
.sheet {
  display:grid;
  grid-template-columns:minmax(0,var(--measure)) 210px;
  align-items:start;
  justify-content:center;
  gap:clamp(26px,4vw,66px);
  width:min(90%,1360px);
  margin:40px auto 90px;
}
@media(min-width:1130px){
  .sheet.serial {grid-template-columns:180px minmax(0,var(--measure)) 200px;gap:3.5vw}
}
aside {position:sticky;top:32px;min-width:0}
.chapters h2 {font-size:17px;margin:9px 0 16px}
.chapters a {display:block;font-size:14px;line-height:1.7;padding:10px 0;color:var(--muted)}
.chapters a:is(:hover,[aria-current='page']) {color:var(--accent);font-weight:600}
article {min-width:0}
.focused .sheet {grid-template-columns:minmax(0,var(--measure))}
.typeset,#font-controls {display:flex;align-items:center;gap:clamp(14px,2vw,32px);flex-wrap:wrap;color:var(--muted);font-size:14px}
.typeset {border-bottom:1px solid var(--edge);padding-bottom:8px;margin-bottom:28px}
.typeset button[aria-pressed=true],.back-link {color:var(--accent)}
.back-link {display:block;margin-top:32px}
.adjacent {display:flex;gap:28px;border-top:1px solid var(--edge);margin-top:52px;padding-top:22px}
.adjacent a {flex:1}
.adjacent small {display:block;font-size:13px;margin-bottom:6px}
#font-controls {padding-bottom:22px}
input {display:block;width:120px;accent-color:var(--accent)}
#prose :deep(.md-reader) {font-size:var(--size);line-height:var(--leading);overflow-wrap:anywhere}
#prose :deep(.md-content p) {color:var(--ink)}
@media(max-width:1129px){
  .chapters {position:static;grid-column:1/-1;grid-row:2}
}
@media(max-width:850px){
  .sheet {display:flex;flex-direction:column;margin:22px auto 56px;gap:12px}
  .sheet>* {position:static;width:100%;max-width:var(--measure);margin:auto}
  .reading-rail {order:-1}
  .chapters {order:1;padding-top:18px;border-top:1px solid var(--edge)}
  .typeset {margin-bottom:20px}
}
@media print {
  .typeset,aside,.back-link,#font-controls,.adjacent {display:none}
  .sheet {display:block;margin:0;width:100%}
}
</style>
