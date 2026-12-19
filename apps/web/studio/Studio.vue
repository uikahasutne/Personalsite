<script setup lang="ts">
import { ref, computed, defineAsyncComponent, nextTick, watchEffect } from 'vue';
import { editions, modes, labels, author, shelf, read, type Post } from './edition';
import CoastHome from './CoastHome.vue';
const coast = ref<InstanceType<typeof CoastHome>>();
function navigate(i: number) {
  open.value = false;
  if (layout === 'd') coast.value?.navigate(i);
  else jump(['app', 'writing', 'life', 'about'][i]!);
}
const Reader = defineAsyncComponent(async () => {
  await import('@blog/markdown/style.css');
  return (await import('@blog/markdown')).MarkdownReader;
});
const params = new URLSearchParams(location.search);
const layout = location.pathname.slice(1).toLowerCase();
const home = ['a', 'b', 'c', 'd'].includes(layout);
const source = params.get('mode') || 'demo';
const mode = Object.hasOwn(modes, source) ? (source as keyof typeof modes) : 'demo';
const slug = params.get('post') || '';
const back = '/' + layout + '?mode=' + encodeURIComponent(mode);
const dark = ref(
  localStorage.studioTheme
    ? localStorage.studioTheme === 'dark'
    : matchMedia('(prefers-color-scheme: dark)').matches,
);
watchEffect(() => {
  const theme = dark.value ? 'dark' : 'light';
  document.documentElement.dataset.theme = theme;
  document.documentElement.className = layout === 'b' ? 'print' : '';
});
function toggle() {
  dark.value = !dark.value;
  localStorage.studioTheme = dark.value ? 'dark' : 'light';
}
const matchMediaSmall = matchMedia('(max-width:700px)').matches;
const open = ref(false);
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
  if (open.value) document.querySelector<HTMLButtonElement>('nav button')?.focus();
}
function save(p: Post) {
  sessionStorage.setItem(back, JSON.stringify({ y: scrollY, slug: p.slug, filter: filter.value }));
}
async function load(retry = false) {
  phase.value = 'loading';
  if (mode === 'loading') return;
  try {
    rows.value = await read(mode, slug, retry);
    phase.value = rows.value.length ? 'ready' : 'empty';
    document.title =
      (slug ? current.value?.title : editions[layout as keyof typeof editions]) + ' · ' + author.site;
    if (!slug && sessionStorage[back]) {
      const saved = JSON.parse(sessionStorage[back]);
      sessionStorage.removeItem(back);
      filter.value = saved.filter;
      await nextTick();
      await new Promise(requestAnimationFrame);
      document.getElementById(saved.slug)?.focus({ preventScroll: true });
      window.scrollTo(0, saved.y);
    }
  } catch {
    phase.value = 'error';
  }
}
if (home) void load();
function change(event: Event) {
  location.assign('/' + layout + '?mode=' + (event.target as HTMLSelectElement).value);
}
function jump(id: string) {
  open.value = false;
  document.getElementById(id)?.scrollIntoView({
    behavior: matchMedia('(prefers-reduced-motion:reduce)').matches ? 'instant' : 'smooth',
  });
}
</script>
<template>
  <div :class="[layout, { story: slug }]" @keydown.esc="open = false">
    <header
      @focusout="
        !($event.currentTarget as HTMLElement).contains($event.relatedTarget as Node) && (open = false)
      "
    >
      <div class="bar">
        <a class="brand" :href="slug ? back : home ? '#' : '/'"><img :src="author.avatar" alt="" />{{ author.site
        }}<small v-if="home && !slug" class="badge">{{ modes[mode] }}</small></a>
        <nav v-if="home && !slug" :class="{ open }">
          <button
            v-for="(name, i) in layout === 'd' ? labels.coast : labels.zh"
            v-show="layout === 'd' || i !== 2 || (demo && ready)"
            :key="name"
            @click="navigate(i)"
          >
            {{ name }}
          </button>
        </nav>
        <a v-else-if="slug" :href="back">← 返回首页</a>
        <div class="tools">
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
    <main v-if="!home" class="compare wrap">
      <h1>首页原型评审</h1>
      <p>同一组演示手记，四种翻阅方式。页脚可切换数据。</p>
      <a v-for="(label, key) in editions" :key="key" :href="'/' + key"><img :src="'/' + { a: 'train', b: 'desk', c: 'hill', d: 'hill' }[key] + '.png'" alt="" />{{
        key.toUpperCase()
      }}&emsp;{{ label }} ↗</a>
    </main>
    <main v-else-if="slug && current" class="reader wrap">
      <aside><img :src="author.avatar" alt="" />{{ author.name }}</aside>
      <article>
        <small>{{ current.date }}&emsp;/&emsp;{{ current.category }}</small>
        <h1>{{ current.title }}</h1>
        <img v-if="current.cover" class="cover" :src="current.cover" alt="" />
        <Reader :source="current.markdown" @toc="toc = $event" />
        <a :href="back">← 继续翻阅</a>
      </article>
      <aside v-if="toc.length">
        目录<button v-for="item in toc" :key="item.id" @click="jump(item.id)">{{ item.text }}</button>
      </aside>
    </main>
    <CoastHome
      v-else-if="layout === 'd' && !slug"
      ref="coast"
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
    <footer class="wrap">
      <a href="/">对比首页原型</a>
      <label v-if="home">预览数据&emsp;<select :value="mode" @change="change">
        <option v-for="(label, key) in modes" :key="key" :value="key">{{ label }}</option>
      </select></label>
    </footer>
  </div>
</template>
