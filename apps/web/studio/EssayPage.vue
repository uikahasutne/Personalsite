<script setup lang="ts">
import { publishedPostsOnly } from './edition';
import { coverImage } from './site';
import { computed, ref, watch } from 'vue';
import PostTags from './PostTags.vue';
import StudioMarkdown from './StudioMarkdown.vue';
import '@blog/markdown/style.css';
import { artCover, artFor, crop, useArt } from './art';
import { section, type Post } from './edition';
import ReadingTools from './ReadingTools.vue';
import ReadingSettings from './ReadingSettings.vue';
import { useReadingPreferences } from './readingPreferences';
import { series } from './series';

const props = defineProps<{ post: Post; mode: string; still: boolean; back: string }>();
const toc = ref<{id:string;text:string;level:number}[]>([]);
const focus = ref(false);
const { size, leading, measure } = useReadingPreferences();
useArt();
const art=computed(()=>artFor(props.post,props.mode));
const failed=ref(false);
const cover = computed(() => art.value.layout==='plain'?'':artCover(props.post,props.mode));
watch(cover,()=>failed.value=false);
const papers=['默认','护眼','羊皮纸','夜间'];
const fonts=['系统','宋体','楷体'];
const {paper,opacity,font}=useEssayStyle();
function useEssayStyle(){
  const paper=ref(0),opacity=ref(100),font=ref(0);
  try {
    const prefs=JSON.parse(localStorage.getItem('studio.paper')||'{}');
    if(Number.isInteger(prefs.paper)&&papers[prefs.paper])paper.value=prefs.paper;
    if(Number.isInteger(prefs.font)&&fonts[prefs.font])font.value=prefs.font;
    if(prefs.opacity>=75&&prefs.opacity<=100)opacity.value=Number(prefs.opacity);
  } catch { /* Use defaults when storage is unavailable. */ }
  watch([paper,opacity,font],()=>{
    try{localStorage.setItem('studio.paper',JSON.stringify({paper:paper.value,opacity:opacity.value,font:font.value}))}
    catch { /* The session preference still applies. */ }
  });
  return {paper,opacity,font};
}
const time = computed(() => Math.max(1,Math.ceil(props.post.markdown.length/420)));
const chapters = ref<Post[]>([]);
const group = publishedPostsOnly || props.mode === 'api' ? undefined : Object.entries(series).find(([,slugs]) => slugs.includes(props.post.slug));
const related=ref(props.post.related??[]);
const previous = ref(props.post.previous);
const next = ref(props.post.next);
if (props.mode !== 'api') {
  void import('./posts').then(({posts}) => {
    const entries = posts.filter(p => section(p,props.mode)===0);
    const index = entries.findIndex(p=>p.slug===props.post.slug);
    related.value=entries.filter(item=>item.slug!==props.post.slug&&item.category===props.post.category).slice(0,3);
    previous.value = entries[index - 1];
    next.value = entries[index + 1];
    if (group) chapters.value = group[1].flatMap(slug => entries.filter(p => p.slug===slug));
  });
}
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
  <main class="essay" :class="{focused:focus}" :data-paper="paper" :data-font="font" :style="{'--paper-alpha':opacity+'%', '--measure':measure+'px','--size':size+'px','--leading':leading}">
    <div class="mast" :class="{plain:!cover||failed,banner:cover&&!failed&&art.layout==='wide'}">
      <img v-if="cover&&!failed" :src="coverImage(cover)" :style="{objectPosition:crop(art)}" alt="" referrerpolicy="no-referrer" @error="failed=true" />
      <div>
        <h1>{{ post.title }}</h1>
        <p>{{ [post.category,post.date,'约 '+time+' 分钟'].filter(Boolean).join('  ·  ') }}</p>
        <PostTags :tags="post.tags" />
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
          <button @click="download">下载原文</button>
          <button @click="printPage">打印</button>
        </div>
        <div id="prose">
          <StudioMarkdown :title="post.title" :source="post.markdown" @toc="toc=$event" />
        </div>
        <section v-if="related.length" class="related">
          <h2>相关阅读</h2>
          <RouterLink v-for="item in related" :key="item.slug" aria-current-value="false" :to="back+'&post='+encodeURIComponent(item.slug)">{{ item.title }}</RouterLink>
        </section>
        <div v-if="previous || next" class="adjacent">
          <RouterLink v-if="previous" aria-current-value="false" :to="back+'&post='+encodeURIComponent(previous.slug)"><small>上一篇</small>{{ previous.title }}</RouterLink>
          <RouterLink v-if="next" aria-current-value="false" :to="back+'&post='+encodeURIComponent(next.slug)"><small>下一篇</small>{{ next.title }}</RouterLink>
        </div>
        <RouterLink aria-current-value="false" class="back-link" :to="back">← 继续翻阅</RouterLink>
      </article>
    </div>
    <ReadingTools kind="article" :slug="post.slug" :toc="toc" :still="still">
      <ReadingSettings v-model:size="size" v-model:leading="leading" v-model:measure="measure" />
      <div class="paper-tools">
        <label>阅读纸张<select v-model.number="paper"><option v-for="(label,i) in papers" :key="label" :value="i">{{ label }}</option></select></label>
        <label>正文字体<select v-model.number="font"><option v-for="(label,i) in fonts" :key="label" :value="i">{{ label }}</option></select></label>
        <label>不透明度 {{ opacity }}%<input v-model.number="opacity" type="range" min="75" max="100" /></label>
      </div>
    </ReadingTools>
  </main>
