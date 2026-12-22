<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRoute } from 'vue-router';
import PostTags from './PostTags.vue';
import StudioMarkdown from './StudioMarkdown.vue';
import '@blog/markdown/style.css';
import { getArticle } from '../src/api/articles';
import type { Post } from './edition';
import { groupNotes, readingThemes, loadNoteTheme, notebookText, type NoteTheme } from './notebooks';
import ChapterOutline from './ChapterOutline.vue';
import ReadingTools from './ReadingTools.vue';
import ReadingSettings from './ReadingSettings.vue';
import { useReadingPreferences } from './readingPreferences';
import NoteGraph from './NoteGraph.vue';

const props = defineProps<{post:Post;notes:Post[];live:boolean;still:boolean}>();
defineEmits<{open:[id:string]}>();
const route = useRoute();
const books = computed(()=>groupNotes(props.notes,props.live));
const book = computed(()=>books.value.find(b=>b.items.some(p=>p.slug===props.post.slug)));
const source = ref(props.post.markdown);
const failed = ref(false);
const toc = ref<{id:string;text:string;level:number}[]>([]);
const active = ref('');
const tools = ref<InstanceType<typeof ReadingTools>>();
const expanded = ref(false);
const focused = ref(false);
const theme = ref(loadNoteTheme());
const themeTemporary = ref(false);
function applyTheme(event:Event) {
  theme.value = (event.target as HTMLSelectElement).value as NoteTheme;
  try { localStorage.setItem('studio.noteTheme',theme.value); }
  catch { themeTemporary.value = true; }
}
const { size, leading, measure } = useReadingPreferences();
async function load() {
  failed.value = false;
  try {
    source.value = (await getArticle(props.post.slug)).markdown;
    if (!source.value) failed.value = true;
  } catch { failed.value = true; }
}
onMounted(()=>{if (props.live && !source.value) void load();});
</script>
<template>
  <main class="note-page" :data-reading="theme" :class="{focused}" :style="{'--measure':measure+'px','--size':size+'px','--leading':leading}">
    <div class="actions">
      <RouterLink aria-current-value="false" class="shelf-back" :to="{path:'/d/notes',query:{...route.query,note:undefined,book:book?.name}}">← 返回{{ book?.name || '书架' }}</RouterLink>
      <select :value="theme" :aria-label="notebookText.theme" @change="applyTheme">
        <option v-for="(label,id) in readingThemes" :key="id" :value="id">{{ label }}</option>
      </select>
      <button v-if="!focused" class="toggle" :aria-expanded="expanded" @click="expanded=!expanded">笔记目录</button>
      <button :aria-pressed="focused" @click="focused=!focused">{{ focused?'退出专注':'专注阅读' }}</button>
    </div>
    <div class="workspace">
      <aside v-if="!focused" class="tree" :class="{expanded}">
        <div v-for="b in books" :key="b.name">
          <h2><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 3h15v18H4zM8 3v18M11 8h5" /></svg><RouterLink :to="{path:'/d/notes',query:{...route.query,note:undefined,book:b.name}}">{{ b.name }}</RouterLink></h2>
          <RouterLink
            v-for="item in b.items" :key="item.slug" :to="{path:'/d/notes',query:{...route.query,note:item.slug}}"
            :aria-current-value="post.slug===item.slug?'page':'false'"
          >{{ item.title }}</RouterLink>
        </div>
      </aside>
      <article>
        <div class="byline">
          <span>{{ book?.name }}&emsp;{{ post.date }}</span>
        </div>
        <small v-if="themeTemporary" role="status">{{ notebookText.temporary }}</small>
        <h1>{{ post.title }}</h1>
        <img v-if="post.cover" class="note-cover" :src="post.cover" alt="" />
        <PostTags :tags="post.tags" />
        <p v-if="failed" role="alert">正文加载失败。<button @click="load">重试</button></p>
        <p v-else-if="!source" role="status">正在加载正文…</p>
        <div v-else id="prose">
          <StudioMarkdown :source="source" @toc="toc=$event" />
        </div>
      </article>
      <aside v-show="!focused" class="related">
        <ChapterOutline :toc="toc" :active="active" :visible="!focused" label="本篇目录" @jump="tools?.jump($event)" />
        <NoteGraph :live="live" :notes="notes" :slug="post.slug" @open="$emit('open',$event)" />
      </aside>
    </div>
    <ReadingTools v-if="source && !failed" ref="tools" :slug="post.slug" :toc="toc" :still="still" @section="active=$event">
      <ReadingSettings v-model:size="size" v-model:leading="leading" v-model:measure="measure" />
    </ReadingTools>
  </main>
