<script setup lang="ts">
import { publishedPostsOnly } from './edition';
import { computed, nextTick, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { artCover, artFor, crop, useArt } from './art';
import { section, type Post } from './edition';
import { series } from './series';
import ArticleRail from './ArticleRail.vue';

const props = defineProps<{ rows: Post[]; phase: string; mode: string; scene: string }>();
defineEmits<{ retry: [] }>();
useArt();
const missing=ref(new Set<string>());
const route = useRoute();
const router = useRouter();
const field = (key: string) => typeof route.query[key] === 'string' ? route.query[key] : '';
const category = computed(() => field('category'));
const month = computed(() => field('month'));
const collection = computed(() => field('series'));
const gallery = computed(() => field('view') === 'grid');
const search = ref(field('q'));
watch(() => field('q'), (q) => { search.value = q; });
const entries = computed(() => props.rows.filter(p => section(p, props.mode) === 0));
const categoryCover = computed(() => category.value && entries.value.find(p => p.category === category.value)?.categoryCover);
const categories = computed(() => [...new Set(entries.value.map(p => p.category || '未分类'))]);
const results = computed(() => {
  const q = search.value.trim().toLowerCase();
  const group = !publishedPostsOnly && Object.hasOwn(series, collection.value) && props.mode !== 'api' ? series[collection.value] : undefined;
  return entries.value.filter(p => (!category.value || (p.category || '未分类') === category.value)
    && (!month.value || p.date.startsWith(month.value))
    && (!collection.value || group?.includes(p.slug))
    && (!q || [p.title,p.excerpt,p.category].some(s => s.toLowerCase().includes(q))));
});
function update(values: Record<string,string>) {
  const query = { ...route.query };
  for (const [key,value] of Object.entries(values)) if (value) query[key] = value; else delete query[key];
  void router.replace({ query });
}
function reset() {
  search.value = '';
  update({ category:'', q:'', month:'', series:'' });
}
const returnKey = 'studio.shelf.' + props.scene;
function remember(p: Post) {
  sessionStorage.setItem(returnKey, JSON.stringify({ slug:p.slug, y:scrollY }));
}
watch(() => props.phase, async (phase) => {
  if (phase !== 'ready') return;
  const saved = sessionStorage.getItem(returnKey);
  if (!saved) return;
  sessionStorage.removeItem(returnKey);
  const {slug,y} = JSON.parse(saved);
  await nextTick();
  await new Promise(requestAnimationFrame);
  const link = document.getElementById('story-' + slug);
  if (link) {
    link.focus({preventScroll:true});
    window.scrollTo(0,y);
  }
}, {immediate:true});
</script>
<template>
  <main class="journal">
    <div class="section-heading">
      <h1>文章</h1>
      <p v-if="phase==='ready'">{{ mode==='api'?'已载入':'共' }} {{ entries.length }} 篇</p>
    </div>
    <div class="shelf">
      <section class="collection">
        <div class="categories">
          <div role="group" aria-label="按栏目筛选">
            <button
              v-for="name in ['',...categories]" :key="name" :aria-pressed="category===name"
              @click="update({category:name})"
            >
              {{ name || '全部' }}
            </button>
          </div>
          <button
            class="layout-switch" :aria-label="gallery?'切换列表':'切换网格'" :title="gallery?'切换列表':'切换网格'"
            @click="update({view:gallery?'list':'grid'})"
          >
            <svg viewBox="0 0 24 24" aria-hidden="true"><path :d="gallery?'M3 5h18M3 12h18M3 19h18':'M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h7v7h-7z'" /></svg>
          </button>
        </div>
        <img v-if="categoryCover" class="category-cover" :src="categoryCover" :alt="category" />
        <div v-if="search || month || collection || category" class="applied">
          <span role="status">{{ [collection, month, results.length + ' 篇'].filter(Boolean).join(' · ') }}</span>
          <button @click="reset">清除筛选 ×</button>
        </div>
        <p v-if="phase==='error'" role="alert">文章加载失败。<button @click="$emit('retry')">重试</button></p>
        <p v-else-if="!results.length" role="status">{{ phase==='loading'?'正在加载文章…':entries.length?'没有匹配的文章':'暂无文章' }}</p>
        <div v-else class="feed" :class="{gallery}">
          <RouterLink
            v-for="p in results"
            :id="'story-'+p.slug" :key="p.slug" aria-current-value="false"
            :to="{path:route.path,query:{...route.query,post:p.slug}}" @click.exact="remember(p)"
          >
            <figure v-if="artCover(p,mode,true) && !missing.has(artCover(p,mode,true))">
              <img :src="artCover(p,mode,true)" :style="{objectPosition:crop(artFor(p,mode))}" alt="" loading="lazy" referrerpolicy="no-referrer" @error="missing.add(artCover(p,mode,true))" />
            </figure>
            <div>
              <small><time>{{ p.date.replaceAll('-', ' . ') }}</time>{{ p.category }}</small>
              <h2>{{ p.title }}</h2>
              <p>{{ p.excerpt }}</p>
            </div>
          </RouterLink>
        </div>
      </section>
      <aside id="utilities">
        <label class="find-story">
          <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="10" cy="10" r="7" /><path d="m15 15 6 6" /></svg>
          <input v-model="search" type="search" aria-label="搜索文章" :placeholder="mode==='api'?'搜索已载入文章':'搜索文章'" @input="update({q:($event.target as HTMLInputElement).value})" />
        </label>
        <ArticleRail
          :rows="entries" :mode="mode" :month="month" :series="collection"
          @month="update({month:$event})" @series="update({series:$event})"
        />
      </aside>
    </div>
  </main>
</template>
<style scoped>
.category-cover {width:100%;height:clamp(120px,19vw,240px);object-fit:cover;border-radius:10px;margin:20px 0 0}
.shelf {
  display:grid;
  grid-template-columns:minmax(0,1fr) 248px;
  gap:clamp(40px,5vw,88px);
  padding:36px 0 90px;
  width:min(90%,1180px);
  margin:auto;
}
.categories,.categories>div,.applied,.find-story,small {
  display:flex;
  align-items:center;
  gap:clamp(14px,2vw,32px);
}
.categories,.applied {justify-content:space-between}
.categories>div {flex-wrap:wrap;row-gap:0}
.categories {border-bottom:1px solid var(--edge);padding-bottom:8px;margin-bottom:26px}
.categories button {color:var(--muted);position:relative}
.categories button:hover,.categories button[aria-pressed=true] {color:var(--accent);font-weight:600}
.categories button[aria-pressed=true]::after {content:'';position:absolute;bottom:-9px;left:0;right:0;height:2px;background:currentColor}
.layout-switch {width:42px;flex:none}
.applied {font-size:14px;color:var(--accent);margin:-12px 0 16px}
.find-story {gap:12px;border-bottom:1px solid var(--edge);color:var(--muted);padding-bottom:8px;margin-bottom:28px}
input {background:transparent;border:0;color:var(--ink);font:inherit;width:100%;min-width:0;height:44px}
input::placeholder {color:var(--muted)}
.feed a {display:flex;flex-direction:row-reverse;gap:4%;align-items:center;padding-bottom:30px;margin-bottom:30px;border-bottom:1px solid var(--edge)}
.feed a>div {min-width:0;flex:1}
figure {width:35%;aspect-ratio:1.55;overflow:hidden;border-radius:10px;flex:none}
figure img {width:100%;height:100%}
small {font-size:13px;gap:16px;color:var(--accent)}
time {color:var(--muted);font-family:Georgia,serif;font-size:15px}
h2 {font-size:clamp(22px,2vw,30px);margin:9px 0 12px;line-height:1.4}
.feed p,h2 {display:-webkit-box;-webkit-box-orient:vertical;-webkit-line-clamp:2;overflow:hidden}
.feed p {font-size:15px;line-height:1.9}
.gallery {display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:36px 28px}
.gallery a {display:block;padding:0;margin:0;border:0}
.gallery figure {width:100%;aspect-ratio:1.95;margin-bottom:16px}
.gallery h2 {font-size:clamp(21px,1.65vw,26px)}
@media(max-width:960px){
  .shelf{display:flex;flex-direction:column;gap:0;padding-top:18px}
  aside {display:contents}
  aside :deep(.rail-section) {max-width:420px;width:100%;margin-inline:auto}
  .find-story {order:-1;margin-bottom:10px}
  .collection {margin-bottom:40px}
}
@media(max-width:600px){
  .categories {font-size:14px;gap:4px;margin-bottom:20px}
  .feed a {align-items:start;padding-bottom:22px;margin-bottom:22px}
  figure {width:30%;aspect-ratio:.9}
  small,time {font-size:12px;gap:8px}
  h2 {font-size:19px;margin:5px 0 8px}
  .feed p {font-size:14px;line-height:1.65}
  .gallery {display:block}
  .gallery figure {aspect-ratio:2}
}
</style>
