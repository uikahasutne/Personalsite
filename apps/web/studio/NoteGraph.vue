<script setup lang="ts">
import { computed } from 'vue';
import type { Post } from './edition';

const props = defineProps<{ slug: string; notes: Post[] }>();
const emit = defineEmits<{ open: [slug: string] }>();

const copy = {
  title: '知识关联',
  cache: '缓存命中',
  query: '慢查询',
  paging: '游标分页',
  testing: '状态机测试',
};
const topics = [
  { slug: 'cache-hit-rate', label: copy.cache, x: 24, y: 24 },
  { slug: 'slow-query-notes', label: copy.query, x: 76, y: 24 },
  { slug: 'cursor-pagination', label: copy.paging, x: 76, y: 69 },
  { slug: 'state-machine-testing', label: copy.testing, x: 24, y: 69 },
];
const connections = [
  { from: 'cache-hit-rate', to: 'slow-query-notes' }, // Cache misses still pay for the underlying query.
  { from: 'slow-query-notes', to: 'cursor-pagination' }, // List queries depend on indexes and pagination.
  { from: 'cursor-pagination', to: 'state-machine-testing' }, // Page transitions have loading, success, and error states.
  { from: 'cache-hit-rate', to: 'cursor-pagination' }, // A cursor identifies a distinct page for caching.
];

const nodes = computed(() =>
  topics.flatMap((topic) => {
    const note = props.notes.find(({ slug }) => slug === topic.slug);
    return note ? [{ ...topic, title: note.title }] : [];
  }),
);
const lines = computed(() =>
  connections.flatMap(({ from, to }) => {
    const start = nodes.value.find((node) => node.slug === from);
    const end = nodes.value.find((node) => node.slug === to);
    return start && end ? [{ start, end }] : [];
  }),
);
const related = computed(() =>
  nodes.value.filter(({ slug }) =>
    lines.value.some(
      ({ start, end }) =>
        (start.slug === props.slug && end.slug === slug) ||
        (end.slug === props.slug && start.slug === slug),
    ),
  ),
);
</script>

<template>
  <section v-if="related.length" class="note-graph" :aria-label="copy.title">
    <h3>{{ copy.title }}</h3>
    <div class="graph">
      <svg viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true">
        <line
          v-for="{ start, end } in lines"
          :key="start.slug + end.slug"
          :x1="start.x"
          :y1="start.y"
          :x2="end.x"
          :y2="end.y"
          :class="{ active: start.slug === slug || end.slug === slug }"
          vector-effect="non-scaling-stroke"
        />
      </svg>
      <button
        v-for="node in nodes"
        :key="node.slug"
        type="button"
        class="topic"
        :style="{ left: node.x + '%', top: node.y + '%' }"
        :aria-current="node.slug === slug ? 'true' : undefined"
        :aria-label="node.label + ' · ' + node.title"
        @click="node.slug !== slug && emit('open', node.slug)"
      >
        <span aria-hidden="true" class="dot"></span>
        {{ node.label }}
      </button>
    </div>
    <ul>
      <li v-for="note in related" :key="note.slug">
        <button type="button" @click="emit('open', note.slug)">
          <span>{{ note.title }}</span><span aria-hidden="true">↗</span>
        </button>
      </li>
    </ul>
  </section>
</template>

<style scoped>
.note-graph {
  min-inline-size: 205px;
  color: var(--ink);
}

h3 {
  margin: 0;
  font-size: 0.9rem;
  font-weight: 650;
}

.graph {
  position: relative;
  height: 134px;
  margin-block: 10px 4px;
}

svg {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  pointer-events: none;
}

line {
  stroke: var(--edge);
  stroke-width: 1.25;
}

line.active {
  stroke: var(--accent);
  opacity: 0.6;
}

button {
  font: inherit;
  cursor: pointer;
}

button:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: 3px;
}

.topic {
  position: absolute;
  display: grid;
  justify-items: center;
  gap: 3px;
  min-height: 30px;
  translate: -50% -11px;
  padding: 5px 6px 3px;
  border: 0;
  border-radius: 4px;
  background: var(--paper);
  color: var(--muted);
  font-size: 0.72rem;
  white-space: nowrap;
}

.dot {
  width: 12px;
  height: 12px;
  border: 1.5px solid var(--muted);
  border-radius: 50%;
}

.topic[aria-current='true'] {
  color: var(--ink);
  font-weight: 700;
  cursor: default;
}

.topic[aria-current='true'] .dot {
  border-color: var(--accent);
  background: var(--accent);
}

.topic:hover {
  color: var(--accent);
}

ul {
  margin: 0;
  padding: 0;
  list-style: none;
}

li {
  border-top: 1px solid var(--edge);
}

li button {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  width: 100%;
  padding: 9px 0;
  border: 0;
  background: transparent;
  color: var(--ink);
  text-align: start;
  font-size: 0.78rem;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

li button:hover,
li button span:last-child {
  color: var(--accent);
}
</style>
