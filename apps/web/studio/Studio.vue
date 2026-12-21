<script setup lang="ts">
import { publishedPostsOnly } from './edition';
import { onUnmounted, ref, watch, computed, defineAsyncComponent, nextTick, watchEffect } from 'vue';
import { coverFor, pages, editions, modes, labels, author, welcome, shelf, read, type Post } from './edition';
import { useRoute, useRouter } from 'vue-router';
import { useScenery } from './scenery';
import SeaBreeze from './SeaBreeze.vue';
import { useAppearance } from './theme';
import { usePlayerStore } from '../src/stores/player';
import ArticleMenu from './ArticleMenu.vue';
import WelcomePage from './WelcomePage.vue';
import './panorama.css';
import './writing.css';
import ArticleShelf from './ArticleShelf.vue';
import NoteLibrary from './NoteLibrary.vue';
import LifeHub from './LifeHub.vue';
import CoastHome from './CoastHome.vue';
import StudioDirectory from './StudioDirectory.vue';
import SearchDesk from './SearchDesk.vue';
import MobileNav from './MobileNav.vue';
const EssayPage = defineAsyncComponent(() => import('./EssayPage.vue'));
const breeze = ref<InstanceType<typeof SeaBreeze>>();
const welcomePage = ref<InstanceType<typeof WelcomePage>>();
const route = useRoute();
const router = useRouter();
const page = computed(() => pages.indexOf(route.path.replace(/\/$/, '')));
const landing = computed(() => page.value === 0 && !slug.value);
const Reader = defineAsyncComponent(async () => {
  await import('@blog/markdown/style.css');
  return (await import('@blog/markdown')).MarkdownReader;
});
const params = new URLSearchParams(location.search);
const layout = location.pathname.split('/')[1]!.toLowerCase();
const home = ['a', 'b', 'c', 'd'].includes(layout);
const publicPages = import.meta.env.VITE_PUBLIC_PAGES === 'yes';
const staticPreview = import.meta.env.MODE === 'static-preview';
const source = staticPreview ? 'demo' : params.get('mode') || 'demo';
const mode = Object.hasOwn(modes, source) ? (source as keyof typeof modes) : 'demo';
const slug = computed(() => typeof route.query.post === 'string' ? route.query.post : '');
const view = staticPreview ? 'bay' : params.get('scene');
// Old scene links select only the persistent wallpaper.
const scene = layout === 'd' && view !== 'classic' ? (view === 'window' ? 'window' : 'bay') : '';
const appearance = scene ? useAppearance(value => { dark.value=value; }) : ref(null);
const navPages = computed(() => scene && appearance.value
  ? [pages[0]!, ...appearance.value.order, pages[pages.length-1]!]
  : pages);
function position(index:number) { return navPages.value.indexOf(pages[index]!); }

