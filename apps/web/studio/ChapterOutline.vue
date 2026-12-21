<script setup lang="ts">
import { site } from './site';
import { computed, onMounted, ref, watch } from 'vue';
const props = defineProps<{
  toc: { text: string; id: string; level: number }[];
  active: string;
  visible: boolean;
  label: string;
}>();
defineEmits<{ jump: [id: string] }>();
const folded = ref(new Set<string>());
const outlineQuery = ref('');
const chapters = computed(() => {
  const parents: typeof props.toc = [];
  let number = 0;
  return props.toc.map((item, index) => {
    while (parents.length && parents.at(-1)!.level >= item.level) parents.pop();
    const ancestors = parents.map((parent) => parent.id);
    parents.push(item);
    if (!ancestors.length) number++;
    return { ...item, number, ancestors, branch: (props.toc[index + 1]?.level ?? 0) > item.level };
  });
});
const matches = computed(() => {
  const q = outlineQuery.value.trim().toLowerCase();
  return chapters.value.filter((item) =>
    q ? item.text.toLowerCase().includes(q) : !item.ancestors.some((id) => folded.value.has(id)),
  );
});
const selected = computed(() => {
  const item = chapters.value.find((row) => row.id === props.active);
  if (!item || outlineQuery.value.trim()) return props.active;
  return item.ancestors.find((id) => folded.value.has(id)) ?? item.id;
});
function toggleChapter(id: string) {
  if (!folded.value.delete(id)) folded.value.add(id);
}
const outline = ref<HTMLElement>();

function revealSelection() {
  const list = outline.value;
  if (!list) return;
  const item = list.querySelector('[aria-current]');
  if (!item) {
    list.scrollTop = 0;
    return;
  }
  const bounds = list.getBoundingClientRect();
  const row = item.getBoundingClientRect();
  if (row.top < bounds.top - 1) list.scrollTop += row.top - bounds.top;
  else if (row.bottom > bounds.bottom + 1) list.scrollTop += row.bottom - bounds.bottom;
}
onMounted(revealSelection);
watch([selected, outlineQuery, () => props.visible, matches], revealSelection, { flush: 'post' });
</script>
<template>
  <div v-if="toc.length" role="navigation" class="note-outline" :aria-label="label">
    <div class="outline-header">
      <h2>
        {{ label }} <small>{{ toc.length }}</small>
      </h2>
      <button
        v-if="!outlineQuery.trim() && chapters.some((item) => item.branch)"
        @click="
          folded = folded.size
            ? new Set()
            : new Set(chapters.filter((item) => item.branch).map((item) => item.id))
        "
      >
        {{ folded.size ? '全部展开' : '全部折叠' }}
      </button>
    </div>
    <label class="search"><svg viewBox="0 0 24 24" aria-hidden="true">
      <circle cx="10" cy="10" r="6.5" />
      <path d="m15 15 6 6" /></svg><input
      v-model="outlineQuery"
      type="search"
      aria-label="搜索章节"
      placeholder="搜索章节"
      @keydown.esc.stop="outlineQuery = ''"
    /></label>
    <div ref="outline" class="chapters">
      <p v-if="!matches.length" role="status">没有匹配的章节</p>
      <div
        v-for="item in matches"
        :key="item.id"
        class="chapter"
        :class="{ current: selected === item.id }"
        :style="{ '--depth': item.ancestors.length }"
      >
        <button
          type="button"
          class="jump"
          :aria-current="selected === item.id ? 'location' : undefined"
          @click="$emit('jump', item.id)"
        >
          <span v-if="!item.ancestors.length && site?.studio.numbers !== false" class="number" aria-hidden="true">{{
            String(item.number).padStart(2, '0')
          }}</span>
          <span v-else-if="item.ancestors.length" class="guide" aria-hidden="true"></span>
          <span>{{ item.text }}</span>
        </button>
        <button
          v-if="item.branch && !outlineQuery.trim()"
          class="fold"
          :aria-expanded="!folded.has(item.id)"
          :aria-label="(folded.has(item.id) ? '展开' : '折叠') + item.text"
          @click="toggleChapter(item.id)"
        >
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m9 6 6 6-6 6" /></svg>
        </button>
      </div>
    </div>
  </div>
</template>
<style scoped>
.note-outline {
  min-width: 0;
}
.outline-header,
.chapter,
.search,
h2 {
  display: flex;
  align-items: center;
}
.outline-header {
  justify-content: space-between;
}
h2 {
  gap: 9px;
  margin: 0;
  font-size: 16px;
  letter-spacing: 0.06em;
}
small,
.number {
  font:
    500 12px/1.5 ui-monospace,
    Consolas,
    monospace;
  letter-spacing: 0;
  color: var(--muted);
}
.outline-header button,
.chapters p {
  min-height: 32px;
  font-size: 12px;
  color: var(--muted);
}
.search {
  gap: 7px;
  border-radius: 8px;
  background: color-mix(in srgb, var(--ink) 5%, transparent);
  margin: 10px 0 12px;
  padding: 0 10px;
  color: var(--muted);
}
.search:focus-within {
  outline: 1px solid var(--accent);
}
svg {
  flex: none;
  width: 16px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.7;
  stroke-linecap: round;
  stroke-linejoin: round;
}
.search input {
  appearance: none;
  border: 0;
  outline: 0;
  min-width: 0;
  width: 100%;
  height: 35px;
  padding: 0;
  background: transparent;
  font: inherit;
  font-size: 13px;
  color: var(--ink);
}
.search input::placeholder {
  color: var(--muted);
}
.chapters {
  max-height: min(54svh, 520px);
  overflow: auto;
  scrollbar-width: thin;
  scrollbar-color: var(--edge) transparent;
  padding-right: 3px;
}
.chapter {
  border-radius: 6px;
  color: var(--ink);
}
.jump {
  display: flex;
  align-items: baseline;
  flex: 1;
  min-width: 0;
  min-height: 36px;
  padding: 8px 5px 8px 8px;
  text-align: left;
  font-size: 14px;
  line-height: 1.5;
  overflow-wrap: anywhere;
  gap: 9px;
}
.number {
  flex: none;
  color: var(--accent);
  min-width: 16px;
}
.guide {
  align-self: stretch;
  margin: -8px 0 -8px calc(6px + var(--depth) * 12px);
  border-left: 1px solid var(--edge);
  width: 7px;
  flex: none;
}
.guide + span {
  font-size: 13px;
  color: var(--muted);
}
.fold {
  display: grid;
  place-items: center;
  width: 28px;
  min-height: 32px;
  color: var(--muted);
}
.fold[aria-expanded='true'] svg {
  transform: rotate(90deg);
}
.chapter:hover {
  background: color-mix(in srgb, var(--ink) 4%, transparent);
}
.chapter.current {
  background: color-mix(in srgb, var(--accent) 10%, transparent);
  box-shadow: inset 3px 0 var(--accent);
}
.chapter.current .jump,
.chapter.current .guide + span,
.jump:hover .guide + span,
.fold:hover,
.outline-header button:hover {
  color: var(--accent);
}
.chapter.current .jump {
  font-weight: 600;
}
.chapters button:focus-visible {
  outline-offset: -2px;
}
@media (pointer: coarse) {
  .jump,
  .fold {
    min-height: 44px;
  }
  .fold {
    width: 40px;
  }
}
</style>
