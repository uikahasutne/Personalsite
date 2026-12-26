<script setup lang="ts">
import { coverImage, site } from './site';
import { bodyOf, publishedPostsOnly } from './edition';
import { computed, defineAsyncComponent, nextTick, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import { groupNotes } from './notebooks';
import { author, read, section, type Post } from './edition';
const NotePage = defineAsyncComponent(() => import('./NotePage.vue'));
const props = defineProps<{ rows:Post[]; mode:string; phase:string; still:boolean }>();
defineEmits<{retry:[]}>();
const route = useRoute();
const live = computed(() => publishedPostsOnly || props.mode === 'api');
const loaded = computed(() => props.rows.filter(p => section(p,props.mode) === 1));
const extra = ref<Post>();
const notes = computed(() => extra.value ? [...loaded.value,extra.value] : loaded.value);
const books = computed(() => groupNotes(notes.value,live.value));
const slug = computed(() => typeof route.query.note === 'string' ? route.query.note : '');
const current = computed(() => notes.value.find(p => p.slug === slug.value));
// A search link can point beyond the first page of the public article feed.
const lookup=ref('');
const retry=ref(0);
watch([slug,loaded,()=>props.phase,retry],async ([id,items,phase],_,cleanup)=>{
  extra.value=undefined;
  lookup.value='';
  if(publishedPostsOnly||!live.value||!id||items.some(p=>p.slug===id)||!['ready','empty'].includes(phase))return;
  let active=true;
  cleanup(()=>{active=false});
  lookup.value='loading';
  try{
    const [post]=await read('api',id,false);
    if(!active)return;
    if(post && section(post,'api')===1)extra.value=post;
    lookup.value='';
  }catch{if(active)lookup.value='error'}
},{immediate:true});
const query = ref('');
const searching = ref(false);
const searchFailed = ref(false);
const fullText = ref(new Map<string,string>());
const needsText = computed(() => publishedPostsOnly && !!query.value.trim());
watch([needsText,notes,retry], async ([needed,items],_,cleanup) => {
  searchFailed.value = false;
  searching.value = needed;
  if (!needed) return;
  let active = true;
  cleanup(() => {active = false;});
  try {
    const texts = await Promise.all(items.map(async p => [p.slug, await bodyOf(p)] as const));
    if (active) fullText.value = new Map(texts);
  } catch { if (active) searchFailed.value = true; }
  finally { if (active) searching.value = false; }
});
const selected = computed(() => typeof route.query.book === 'string' ? route.query.book : '');
const activeBook = computed(() => books.value.find(b => b.name === selected.value));
watch(selected, () => { query.value = ''; });
const shown = computed(() => {
  const term = query.value.trim().toLowerCase();
  return books.value.filter(book => !selected.value || book.name === selected.value).map(book => ({
    ...book,items:book.items
      .map(p => ({...p, match:snippet(p)}))
      .filter(p => p.match || book.name.toLowerCase().includes(term)),
  })).filter(b => b.items.length);
});
function snippet(post: Post) {
  const term = query.value.trim();
  if (!term) return;
  for (const text of [post.title, fullText.value.get(post.slug) ?? post.markdown, post.excerpt]) {
    const index = text.toLowerCase().indexOf(term.toLowerCase());
    if (index < 0) continue;
    const end = index + term.length;
    return {
      before: (index > 24 ? '…' : '') + text.slice(Math.max(0,index-24),index),
      hit: text.slice(index,end),
      after: text.slice(end,end+52) + (end+52 < text.length ? '…' : ''),
    };
  }
}
function target(note?:string) {
  return {path:'/d/notes',query:{...route.query,note,book:note ? selected.value || undefined : undefined}};
}
const library = ref<HTMLElement>();
let lastOpened = '';
watch(slug, async (id,previous) => {
  if (!previous) lastOpened = id;
  await nextTick();
  if (!id && lastOpened) {
    const links = library.value?.querySelectorAll<HTMLElement>('[data-note]');
    Array.from(links ?? []).find(link=>link.dataset.note===lastOpened)?.focus();
  }
});
watch([current,selected], ([post,category]) => {
  if (route.path === '/d/notes') document.title = (post?.title || category || '笔记')+' · '+(site.value?.seo.title || site.value?.name || author.site);
}, {immediate:true});
</script>
<template>
  <NotePage
    v-if="current && (phase==='ready'||extra)" :key="current.slug" :post="current" :notes="notes" :live="live"
    :still="still"
  />
  <main v-else ref="library" class="notebooks">
    <div class="section-heading">
      <RouterLink v-if="selected" :to="target()" class="shelf-back">← 返回书架</RouterLink>
      <h1>{{ selected || '笔记本' }}</h1>
      <p v-if="selected">{{ activeBook?.items.length || 0 }} 篇笔记</p>
      <p v-else-if="notes.length">{{ books.length }} 本&emsp;{{ notes.length }} 篇笔记</p>
    </div>
    <section class="volumes">
      <div v-if="phase==='loading'||lookup==='loading'" role="status">正在打开书架…</div>
      <div v-else-if="lookup==='error'" role="alert">笔记读取失败。<button @click="retry++">重试</button></div>
      <div v-else-if="phase==='error'" role="alert">笔记加载失败。<button @click="$emit('retry')">重试</button></div>
      <div v-else-if="slug" role="status">未找到这篇笔记。<RouterLink class="shelf-back" :to="target()">返回书架</RouterLink></div>
      <p v-else-if="!notes.length" role="status">暂无公开笔记</p>
      <template v-else>
        <div class="find">
          <label>
            <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="10" cy="10" r="7" /><path d="m15 15 6 6" /></svg>
            <input v-model="query" type="search" aria-label="搜索笔记" :placeholder="mode==='api'?'搜索标题和摘要':'搜索笔记本、标题或正文'" />
          </label>
        </div>
        <div v-if="searchFailed" role="alert">笔记读取失败。<button @click="retry++">重试</button></div>
        <div v-else-if="searching" role="status">正在搜索…</div>
        <div v-else-if="!shown.length" role="status">没有匹配的笔记。<button @click="query=''">清除筛选</button></div>
        <div v-if="selected" class="note-list">
          <RouterLink v-for="item in shown[0]?.items" :key="item.slug" :to="target(item.slug)" class="note-card" :data-note="item.slug">
            <div class="thumbnail" aria-hidden="true">
              <img v-if="item.cover || activeBook?.cover" :src="coverImage(item.cover || activeBook?.cover || '')" loading="lazy" alt="" />
              <span v-else>{{ item.title.match(/^[A-Za-z]{2,8}/)?.[0] || item.title.slice(0, 2) }}</span>
            </div>
            <div>
              <time>{{ item.date }}</time>
              <h2>{{ item.title }}</h2>
              <p>{{ item.excerpt }}</p>
            </div>
          </RouterLink>
        </div>
        <div v-else class="books">
          <div v-for="book in shown" :key="book.name" class="volume">
            <RouterLink aria-current-value="false" :to="{path:'/d/notes', query:{...route.query,book:book.name,note:undefined}}" class="book" :style="{'--cloth':book.color}">
              <div class="binding">
                <img v-if="book.cover" :src="coverImage(book.cover)" loading="lazy" alt="" />
              </div>
              <div class="index">
                <h2>{{ book.name }}</h2>
                <span>{{ book.items.length }} 篇</span>
                <time>{{ book.items[0]!.date }}</time>
              </div>
            </RouterLink>
            <div class="titles">
              <RouterLink v-for="item in book.items" :key="item.slug" aria-current-value="false" :to="target(item.slug)" :data-note="item.slug">
                {{ item.title }}
                <span v-if="item.match" class="snippet">{{ item.match.before }}<mark>{{ item.match.hit }}</mark>{{ item.match.after }}</span>
              </RouterLink>
            </div>
          </div>
        </div>
      </template>
    </section>
  </main>
</template>
<style scoped>
.notebooks {min-height:80svh}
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
  .bay .volumes, .bay .section-heading {max-width:974px}
  .bay .binding {aspect-ratio:.9}
  .bay .volumes {margin-top:20px}
  .bay .find {margin-bottom:28px}
}
.volume {min-width:0}
.book {display:block}
.binding {position:relative;aspect-ratio:.84;margin:0 auto 24px;background:var(--cloth);color:#fffaf0;border-radius:3px 9px 9px 3px;box-shadow:inset 1px 0 #fff6,0 3px #ece3cf,0 4px var(--cloth),0 10px 18px #112e4024;overflow:hidden;transition:transform .28s}
.binding::before {content:'';position:absolute;inset:0 auto 0 0;width:8%;background:linear-gradient(90deg,#001c3540,#ffffff17 40%,#0002 86%,#0004);border-right:1px solid #fff3}
.binding img {width:100%;height:100%;object-fit:cover}
.binding h2 {position:absolute;bottom:11%;left:14%;font:normal clamp(21px,2vw,30px)/1.2 var(--title);letter-spacing:.1em}
.book:is(:hover,:focus-visible) .binding {transform:translateY(-5px)}
.index {justify-content:space-between;font-size:13px;color:var(--muted)}
time {font:14px Georgia}
.titles {margin-top:10px}
.snippet {display:block;white-space:normal;overflow-wrap:anywhere;line-height:1.7;color:var(--muted);margin-top:4px}
.snippet mark {background:color-mix(in srgb,var(--accent) 16%,transparent);color:var(--ink);font-weight:600}
.titles a {display:block;white-space:nowrap;text-overflow:ellipsis;overflow:hidden;font-size:14px;padding:5px 0}
.window .books {display:block}
.window .volume {position:relative;min-height:146px;padding:0 0 25px 140px;border-bottom:1px solid var(--edge);margin-bottom:26px}
.window .binding {position:absolute;left:0;top:0;width:100px;aspect-ratio:.82}
.note-card {display:flex;gap:clamp(20px,3vw,36px);padding:26px 0;border-bottom:1px solid var(--edge);align-items:center}
.thumbnail {position:relative;flex:0 0 32%;aspect-ratio:16/10;overflow:hidden;border-radius:7px;display:grid;place-items:center;background:#294e59;color:#fff9eb;container-type:inline-size}
.thumbnail img {width:100%;height:100%;position:absolute;object-fit:cover}
.note-card:nth-child(even) .thumbnail {background:#78604b}
.thumbnail span {display:grid;place-items:center;position:absolute;inset:9%;border-block:1px solid #fff5;font:500 14cqw/1 Georgia,var(--title);letter-spacing:.06em}
.thumbnail span::after {content:'';position:absolute;inset:0;background:repeating-linear-gradient(115deg,transparent 0 5px,#fff2 5px 6px);clip-path:polygon(74% 100%,100% 52%,100% 100%)}
.note-card div {min-width:0;overflow-wrap:anywhere}
.note-card h2 {font:600 clamp(20px,2vw,26px)/1.45 var(--title);margin:9px 0}
.note-card:hover h2,.shelf-back {color:var(--accent)}
.note-card p,.note-card time {color:var(--muted);line-height:1.75}
.note-card p {display:-webkit-box;-webkit-box-orient:vertical;-webkit-line-clamp:3;overflow:hidden}
@media(max-width:600px) {
  .note-card {display:block;padding:18px 0}
  .thumbnail {width:100%;margin-bottom:12px}
}
.window .index {display:grid;grid-template-columns:auto 1fr;gap:4px 20px}
.window .index h2 {grid-column:1/-1;color:var(--ink);font-size:23px}
@media(max-width:960px) {
  .books {gap:24px}
  .index {flex-wrap:wrap;gap:4px}
  .binding h2 {font-size:19px}
}
@media(max-width:650px){
  .volumes {width:90%;margin-top:16px}
  .books {grid-template-columns:repeat(2,minmax(0,1fr));gap:24px 19px}
  .find {font-size:14px;margin-bottom:24px}
  .find label {gap:6px}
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