const backgroundStyle = computed(() => {
  const t = appearance.value;
  if (!t) return;
  return {
    backgroundImage: `url("${imageSource.value}")`,
    '--focus-x': t.x+'%', '--focus-y': t.y+'%', '--mobile-x': t.mobileX+'%', '--mobile-y': t.mobileY+'%',
    '--night': `rgb(0 18 38 / ${Math.min(95,t.shade+(dark.value?35:0))}%)`,
  };
});
const composition = computed(() => scene && (landing.value ? 'bay' : 'window'));
const variant = layout === 'd' ? '&scene=' + (scene || 'classic') : '';
const writing = computed(() => !!scene && page.value === 1);
const library = computed(() => !!scene && page.value === 2 && !slug.value);
const life = computed(() => !!scene && page.value === 3 && !slug.value);
const musicVisited = ref(false);
const player = usePlayerStore();
watchEffect(() => {
  if (life.value && route.query.tab === 'music') musicVisited.value = true;
});
const back = computed(() => {
  if (!writing.value) return (pages[page.value] ?? '/' + layout) + '?mode=' + encodeURIComponent(mode) + variant;
  const query = new URLSearchParams(route.fullPath.split('?')[1] || '');
  query.delete('post');
  return '/d/articles?' + query;
});
const profile = ref<HTMLDialogElement>();
const searchDesk = ref<InstanceType<typeof SearchDesk>>();
const wallpaper = ref(false);
const restore = ref<HTMLButtonElement>();
const viewButton = ref<HTMLButtonElement>();
watch(wallpaper, async (active) => {
  await nextTick();
  (active ? restore : viewButton).value?.focus();
});
watch(page, () => (wallpaper.value = false));
function showProfile() {
  open.value = false;
  profile.value?.showModal();
}
const systemTheme = matchMedia('(prefers-color-scheme: dark)');
const preference = ref(localStorage.studioTheme || 'system');
function night(){
  const hour=new Date().getHours();
  if(preference.value==='time')return hour>=19 || hour<7;
  if(preference.value==='system')return systemTheme.matches;
  return preference.value==='dark';
}
const dark = ref(night());
function syncTheme(){dark.value=night()}
systemTheme.addEventListener('change',syncTheme);
const clock=window.setInterval(()=>{if(preference.value==='time')syncTheme()},60000);
onUnmounted(()=>{
  systemTheme.removeEventListener('change',syncTheme);
  clearInterval(clock);
});
watchEffect(() => {
  const theme = dark.value ? 'dark' : 'light';
  document.documentElement.dataset.theme = theme;
  document.documentElement.className = layout === 'b' ? 'print' : '';
});
function chooseTheme(value:string){
  localStorage.studioTheme=preference.value=value;
  syncTheme();
}
function toggle(event:MouseEvent) {
  const target=dark.value?'light':'dark';
  if(!scene || still.value || !document.startViewTransition){chooseTheme(target);return}
  const {left,top,width,height}=(event.currentTarget as HTMLElement).getBoundingClientRect();
  const x=left+width/2, y=top+height/2;
  const radius=Math.hypot(Math.max(x,innerWidth-x),Math.max(y,innerHeight-y));
  const transition=document.startViewTransition(async()=>{
    chooseTheme(target);
    await nextTick();
  });
  void transition.ready.then(()=>{
    document.documentElement.animate({
      clipPath:[0,radius].map(r=>`circle(${r}px at ${x}px ${y}px)`),
    },{duration:460,easing:'ease-out',pseudoElement:'::view-transition-new(root)'});
  }).catch(()=>{ /* The browser can skip the animation on resize. */ });
}
const reduced = matchMedia('(prefers-reduced-motion: reduce)');
const systemStill = ref(reduced.matches);
const paused = ref(localStorage.studioMotion === 'off');
const still = computed(() => systemStill.value || paused.value);
const { imageSource, previousImage, accent } = useScenery(appearance,dark,landing,still);
const season = computed(() => appearance.value?.season === 'auto'
  ? ['winter','spring','summer','autumn'][Math.floor(((new Date().getMonth()+1)%12)/3)]
  : appearance.value?.season);
