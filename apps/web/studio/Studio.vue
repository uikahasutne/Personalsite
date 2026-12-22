<script setup lang="ts">
import { onUnmounted, ref, watch, computed, defineAsyncComponent, nextTick, watchEffect } from 'vue';
import { pages, labels, author, publishedPostsOnly, read, type Post } from './edition';
import { useRoute, useRouter } from 'vue-router';
import { useScenery } from './scenery';
import SeaBreeze from './SeaBreeze.vue';
import { site, preview } from './site';
import { sections } from '../../../packages/studio-settings';
import { defaults, useAppearance } from './theme';
import { usePlayerStore } from '../src/stores/player';
import ArticleMenu from './ArticleMenu.vue';
import WelcomePage from './WelcomePage.vue';
import './panorama.css';
import './writing.css';
import ArticleShelf from './ArticleShelf.vue';
import NoteLibrary from './NoteLibrary.vue';
import LifeHub from './LifeHub.vue';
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
const mode = import.meta.env.MODE === 'static-preview' ? 'demo' : 'api';
const scene = new URLSearchParams(location.search).get('scene') === 'window' ? 'window' : 'bay';
const slug = computed(() => page.value === 1 && typeof route.query.post === 'string' ? route.query.post : '');
const personal = useAppearance(value => { dark.value=value; });
const appearance = computed(() => {
  const saved = site.value;
  if (!saved) return personal.value;
  const base = personal.value ?? defaults;
  return {...base, name:saved.studio.title || saved.name, intro:saved.signature,
    quotes:false, sparkle:saved.studio.sparkle, particles:saved.particles,
    socials:saved.socials.map(link=>({...link,icon:link.url.includes('github.com/')?'github':'globe',newTab:true}))};
});
const navPages = computed(() => site.value
  ? site.value.studio.nav.map(key=>pages[sections.indexOf(key)]!)
  : personal.value ? [pages[0]!,...personal.value.order,pages[6]!] : pages);