</template>
<style scoped>
.essay {background:color-mix(in srgb,var(--paper) var(--paper-alpha),transparent);min-height:80svh;display:flow-root;color:var(--ink)}
.essay[data-paper="1"] {--ink:#20382e;--paper:#e4eee1;--edge:#b9d1ba;--muted:#415f4d;--accent:#205942;color-scheme:light}
.essay[data-paper="2"] {--ink:#423221;--paper:#f3e4c4;--edge:#d4bd96;--muted:#705232;--accent:#7c3f1c;color-scheme:light}
.essay[data-paper="3"] {--ink:#e2e8eb;--paper:#18232c;--edge:#40525c;--muted:#b3c3ca;--accent:#99ddd6;color-scheme:dark}
.essay[data-font="1"] {--body:'Songti SC',SimSun,serif}
.essay[data-font="2"] {--body:KaiTi,STKaiti,serif}
.paper-tools {display:grid;gap:10px;margin-top:12px;font-size:14px}
.paper-tools label {display:flex;align-items:center;justify-content:space-between;gap:8px}
.paper-tools select {width:54%;background:var(--paper);color:var(--ink);padding:5px;border:1px solid var(--edge);border-radius:5px}
.paper-tools input {width:48%;accent-color:var(--accent)}
@media screen {
  .writing.window .essay .mast.banner {display:flex;align-items:end;width:100%;min-height:clamp(240px,32vw,440px);margin:0;color:white}
  .writing.window .essay .mast.banner img,.mast.banner::after {position:absolute;inset:0;width:100%;height:100%;border-radius:0;z-index:-2}
  .mast.banner::after {content:'';background:linear-gradient(0deg,#071722ed,#07172261 90%);z-index:-1}
  .writing.window .mast.banner>div {width:min(90%,980px);margin:0 auto;padding:36px 0}
  .mast.banner p {color:white}
}

.sheet {
  display:grid;
  grid-template-columns:minmax(0,var(--measure));
  align-items:start;
  justify-content:center;
  gap:clamp(26px,4vw,66px);
  width:min(90%,1360px);
  margin:40px auto 90px;
}
@media(min-width:1130px){
  .sheet.serial {grid-template-columns:minmax(0,1fr) minmax(0,min(66%,var(--measure))) minmax(0,1fr);gap:2vw}
}
aside {position:sticky;top:32px;min-width:0}
.chapters h2 {font-size:17px;margin:9px 0 16px}
.chapters a {display:block;font-size:14px;line-height:1.7;padding:10px 0;color:var(--muted)}
.chapters a:is(:hover,[aria-current='page']) {color:var(--accent);font-weight:600}
article {min-width:0}
.focused .sheet {grid-template-columns:minmax(0,var(--measure))}
.typeset {display:flex;align-items:center;gap:clamp(14px,2vw,32px);flex-wrap:wrap;color:var(--muted);font-size:14px}
.typeset {border-bottom:1px solid var(--edge);padding-bottom:8px;margin-bottom:28px}
.typeset button[aria-pressed=true],.back-link {color:var(--accent)}
.back-link {display:block;margin-top:32px}
.related {margin-top:42px;border-top:1px solid var(--edge);padding-top:20px}
.related h2 {font-size:18px}
.related a {display:block;color:var(--accent);padding:7px 0}
.adjacent {display:flex;gap:28px;border-top:1px solid var(--edge);margin-top:52px;padding-top:22px}
.adjacent a {flex:1}
.adjacent small {display:block;font-size:13px;margin-bottom:6px}
#prose :deep(.md-reader) {font-size:var(--size);line-height:var(--leading);overflow-wrap:anywhere}
#prose :deep(.md-content p) {color:var(--ink)}
@media(max-width:1129px){
  .chapters {position:static;grid-column:1/-1;grid-row:2}
}
@media(max-width:850px){
  .sheet {display:flex;flex-direction:column;margin:22px auto 56px;gap:12px}
  .sheet>* {position:static;width:100%;max-width:var(--measure);margin:auto}
  .chapters {order:1;padding-top:18px;border-top:1px solid var(--edge)}
  .typeset {margin-bottom:20px}
}
@media print {
  .typeset,aside,.back-link,.adjacent {display:none}
  .sheet {display:block;margin:0;width:100%}
}
</style>