const entering = ref(false);
if(scene && landing.value && !still.value && appearance.value?.entrance!==false && window.parent===window){
  try{
    if(!localStorage.getItem('studio.welcomed')){
      entering.value=true;
      localStorage.setItem('studio.welcomed','yes');
    }
  }catch{ /* Storage is optional for the welcome animation. */ }
}
watch([page,still],()=>{entering.value=false});
const backdrop = ref<HTMLElement>();
const surface = ref<HTMLElement>();
const navigation = ref<HTMLElement>();
if (layout === 'd') {
  let motion: Animation | undefined;
  let underline: Animation | undefined;
  const visiblePage = () => Array.from(surface.value?.querySelectorAll('main') ?? [])
    .find((element) => element.getClientRects().length);
  function cancelMotion() {
    motion?.cancel();
    underline?.cancel();
  }
  watch(still, cancelMotion);
  const remove = router.beforeResolve(async (to, from) => {
    const target = pages.indexOf(to.path.replace(/\/$/, ''));
    if (still.value || document.hidden || from.path === to.path || target < 0 || target === page.value) return;
    const crossesHome = landing.value || target === 0;
    const content = landing.value ? welcomePage.value?.$el : crossesHome ? surface.value : visiblePage();
    if (!(content instanceof HTMLElement)) return;
    const start = getComputedStyle(content);
    const origin = { opacity: start.opacity, transform: start.transform };
    cancelMotion();
    const offset = crossesHome ? 0 : Math.sign(position(page.value) - position(target)) * 14;
    motion = content.animate([origin, { opacity: 0, transform: `translateX(${offset}px)` }],
      { duration: crossesHome ? 145 : 115, easing: 'ease-in' });
    await motion.finished.catch(() => {});
  });
  watch(page, (current, previous) => {
    if (still.value || document.hidden || current < 0 || previous < 0) return;
    const timing = { duration: 350, easing: 'cubic-bezier(.2,.75,.25,1)' };
    // Keep the paper, wallpaper and music player in place. Only move the visible section.
    if (current && previous) {
      const distance = Math.sign(position(current) - position(previous)) * Math.min(40, innerWidth * .06);
      motion = visiblePage()?.animate([
        { opacity: 0, transform: `translateX(${distance}px)` },
        { opacity: 1, transform: 'none' },
      ], timing);
    }
    const links = navigation.value?.querySelectorAll<HTMLElement>(':scope > a, .article-nav > a');
    const before = links?.[position(previous)];
    const after = links?.[position(current)];
    if (!before || !after || innerWidth <= 700 || !('pseudoElement' in KeyframeEffect.prototype)) return;
    const delta = before.getBoundingClientRect().left - after.getBoundingClientRect().left;
    underline = after.animate([{ transform: `translateX(${delta}px)` }, { transform: 'none' }],
      { ...timing, pseudoElement: '::after' });
  }, { flush: 'post' });
  onUnmounted(() => {
    cancelMotion();
    remove();
  });
}
function drift(event: PointerEvent) {
  if (!backdrop.value || !scene || !landing.value || still.value || event.pointerType !== 'mouse' || innerWidth < 900) return;
  if (!(event.target instanceof Element) || !event.target.closest('.welcome')) return;
  backdrop.value.style.translate = (0.5 - event.clientX / innerWidth) * 14 + 'px ' +
    (0.5 - event.clientY / innerHeight) * 10 + 'px';
}
function syncMotion() {
  systemStill.value = reduced.matches;
}
function syncMotionPreference(event: StorageEvent) {
  if (event.storageArea === localStorage && (event.key === 'studioMotion' || event.key === null)) {
    paused.value = localStorage.studioMotion === 'off';
  }
}
reduced.addEventListener('change', syncMotion);
window.addEventListener('storage', syncMotionPreference);
onUnmounted(() => {
  reduced.removeEventListener('change', syncMotion);
  window.removeEventListener('storage', syncMotionPreference);
});
function toggleMotion() {
  paused.value = !paused.value;
  localStorage.studioMotion = paused.value ? 'off' : 'on';
}
const matchMediaSmall = matchMedia('(max-width:700px)').matches;
const open = ref(false);
const idle = ref(false);
watchEffect((cleanup) => {
  if (!scene || !landing.value || still.value || wallpaper.value || open.value || window.parent!==window) return;
  let timer: number;
  const wake = () => {
    idle.value = false;
    clearTimeout(timer);
    timer = window.setTimeout(() => {
      if (!document.querySelector('dialog[open], .bridge, :focus-visible')) idle.value = true;
    }, 60000);
  };
  const events = ['pointermove', 'pointerdown', 'keydown', 'focusin', 'focusout'];
  events.forEach((event) => window.addEventListener(event, wake));
  wake();
  cleanup(() => {
    clearTimeout(timer);
    idle.value = false;
    events.forEach((event) => window.removeEventListener(event, wake));
  });
});
const rows = ref<Post[]>([]);
const phase = ref('loading');
const filter = ref('');
const list = computed(() => rows.value.filter((p) => !filter.value || p.category === filter.value));
const current = computed(() => rows.value[0]);
const toc = ref<{ text: string; id: string }[]>([]);
const demo = !['api', 'empty'].includes(mode);
const ready = computed(() => phase.value === 'ready');
async function menu() {
  open.value = !open.value;
  await nextTick();
  if (open.value) document.querySelector<HTMLButtonElement>('nav :is(a,button)')?.focus();
}
function save(p: Post) {
  sessionStorage.setItem(back.value, JSON.stringify({ y: scrollY, slug: p.slug, filter: filter.value }));
}
let generation = 0;
async function load(retry = false) {
  const request = ++generation;
  phase.value = 'loading';
  if (mode === 'loading') return;
  try {
    const result = await read(mode, slug.value, retry);
    if (request !== generation) return;
    rows.value = result;
    phase.value = rows.value.length ? 'ready' : 'empty';
    document.title =
      (slug.value ? current.value?.title : editions[layout as keyof typeof editions]) + ' · ' + author.site;
    if (layout === 'd' && !slug.value && !life.value) document.title = labels.coast[page.value] + ' · ' + author.site;
    if (!slug.value && sessionStorage[back.value]) {
      const saved = JSON.parse(sessionStorage[back.value]);
      sessionStorage.removeItem(back.value);
      filter.value = saved.filter;
      await nextTick();
      await new Promise(requestAnimationFrame);
      document.getElementById(saved.slug)?.focus({ preventScroll: true });
      window.scrollTo(0, saved.y);
    }
  } catch {
    if (request === generation) phase.value = 'error';
  }
}
let requested = false;
function ensureLoaded() {
  if (requested) return;
  requested = true;
  void load();
}
if (layout === 'd') {
  watch(
    [page,slug],
    ([i,post],previous) => {
      open.value = false;
      if (post || previous?.[1]) {
        requested = false;
        generation++;
        rows.value = [];
        phase.value = 'loading';
      }
      if (post) {
        void load();
        return;
      }
      document.title = (labels.coast[i] ?? '首页') + ' · ' + author.site;
      if (i > 0 && i < 4 && !life.value) ensureLoaded();
    },
    { immediate: true },
  );
} else if (home) void load();
function change(event: Event) {
  const query = new URLSearchParams(location.search);
  query.set('mode', (event.target as HTMLSelectElement).value);
  if (!life.value && page.value < 4) {
    location.assign(route.path + '?mode=' + query.get('mode') + variant);
    return;
  }
  location.assign(route.path + '?' + query);
}
function jump(id: string) {
  open.value = false;
  document.getElementById(id)?.scrollIntoView({
    behavior: still.value ? 'instant' : 'smooth',
  });
}
</script>
<template>
  <div
    :class="[layout, composition, { entering, desk: appearance ? imageSource === '/desk.png' : scene === 'window', story: slug, still, landing, writing, library, life, panorama: scene, idle, wallpaper: wallpaper && landing }]"
    :style="landing && accent ? {'--home-tint':accent} : undefined"
    :data-season="season"
    @pointermove="drift"
    @keydown.esc="open = false; wallpaper = false"
  >
    <template v-if="layout === 'd'">
      <div ref="backdrop" class="backdrop" :class="{configured:appearance}" :style="backgroundStyle" aria-hidden="true" @animationend.self="entering=false">
        <img
          v-if="previousImage" :key="previousImage" class="previous-wallpaper" :src="previousImage" alt=""
          @animationend="previousImage=undefined"
        />
      </div>
      <SeaBreeze v-if="appearance?.particles !== false" ref="breeze" />
    </template>
    <header
      @focusout="
        !($event.currentTarget as HTMLElement).contains($event.relatedTarget as Node) && (open = false)
      "
    >
      <div class="bar">
        <RouterLink v-if="layout === 'd'" class="brand" :to="slug ? back : {path:'/d',query:scene ? {scene,mode} : {mode,scene:'classic'}}">
          <img :src="author.avatar" alt="" />{{ scene ? editions.d : author.site }}
          <small v-if="!scene && !slug" class="badge">{{ modes[mode] }}</small>
        </RouterLink>
        <a v-else class="brand" :href="slug ? back : home ? '#' : '/'"><img :src="author.avatar" alt="" />{{ author.site
        }}<small v-if="home && !slug && !scene" class="badge">{{ modes[mode] }}</small></a>
        <nav v-if="home && !slug" ref="navigation" :class="{ open }">
          <template v-if="layout === 'd'">
            <template v-for="path in scene ? navPages : pages.slice(0, 4)" :key="path">
              <ArticleMenu
                v-if="path === pages[1]"
                :rows="rows"
                :mode="mode"
                :phase="phase"
                :menu-open="open"
                @request="ensureLoaded"
                @retry="load(true)"
                @close="open = false"
              />
              <RouterLink v-else :to="{ path, query: scene ? { mode, scene } : route.query }" @click="open = false">{{
                labels.coast[pages.indexOf(path)]
              }}</RouterLink>
            </template>
            <button v-if="!landing && !scene" class="utility-link" @click="jump('utilities')">日历与音乐</button>
          </template>
          <template v-else>
            <button
              v-for="(name, i) in labels.zh"
              v-show="i !== 2 || (demo && ready)"
              :key="name"
              @click="jump(['app', 'writing', 'life', 'about'][i]!)"
            >
              {{ name }}
            </button>
          </template>
        </nav>
        <RouterLink v-else-if="slug && scene" :to="back">← 返回{{ page === 1 ? '文章' : '首页' }}</RouterLink>
        <a v-else-if="slug" :href="back">← 返回{{ page === 1 ? '文章' : '首页' }}</a>
        <div class="tools">
          <button v-if="scene" aria-label="站内搜索" title="站内搜索 (Ctrl + K)" aria-keyshortcuts="Control+k Meta+k" @click="searchDesk?.show()">
            <svg viewBox="0 0 24 24"><circle cx="10" cy="10" r="7" /><path d="m15 15 6 6" /></svg>
          </button>
          <RouterLink
            v-if="scene && !slug" class="to-music" :to="{path:'/d/life',query:{scene,mode,tab:'music'}}"
            aria-label="音乐空间" title="音乐空间" @click="open=false"
          >
            <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M9 17V6l11-3v11M9 10l11-3" /><ellipse cx="6" cy="18" rx="3" ry="2.5" /><ellipse cx="17" cy="15" rx="3" ry="2.5" /></svg>
          </RouterLink>
          <button v-if="scene && !slug" ref="viewButton" :style="{ visibility: landing ? undefined : 'hidden' }" title="欣赏壁纸" aria-label="欣赏壁纸" @click="wallpaper = true; open = false">
            <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M9 4H4v5m11-5h5v5M4 15v5h5m11-5v5h-5" /></svg>
          </button>
          <button :aria-label="dark ? '切换浅色' : '切换深色'" @click="toggle">
            <svg viewBox="0 0 24 24">
              <path v-if="!dark" d="M21 14A9 9 0 0 1 10 3a9 9 0 1 0 11 11Z" />
              <path
                v-else
                d="M17 12a5 5 0 1 1-10 0 5 5 0 0 1 10 0M12 1v3m0 16v3M1 12h3m16 0h3M4 4l2 2m12 12 2 2M4 20l2-2M18 6l2-2"
              />
            </svg>
          </button>
          <button
            v-if="layout === 'd' && !slug && !systemStill"
            class="motion-switch"
            :aria-label="paused ? '开启动效' : '关闭动效'"
            :title="paused ? '动效已关闭，点击开启' : '动效已开启，点击关闭'"
            @click="toggleMotion"
          >
            <svg v-if="paused" viewBox="0 0 24 24" aria-hidden="true">
              <circle cx="12" cy="12" r="10" />
              <path d="M10 8v8l6-4Z" fill="currentColor" />
            </svg>
            <svg v-else viewBox="0 0 24 24" aria-hidden="true">
              <path d="M3 8h9a3 3 0 1 0-3-3M2 12h17a2 2 0 1 0-2-2M5 16h9a3 3 0 1 1-3 3" />
            </svg>
          </button>
          <button
            v-if="home && !slug"
            class="menu"
            aria-label="导航菜单"
            :aria-expanded="open"
            @click="menu()"
          >
            <svg viewBox="0 0 24 24">
              <path :d="open ? 'M5 5l14 14M5 19 19 5' : 'M2 8h20M2 16h20'" />
            </svg>
          </button>
        </div>
      </div>
    </header>
    <div ref="surface" class="reading-surface">
      <main v-if="!home" class="compare wrap">
        <h1>博客预览</h1>
        <p>首页居中署名，文章采用封面画廊，笔记按主题索引，生活按月份翻阅。选择壁纸后，所有栏目共用同一张背景。</p>
        <a href="/d"><img src="/hill.png" alt="" />海湾壁纸</a>
        <a href="/d?scene=window"><img src="/desk.png" alt="" />窗边壁纸</a>
        <p>早期方案</p>
        <a v-for="(label, key) in editions" :key="key" :href="key === 'd' ? '/d?scene=classic' : '/' + key"><img :src="'/' + { a: 'train', b: 'desk', c: 'hill', d: 'hill' }[key] + '.png'" alt="" />{{
          key.toUpperCase()
        }}&emsp;{{ label }} ↗</a>
      </main>
      <template v-else-if="life" />
      <StudioDirectory v-else-if="scene && page >= 4" :key="route.path" :mode="mode" />
      <NoteLibrary v-else-if="library" :rows="rows" :phase="phase" :mode="mode" :still="still" @retry="load(true)" />
      <ArticleShelf v-else-if="writing && !slug" :rows="rows" :phase="phase" :scene="scene" :mode="mode" @retry="load(true)" />
      <EssayPage v-else-if="writing && current" :key="slug" :post="current" :mode="mode" :still="still" :back="back" />
      <main v-else-if="writing" class="state" role="status">
        {{ phase==='loading'?'正在加载文章…':phase==='error'?'文章加载失败':'未找到文章' }}
        <button v-if="phase==='error'" @click="load(true)">重试</button>
      </main>
      <main v-else-if="slug && current" class="reader wrap" :class="{ reading: page === 1 }">
        <aside v-if="page !== 1"><img :src="author.avatar" alt="" />{{ author.name }}</aside>
        <article>
          <small>{{ current.date }}&emsp;/&emsp;{{ current.category }}</small>
          <h1>{{ current.title }}</h1>
          <img
            v-if="page === 1 ? coverFor(current, mode) : current.cover"
            class="cover"
            :src="page === 1 ? coverFor(current, mode) : current.cover"
            alt=""
          />
          <Reader :source="current.markdown" @toc="toc = $event" />
          <a :href="back">← 继续翻阅</a>
        </article>
        <aside v-if="toc.length">
          目录<button v-for="item in toc" :key="item.id" @click="jump(item.id)">{{ item.text }}</button>
        </aside>
      </main>
      <WelcomePage v-else-if="landing" ref="welcomePage" :appearance="appearance" :scene="composition" :still="still" @scatter="breeze?.scatter" @about="showProfile" />
      <CoastHome
        v-else-if="layout === 'd' && !slug"
        :still="still"
        :tab="Math.max(0, page - 1)"
        :rows="rows"
        :mode="mode"
        :phase="phase"
        @retry="load(true)"
      />
      <main v-else>
        <template v-if="!slug">
          <img v-if="layout === 'a'" class="banner" src="/train.png" alt="海边道口驶来的绿皮电车" />
          <section v-if="layout === 'c'" class="scene">
            <img src="/hill.png" alt="推着自行车从坡顶望向海湾" />
            <button @click="jump('writing')">
              <span>海 岸 来 信</span><em>{{ author.name }}&emsp;/&emsp;十二月刊</em><b>↓</b>
            </button>
          </section>
        </template>
        <div class="wrap grid">
          <aside v-if="!slug" id="about">
            <div class="profile">
              <img :src="author.avatar" alt="" />
              <div>
                <h1>
                  {{ layout === 'b' ? '你好，我是 ' : '' }}<strong>{{ author.name }}</strong>
                </h1>
                <p v-if="demo">{{ author.intro }}</p>
                <p v-if="demo && layout === 'b' && current">
                  最近在写<a :href="back + '&post=' + current.slug" @click="save(current)">《{{ current.title }}》</a>
                </p>
                <a :href="author.github">GitHub ↗</a>
              </div>
            </div>
            <figure v-if="layout === 'b'">
              <img src="/desk.png" alt="靠海的书桌" />
              <figcaption>01&emsp;/&emsp;午后的工作台</figcaption>
            </figure>
            <details v-if="layout === 'a' && demo && ready" :open="!matchMediaSmall">
              <summary>站内小记</summary>
              <p>{{ author.notice }}</p>
              <small>正在听</small>
              <p>{{ shelf[2]?.[1] }}</p>
            </details>
          </aside>
          <section id="writing">
            <div class="heading">
              <h2>{{ layout === 'b' ? '手记索引' : '最新文章' }}</h2>
              <select v-if="ready" v-model="filter" aria-label="分类">
                <option value="">全部分类</option>
                <option v-for="cat in new Set(rows.map((p) => p.category).filter(Boolean))" :key="cat">
                  {{ cat }}
                </option>
              </select>
            </div>
            <div v-if="!ready" role="status">
              <p>
                {{ phase === 'error' ? '文章加载失败' : phase === 'empty' ? '暂无文章' : '正在加载…' }}
              </p>
              <button v-if="phase === 'error'" @click="load(true)">重试 ↗</button>
            </div>
            <a
              v-for="(p, i) in list"
              :id="p.slug"
              :key="p.slug"
              class="row"
              :href="back + '&post=' + p.slug"
              @click="save(p)"
            >
              <em v-if="layout === 'b'">{{ String(i + 1).padStart(2, '0') }}</em>
              <div>
                <small>{{ p.date.replaceAll('-', ' / ') }}&emsp;{{ p.category }}</small>
                <h3>{{ p.title }}</h3>
                <p v-if="layout === 'a' || (layout === 'c' && !i)">{{ p.excerpt }}</p>
              </div>
              <img
                v-if="p.cover && layout !== 'b' && (layout === 'a' || !i)"
                loading="lazy"
                :src="p.cover"
                alt=""
              />
              <span v-else>↗</span></a>
          </section>
          <section v-if="!slug && demo && ready" id="life">
            <h2>生活剪影</h2>
            <a href="/train.png"><img src="/train.png" alt="相册 · 海边道口" /></a>
            <div v-for="[name, text] in shelf" :key="name">
              <small>{{ name }}</small>
              <p>{{ text }}</p>
            </div>
          </section>
        </div>
      </main>
      <LifeHub v-if="life || musicVisited" :active="life" :scene="scene" :mode="mode" :still="still" />
      <footer v-if="!scene || !landing" class="wrap" :class="{ quiet: landing }">
        <span v-if="staticPreview">{{ publishedPostsOnly ? '已发布稿件 · 其他栏目含演示内容' : publicPages ? '沿海手记 · 含演示内容' : '本地预览 · 含演示内容' }}</span>
        <a v-else href="/">壁纸与原型</a>
        <label v-if="scene">外观
          <select aria-label="外观" :value="preference" @change="chooseTheme(($event.target as HTMLSelectElement).value)">
            <option value="system">跟随系统</option>
            <option value="time">定时 · 19:00–07:00 深色</option>
            <option value="light">浅色</option>
            <option value="dark">深色</option>
          </select>
        </label>
        <button v-if="landing" @click="welcomePage?.edit()">{{ welcome.edit }}</button>
        <label v-if="!staticPreview && home && !landing">预览数据&emsp;<select :value="mode" @change="change">
          <option v-for="(label, key) in modes" :key="key" :value="key">{{ label }}</option>
        </select></label>
      </footer>
    </div>
    <button
      v-if="musicVisited && player.currentTrack && !(life && route.query.tab==='music') && !wallpaper"
      class="mini-play" @click="player.togglePlay"
    >
      {{ player.isPlaying?'暂停':'继续播放' }} · {{ player.currentTrack.title }}
    </button>
    <SearchDesk v-if="scene" ref="searchDesk" :mode="mode" :scene="scene" :disabled="wallpaper" @open="open=false; idle=false" />
    <MobileNav v-if="scene && !landing" :paths="navPages" :scene="scene" :mode="mode" :still="still" />
    <dialog v-if="scene" ref="profile" class="bio" aria-label="关于">
      <img :src="author.avatar" alt="" />
      <h2>{{ appearance?.name ?? author.name }}</h2>
      <p>{{ (appearance?.intro ?? author.intro).replace(/\*\*([^*\n]+)\*\*/g, '$1') }}</p>
      <a :href="author.github">GitHub ↗</a>&emsp;
      <RouterLink :to="{path:'/d/about',query:{scene,mode}}" @click="profile?.close()">关于我 →</RouterLink>
      <button autofocus @click="profile?.close()">关闭</button>
    </dialog>
    <button v-if="scene && landing && wallpaper" ref="restore" class="restore" aria-label="返回首页" @click="wallpaper = false" />
  </div>
</template>