</template>
<style scoped>
.actions{flex-wrap:wrap}
.actions select{min-width:72px;max-width:100%;padding:0 6px}
.note-page[data-reading=paper]{--paper:#fcf6e9;--ink:#403224;--accent:#874b20;--muted:#745c42;--edge:#d5c5a6}
.note-page[data-reading=paper] article{background:repeating-linear-gradient(transparent 0 calc(var(--size) * var(--leading) - 1px),#a4773621 0 calc(var(--size) * var(--leading)));font-family:Georgia,STSong,SimSun,serif}
.note-page[data-reading=manga]{--paper:#fffbfc;--ink:#32283b;--muted:#72556b;--accent:#a73057;--edge:#e7bcce}
.note-page[data-reading=manga] h1{padding:16px;border:2px solid var(--ink);box-shadow:5px 5px var(--accent);background:radial-gradient(#ae5b8230 1px,transparent 1px) 0 0 / 6px 6px;font-weight:850}
.note-page[data-reading=library]{--paper:#f7f5e9;--ink:#193d34;--muted:#576a5d;--accent:#446143;--edge:#b4c5ab}
.note-page[data-reading=library] h1{text-align:center;letter-spacing:.06em;font-family:Georgia,KaiTi,serif;padding:12px 0;border-block:3px double var(--accent)}
.note-page[data-reading=library] article{font-family:Georgia,STSong,serif}
:global([data-theme=dark] .note-page[data-reading=paper]){--paper:#2e2821;--ink:#f5e7d1;--accent:#eec798;--muted:#d2bc9d;--edge:#5c5040}
:global([data-theme=dark] .note-page[data-reading=manga]){--paper:#2c2431;--ink:#f6e4f0;--accent:#ff9abb;--muted:#dbb9d4;--edge:#744260}
:global([data-theme=dark] .note-page[data-reading=library]){--paper:#142e27;--ink:#ecedd9;--accent:#e3c58a;--muted:#bdd1be;--edge:#3f6654}
.note-page:not([data-reading=study]){background:var(--paper);color:var(--ink);box-shadow:0 0 0 100vmax var(--paper)}
.note-page:not([data-reading=study]) :is(article,h1,h2){overflow-wrap:anywhere}

.note-page {width:min(92%,1440px);margin:16px auto 76px}
.actions,.byline,h2 {display:flex;flex-wrap:wrap;align-items:center;gap:12px}
.actions {padding-bottom:10px;border-bottom:1px solid var(--edge);margin-bottom:32px;font-size:14px}
.shelf-back {margin-right:auto;color:var(--accent)}
.actions .toggle {display:none}
.workspace {display:grid;grid-template-columns:minmax(176px,18%) minmax(0,1fr) minmax(210px,19%);gap:4%;align-items:start}
.focused .workspace {display:block}
article {width:100%;max-width:var(--measure);min-width:0;margin:auto}
.byline {justify-content:space-between;color:var(--muted);font-size:14px}
select {background:var(--paper);color:var(--accent);min-height:36px;cursor:pointer}
h1 {font-size:clamp(26px,2.5vw,40px);line-height:1.4;margin:14px 0 28px;text-wrap:balance}
h2 {font-size:17px}
h2 svg {width:17px;color:var(--accent)}
aside {position:sticky;top:22px;max-height:calc(100svh - 44px);overflow:auto}
.tree {padding-top:6px}
.tree>div {margin-bottom:28px}
.tree a {display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden;border-left:2px solid var(--edge);padding-left:16px;margin:12px 0 0 7px;font-size:14px;color:var(--muted)}
.tree a:is([aria-current='page'],:hover) {color:var(--accent);border-color:currentColor}
.related {display:grid;gap:26px;min-width:0;top:24px;max-height:calc(100dvh - 164px);scrollbar-width:thin}
#prose :deep(.md-content p) {color:var(--ink)}
#prose :deep(.md-reader) {font-size:var(--size);line-height:var(--leading);overflow-wrap:anywhere}
.window .note-page {width:96%;max-width:1320px}
.window .workspace {gap:3%}
.window .tree h2 {font-family:KaiTi,serif;font-size:19px}
.window .tree>div {padding-bottom:16px;border-bottom:1px solid var(--edge)}
.window .byline {padding-bottom:12px;border-bottom:1px solid var(--edge)}
.window h1 {margin:24px 0 32px}
@media(min-width:851px){
  .note-page:not(.focused) .workspace {grid-template-columns:19% minmax(0,1fr) 19%;gap:2.5%}
  .window .workspace .tree {display:block;grid-column:1;position:sticky;top:30px;overflow:auto}
  .window .tree>div {min-width:0;flex:1;margin-bottom:20px}
  .window .tree a {font-size:13px;line-height:1.7;margin-top:6px;-webkit-line-clamp:1}
  .window .workspace {row-gap:12px}
  .window .actions .toggle {display:none}

}
@media(max-width:1120px){
  .workspace {grid-template-columns:minmax(0,1fr) 225px}
  .tree {display:none;position:static;grid-column:1/-1}
  .tree.expanded {display:block}
  .actions .toggle {display:block}
}
@media(max-width:850px){
  .related :deep(.note-outline) {display:none}
  .workspace {display:flex;flex-direction:column;gap:24px}
  .workspace>* {width:100%;max-width:740px;margin:auto}
  .related {position:static;max-height:none;overflow:visible}
  .related {display:contents}
  .tree.expanded {order:-2}
  .related :deep(.note-graph) {width:100%}
  .note-page {width:90%;margin-top:0}
  .note-page .workspace {gap:12px}
  .workspace .related :deep(.graph) {max-width:340px;margin-inline:auto}
  .actions {margin-bottom:18px}
  .actions button {font-size:13px}
  .byline {font-size:13px}
}
.tree h2 a {border:0;margin:0;padding:0;font:inherit;color:inherit}
.tree h2 a:hover {color:var(--accent)}
.note-cover {width:100%;max-height:320px;object-fit:cover;border-radius:8px;margin-bottom:16px}
</style>
