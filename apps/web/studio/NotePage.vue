<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import StudioMarkdown from './StudioMarkdown.vue';
import '@blog/markdown/style.css';
import { getArticle } from '../src/api/articles';
import type { Post } from './edition';
import { groupNotes, studyLabels, review, readingThemes, loadNoteTheme, notebookText, type NoteTheme, type Study } from './notebooks';
import ReadingTools from './ReadingTools.vue';
import ReadingSettings from './ReadingSettings.vue';
import { useReadingPreferences } from './readingPreferences';
import NoteGraph from './NoteGraph.vue';

const props = defineProps<{post:Post;notes:Post[];live:boolean;still:boolean;state:Study;temporary:boolean}>();
defineEmits<{open:[id:string];record:[state:Study]}>();
const route = useRoute();
const books = computed(()=>groupNotes(props.notes,props.live));
const book = computed(()=>books.value.find(b=>b.items.some(p=>p.slug===props.post.slug)));
const quiz = computed(()=>props.live ? undefined : review[props.post.slug]);
const source = ref(props.post.markdown);
const failed = ref(false);
const toc = ref<{id:string;text:string;level:number}[]>([]);
const firstLevel = computed(() => Math.min(...toc.value.map(item => item.level)));
const active = ref('');
const folded = ref(new Set<string>());
const outlineQuery = ref('');
const chapters = computed(() => {
  const parents: typeof toc.value = [];
  return toc.value.map((item, index) => {
    while (parents.length && parents.at(-1)!.level >= item.level) parents.pop();
    const ancestors = parents.map(parent => parent.id);
    parents.push(item);
    return { ...item, ancestors, branch: (toc.value[index + 1]?.level ?? 0) > item.level };
  });
});
const matches = computed(() => {
  const q = outlineQuery.value.trim().toLowerCase();
  return chapters.value.filter(item => q ? item.text.toLowerCase().includes(q)
    : !item.ancestors.some(id => folded.value.has(id)));
});
const selected = computed(() => {
  const item = chapters.value.find(row => row.id === active.value);
  if (!item || outlineQuery.value.trim()) return active.value;
  return item.ancestors.find(id => folded.value.has(id)) ?? item.id;
});
function toggleChapter(id: string) {
  if (!folded.value.delete(id)) folded.value.add(id);
}
const outline = ref<HTMLElement>();
const tools = ref<InstanceType<typeof ReadingTools>>();
watch([selected,outlineQuery], () => {
  const list = outline.value;
  if (!list) return;
  const item = list.querySelector('[aria-current]');
  if (!item) { list.scrollTop = 0; return; }
  const bounds = list.getBoundingClientRect();
  const row = item.getBoundingClientRect();
  if (row.top < bounds.top - 1) list.scrollTop += row.top - bounds.top;
  else if (row.bottom > bounds.bottom + 1) list.scrollTop += row.bottom - bounds.bottom;
}, { flush: 'post' });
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
      <RouterLink aria-current-value="false" class="shelf-back" :to="{path:'/d/notes',query:{...route.query,note:undefined}}">← 返回书架</RouterLink>
      <select :value="theme" :aria-label="notebookText.theme" @change="applyTheme">
        <option v-for="(label,id) in readingThemes" :key="id" :value="id">{{ label }}</option>
      </select>
      <button v-if="!focused" class="toggle" :aria-expanded="expanded" @click="expanded=!expanded">笔记目录</button>
      <button :aria-pressed="focused" @click="focused=!focused">{{ focused?'退出专注':'专注阅读' }}</button>
    </div>
    <div class="workspace">
      <aside v-if="!focused" class="tree" :class="{expanded}">
        <div v-for="b in books" :key="b.name">
          <h2><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 3h15v18H4zM8 3v18M11 8h5" /></svg>{{ b.name }}</h2>
          <RouterLink
            v-for="item in b.items" :key="item.slug" :to="{path:'/d/notes',query:{...route.query,note:item.slug}}"
            :aria-current-value="post.slug===item.slug?'page':'false'"
          >{{ item.title }}</RouterLink>
        </div>
      </aside>
      <article>
        <div class="byline">
          <span>{{ book?.name }}&emsp;{{ post.date }}</span>
          <select
            :value="state" aria-label="学习状态" title="学习状态仅保存在当前浏览器"
            @change="$emit('record',($event.target as HTMLSelectElement).value as Study)"
          >
            <option v-for="(label,id) in studyLabels" :key="id" :value="id">{{ label }}</option>
          </select>
        </div>
        <small v-if="themeTemporary" role="status">{{ notebookText.temporary }}</small>
        <small v-if="temporary" role="status">本次学习状态仅在当前页面有效。</small>
        <h1>{{ post.title }}</h1>
        <p v-if="failed" role="alert">正文加载失败。<button @click="load">重试</button></p>
        <p v-else-if="!source" role="status">正在加载正文…</p>
        <div v-else id="prose">
          <StudioMarkdown :source="source" @toc="toc=$event" />
        </div>
        <section v-if="quiz" class="question">
          <h2>回想一下</h2>
          <p>{{ quiz[0] }}</p>
          <details><summary>查看答案</summary><p>{{ quiz[1] }}</p></details>
        </section>
      </article>
      <aside v-show="!focused" class="related">
        <div v-if="toc.length" role="navigation" class="note-outline" aria-label="本篇目录">
          <div class="outline-header">
            <h2>本篇目录</h2>
            <button
              v-if="!outlineQuery.trim() && chapters.some(item=>item.branch)"
              @click="folded=folded.size ? new Set() : new Set(chapters.filter(item=>item.branch).map(item=>item.id))"
            >
              {{ folded.size ? '全部展开' : '全部折叠' }}
            </button>
          </div>
          <input v-model="outlineQuery" type="search" aria-label="搜索章节" placeholder="搜索章节" @keydown.esc="outlineQuery=''" />
          <div ref="outline" class="chapters">
            <p v-if="!matches.length" role="status">没有匹配的章节</p>
            <div v-for="item in matches" :key="item.id" class="chapter" :style="{ paddingInlineStart: outlineQuery.trim() ? 0 : (item.level-firstLevel)*12+'px' }">
              <button
                type="button" :aria-current="selected === item.id ? 'location' : undefined"
                @click="tools?.jump(item.id)"
              >
                {{ item.text }}
              </button>
              <button
                v-if="item.branch && !outlineQuery.trim()" class="fold" :aria-expanded="!folded.has(item.id)"
                :aria-label="(folded.has(item.id)?'展开':'折叠')+item.text" @click="toggleChapter(item.id)"
              >
                ›
              </button>
            </div>
          </div>
        </div>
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
.actions,.byline,h2 {display:flex;align-items:center;gap:12px}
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
.related {display:grid;gap:26px;min-width:0;top:80px;max-height:calc(100svh - 100px);scrollbar-width:thin}
.note-outline {min-width:0}
.outline-header,.chapter {display:flex;align-items:center;justify-content:space-between}
.outline-header button,.chapters p {font-size:13px;color:var(--muted)}
.note-outline h2 {margin:0;font-size:16px;letter-spacing:.06em}
.note-outline input {width:100%;color:inherit;background:transparent;border-bottom:1px solid var(--edge);padding:6px 2px;margin:8px 0 12px;font-size:14px}
.chapters .fold {flex:none;width:26px;border:none;font-size:20px;padding:0;text-align:center;color:var(--accent)}
.chapters .fold[aria-expanded=true] {transform:rotate(90deg)}
.chapters {max-height:min(54svh,520px);overflow:auto;scrollbar-width:thin;scrollbar-color:var(--edge) transparent}
.chapters button {display:block;width:100%;padding:6px 8px;text-align:left;font-size:14px;line-height:1.6;color:var(--muted);border-left:2px solid var(--edge);overflow-wrap:anywhere}
.chapters button:is(:hover,[aria-current]) {color:var(--accent);border-color:currentColor}
.chapters button[aria-current] {font-weight:600;background:color-mix(in srgb,var(--accent) 8%,transparent)}
#prose :deep(.md-content p) {color:var(--ink)}
#prose :deep(.md-reader) {font-size:var(--size);line-height:var(--leading);overflow-wrap:anywhere}
.question {border-left:3px solid var(--accent);padding:4px 0 4px 21px;margin-top:52px}
.question p {margin:10px 0;color:var(--ink)}
.question details {margin:0;border:none;padding:0}
.question summary {font-size:14px}
.window .note-page {max-width:1320px}
.window .workspace {gap:3%}
.window .tree h2 {font-family:KaiTi,serif;font-size:19px}
.window .tree>div {padding-bottom:16px;border-bottom:1px solid var(--edge)}
.window .byline {padding-bottom:12px;border-bottom:1px solid var(--edge)}
.window h1 {margin:24px 0 32px}
@media(min-width:851px){
  .window .note-page:not(.focused) .workspace {grid-template-columns:minmax(0,1fr) minmax(220px,21%)}
  .window .workspace .tree {grid-column:1/-1;display:flex;gap:32px;position:static;padding:0;overflow:visible}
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
  .note-outline {display:none}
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
</style>