const wallpaperUrl = computed(() => {
  const bg = site.value?.backgrounds;
  if (!bg) return undefined;
  const q = route.query;
  switch(page.value) {
    case 0: return bg.home;
    case 1: return (slug.value ? bg.articleDetail : q.category ? bg.categories : q.month ? bg.archives : q.q ? bg.tags : '') || bg.articles;
    case 2: return bg.notes;
    case 3: return (q.tab==='music'?bg.music:q.tab==='games'?bg.games:q.tab==='album'?bg.albums:'') || bg.moments;
    case 4: return bg.projects;
    case 5: return bg.about;
    case 6: return q.tab==='board' ? bg.guestbook : bg.links;
    default: return undefined;
  }
});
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
const writing = computed(() => !!scene && page.value === 1);
const library = computed(() => !!scene && page.value === 2 && !slug.value);
const life = computed(() => !!scene && page.value === 3 && !slug.value);
const musicVisited = ref(false);
const player = usePlayerStore();
watchEffect(() => {
  if (life.value && route.query.tab === 'music') musicVisited.value = true;
});
const back = computed(() => {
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
const themeOptions = [
  {id:'system',name:'跟随系统',icon:'M5 4h14a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2ZM12 17v3m-4 0h8'},
  {id:'time',name:'定时',hint:'定时 · 19:00–07:00 深色',icon:'M21 12a9 9 0 1 1-18 0 9 9 0 1 1 18 0ZM12 7v5l3 2'},
  {id:'light',name:'浅色',icon:'M16 12a4 4 0 1 1-8 0 4 4 0 1 1 8 0ZM12 2v2m0 16v2M2 12h2m16 0h2M5 5l1.4 1.4m11.2 11.2L19 19M5 19l1.4-1.4M17.6 6.4 19 5'},
  {id:'dark',name:'深色',icon:'M20.7 14A9 9 0 0 1 10 3.3 9 9 0 1 0 20.7 14Z'},
];
const preference = ref((!preview && localStorage.studioTheme) || site.value?.studio.theme || 'system');
watch(() => site.value?.studio.theme, value => {
  if (value && (preview || !localStorage.studioTheme)) { preference.value=value; syncTheme(); }
});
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
});
function chooseTheme(value:string){
  preference.value=value;
  if (!preview) localStorage.studioTheme=value;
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
const still = computed(() => systemStill.value || paused.value || site.value?.motion === false);
const { imageSource, previousImage, accent } = useScenery(appearance,dark,landing,still,wallpaperUrl);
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
{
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
const current = computed(() => rows.value[0]);
async function menu() {
  open.value = !open.value;
  await nextTick();
  if (open.value) document.querySelector<HTMLButtonElement>('nav :is(a,button)')?.focus();
}
let generation = 0;
async function load(retry = false) {
  const request = ++generation;
  phase.value = 'loading';
  try {
    const result = await read(mode, slug.value, retry);
    if (request !== generation) return;
    rows.value = result;
    phase.value = rows.value.length ? 'ready' : 'empty';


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
{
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

      if (i > 0 && i < 4 && !life.value) ensureLoaded();
    },
    { immediate: true },
  );
}
watchEffect(() => {
  const saved = site.value;
  const title = saved?.seo.title || saved?.name || author.site;
  const note = route.query.note && rows.value.find(p=>p.slug===route.query.note);
  document.title = (slug.value ? current.value?.title ?? '文章' : note ? note.title : labels.coast[page.value] ?? '首页') + ' · ' + title;
  document.querySelector<HTMLMetaElement>('meta[name=description]')!.content = saved?.seo.description || saved?.signature || author.intro;
  document.querySelector<HTMLLinkElement>('link[rel=icon]')!.href = saved?.logo || '/mark.svg';
  if (saved) player.applySettings(saved.player);
});
const siteStyle = computed(() => {
  const config = site.value;
  if (!config) return {'--home-tint':accent.value};
  const tint = dark.value ? 'color-mix(in srgb,'+config.accent+' 48%,white)' : config.accent;
  return {'--accent':tint, '--home-tint':'color-mix(in srgb,'+config.accent+' 45%,white)',
    '--surface-opacity':config.opacity+'%', '--surface-blur':config.blur+'px',
    fontFamily: config.font==='serif'?'Georgia, STSong, serif':config.font==='sans'?'Arial, sans-serif':undefined};
});
</script>
<template>
  <div
    :class="['d', composition, { entering, desk: appearance ? imageSource === '/desk.png' : scene === 'window', story: slug, still, landing, writing, library, life, panorama: scene, idle, wallpaper: wallpaper && landing }]"
    :style="siteStyle"
    :data-season="season"
    @pointermove="drift"
    @keydown.esc="open = false; wallpaper = false"
  >
    <div ref="backdrop" class="backdrop" :class="{configured:appearance}" :style="backgroundStyle" aria-hidden="true" @animationend.self="entering=false">
      <img
        v-if="previousImage" :key="previousImage" class="previous-wallpaper" :src="previousImage" alt=""
        @animationend="previousImage=undefined"
      />
    </div>
    <SeaBreeze v-if="!still && appearance?.particles !== false" ref="breeze" />
    <header
      @focusout="
        !($event.currentTarget as HTMLElement).contains($event.relatedTarget as Node) && (open = false)
      "
    >
      <div class="bar">
        <RouterLink class="brand" :to="slug ? back : '/d'">
          <img v-if="site?.logo" class="site-logo" :src="site.logo" alt="" /><span>{{ site?.name || '沿海手记' }}</span>
        </RouterLink>
        <nav v-if="!slug" ref="navigation" :class="{ open }">
          <template v-for="path in navPages" :key="path">
            <ArticleMenu
              v-if="path === pages[1] || path === pages[2]"
              :notes="path === pages[2]"
              :rows="rows"
              :mode="mode"
              :phase="phase"
              :menu-open="open"
              @request="ensureLoaded"
              @retry="load(true)"
              @close="open = false"
            />
            <RouterLink v-else :to="{ path, query: { mode, scene } }" @click="open = false">{{
              labels.coast[pages.indexOf(path)]
            }}</RouterLink>
          </template>
        </nav>
        <RouterLink v-else-if="slug && scene" :to="back">← 返回{{ page === 1 ? '文章' : '首页' }}</RouterLink>
        <div class="tools">
          <button v-if="scene" aria-label="站内搜索" title="站内搜索 (Ctrl + K)" aria-keyshortcuts="Control+k Meta+k" @click="searchDesk?.show()">
            <svg viewBox="0 0 24 24"><circle cx="10" cy="10" r="7" /><path d="m15 15 6 6" /></svg>
          </button>
          <RouterLink
            v-if="scene && !slug && site?.player.enabled !== false" class="to-music" :to="{path:'/d/life',query:{scene,mode,tab:'music'}}"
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
            v-if="!slug && !systemStill && site?.motion !== false"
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
            v-if="!slug"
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
      <template v-if="life" />
      <StudioDirectory v-else-if="scene && page >= 4" :key="route.path" :mode="mode" />
      <NoteLibrary v-else-if="library" :rows="rows" :phase="phase" :mode="mode" :still="still" @retry="load(true)" />
      <ArticleShelf v-else-if="writing && !slug" :rows="rows" :phase="phase" :scene="scene" :mode="mode" @retry="load(true)" />
      <EssayPage v-else-if="writing && current" :key="slug" :post="current" :mode="mode" :still="still" :back="back" />
      <main v-else-if="writing" class="state" role="status">
        {{ phase==='loading'?'正在加载文章…':phase==='error'?'文章加载失败':'未找到文章' }}
        <button v-if="phase==='error'" @click="load(true)">重试</button>
      </main>
      <WelcomePage v-else ref="welcomePage" :appearance="appearance" :scene="composition" :still="still" @scatter="breeze?.scatter" @about="showProfile" />
      <LifeHub v-if="life || musicVisited" :active="life" :scene="scene" :mode="publishedPostsOnly ? 'api' : mode" :still="still" />
      <footer v-if="!scene || !landing" class="wrap" :class="{ quiet: landing }">
        <span>{{ site?.footer || site?.name || '沿海手记' }}</span>
        <div v-if="scene" class="theme-switch" role="group" aria-label="外观">
          <button
            v-for="option in themeOptions" :key="option.id" type="button"
            :title="option.hint || option.name" :aria-label="option.hint || option.name"
            :aria-pressed="preference===option.id" @click="chooseTheme(option.id)"
          >
            <svg
              width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor"
              stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"
            >
              <path :d="option.icon" />
            </svg>
            <span v-if="preference===option.id">{{ option.name }}</span>
          </button>
        </div>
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
      <img :src="site?.avatar || author.avatar" alt="" />
      <h2>{{ appearance?.name ?? author.name }}</h2>
      <p>{{ (appearance?.intro ?? author.intro).replace(/\*\*([^*\n]+)\*\*/g, '$1') }}</p>
      <a v-for="link in appearance?.socials ?? defaults.socials" :key="link.url" :href="link.url">{{ link.label }} ↗ </a>&emsp;
      <RouterLink :to="{path:'/d/about',query:{scene,mode}}" @click="profile?.close()">关于我 →</RouterLink>
      <button autofocus @click="profile?.close()">关闭</button>
    </dialog>
    <button v-if="scene && landing && wallpaper" ref="restore" class="restore" aria-label="返回首页" @click="wallpaper = false" />
  </div>
</template>

<style scoped>
.theme-switch {
  display:inline-flex;align-items:center;padding:2px;border-radius:16px;
  background:var(--paper);border:1px solid var(--edge);color:var(--muted);
}
.theme-switch button {
  display:flex;align-items:center;justify-content:center;gap:7px;min-width:44px;
  border-radius:13px;font-size:13px;white-space:nowrap;transition:background .18s,color .18s;
}
.theme-switch button:hover {color:var(--accent)}
.theme-switch button[aria-pressed=true] {
  background:color-mix(in srgb,var(--accent) 12%,var(--paper));color:var(--accent);padding:0 12px;
}
.theme-switch button:focus-visible {outline:2px solid var(--accent);outline-offset:-2px}
</style>
