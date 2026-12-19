<script setup lang="ts">
import { computed, ref, watch, onBeforeUnmount } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { section, labels, type Post } from './edition';
const props = defineProps<{ rows: Post[]; phase: string; mode: string; menuOpen: boolean }>();
const emit = defineEmits<{ request: []; retry: []; close: [] }>();
const route = useRoute();
const router = useRouter();
const variant = computed(() => route.query.scene === 'bay' || route.query.scene === 'window');
const activeCategory = ref('');
const expanded = ref(false);
const toggle = ref<HTMLButtonElement>();
const groups = computed(() => {
  const map = new Map<string, Post[]>();
  for (const post of props.rows) {
    if (section(post, props.mode) !== 0) continue;
    const name = post.category || '未分类';
    const list = map.get(name) ?? [];
    list.push(post);
    map.set(name, list);
  }
  return [...map];
});
const activeGroup = computed(
  () => groups.value.find(([name]) => name === activeCategory.value) ?? groups.value[0],
);
function articleLocation(category?: string, post?: string) {
  return { path: '/d/articles', query: { mode: props.mode, scene: route.query.scene, category, post } };
}
let leaveTimer: number | undefined;
function cancelLeave() {
  window.clearTimeout(leaveTimer);
}
onBeforeUnmount(cancelLeave);
function leave(event: PointerEvent) {
  if (event.pointerType !== 'mouse' || props.menuOpen) return;
  leaveTimer = window.setTimeout(() => (expanded.value = false), 170);
}
function show() {
  cancelLeave();
  expanded.value = true;
  emit('request');
}
function retry() {
  toggle.value?.focus({ preventScroll: true });
  emit('retry');
}
function escape() {
  if (!expanded.value) return;
  expanded.value = false;
  toggle.value?.focus();
}
function close() {
  expanded.value = false;
  emit('close');
}
watch(
  () => props.menuOpen,
  () => (expanded.value = false),
);
</script>
<template>
  <div
    class="article-nav"
    @pointerenter="$event.pointerType === 'mouse' && !menuOpen && show()"
    @pointerleave="leave" @focusin="cancelLeave"
    @focusout="
      !($event.currentTarget as HTMLElement).contains($event.relatedTarget as Node) && (expanded = false)
    "
    @keydown.esc.stop="escape"
    @keydown.down.prevent="show"
  >
    <RouterLink :to="variant ? articleLocation() : { path: '/d/articles', query: $route.query }" @click="close">{{
      labels.coast[1]
    }}</RouterLink>
    <button
      ref="toggle"
      type="button"
      :aria-label="expanded ? '收起文章栏目' : '展开文章栏目'"
      :aria-expanded="expanded"
      aria-controls="article-index"
      @click="expanded ? (expanded = false) : show()"
    >
      <svg viewBox="0 0 24 24"><path d="M6 9l6 6 6-6" /></svg>
    </button>
    <div v-if="expanded" id="article-index" class="bridge" @pointerenter="cancelLeave">
      <div class="catalog">
        <p v-if="phase === 'loading'" role="status">正在加载文章…</p>
        <button v-else-if="phase === 'error'" @click="retry">加载失败，重试</button>
        <p v-else-if="!groups.length">暂无文章</p>
        <div v-else-if="variant && activeGroup" class="category-index">
          <ul aria-label="文章栏目">
            <li
              v-for="[name] in groups"
              :key="name"
              :class="{ active: activeGroup[0] === name }"
              @pointerenter="$event.pointerType === 'mouse' && (activeCategory = name)"
              @focusin="activeCategory = name"
            >
              <RouterLink :to="articleLocation(name)" @click="close">{{ name }}</RouterLink>
              <button
                type="button"
                :aria-label="'预览' + name + '文章'"
                aria-controls="category-articles"
                :aria-pressed="activeGroup[0] === name"
                @click="activeCategory = name"
              >
                ›
              </button>
            </li>
          </ul>
          <section id="category-articles" :aria-label="activeGroup[0]">
            <a
              v-for="p in activeGroup[1]"
              :key="p.slug"
              :href="router.resolve(articleLocation(activeGroup[0], p.slug)).href"
            >{{ p.title }}</a>
          </section>
        </div>
        <template v-else>
          <section v-for="[name, items] in groups" :key="name">
            <h3>{{ name }}</h3>
            <a v-for="p in items" :key="p.slug" :href="'/d/articles?mode=' + mode + '&post=' + p.slug">{{
              p.title
            }}</a>
          </section>
        </template>
      </div>
    </div>
  </div>
</template>
<style scoped>
.article-nav {
  display: flex;
  align-items: center;
}
.article-nav > button {
  width: 26px;
  display: grid;
  place-items: center;
}
svg {
  width: 15px;
}
[aria-expanded='true'] svg {
  transform: rotate(180deg);
}
.bridge {
  position: absolute;
  right: 0;
  top: calc(50% + 21px);
  padding-top: 14px;
  width: min(740px, 86vw);
}
.catalog {
  background: var(--paper);
  border: 1px solid var(--edge);
  box-shadow: 0 14px 32px #13283212;
  padding: 26px 30px;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 24px 32px;
  max-height: 68svh;
  overflow: auto;
}
.catalog section {
  min-width: 0;
}
.catalog h3 {
  font-size: 17px;
  color: var(--accent);
  border-bottom: 1px solid var(--edge);
  padding-bottom: 9px;
  margin-bottom: 6px;
}
.article-nav .catalog a {
  display: block;
  text-align: left;
  line-height: 1.65;
  padding: 7px 0;
  text-wrap: pretty;
}
.category-index {
  grid-column: 1 / -1;
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 2fr);
  gap: clamp(12px, 3vw, 30px);
}
.category-index ul {
  padding: 0 clamp(8px, 2vw, 24px) 0 0;
  margin: 0;
  list-style: none;
  border-right: 1px solid var(--edge);
}
.category-index li {
  display: flex;
  align-items: stretch;
}
.category-index li a {
  flex: 1;
}
.category-index li.active {
  color: var(--accent);
  font-weight: bold;
}
.category-index li button {
  min-width: 32px;
}
@media (max-width: 700px) {
  .article-nav {
    flex-wrap: wrap;
    justify-content: center;
  }
  .article-nav > button {
    width: 44px;
    margin-right: -44px;
  }
  .bridge {
    position: static;
    width: 100%;
    padding: 0;
  }
  .catalog {
    grid-template-columns: 1fr;
    box-shadow: none;
    padding: 16px;
    border: 0;
    border-block: 1px solid var(--edge);
    gap: 16px;
    max-height: none;
  }
}
</style>
