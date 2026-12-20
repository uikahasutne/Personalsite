<script setup lang="ts">
import { notebookText as text } from './notebooks';
import { computed, ref } from 'vue';
import type { Post } from './edition';

const props = defineProps<{ live:boolean; slug: string; notes: Post[] }>();
const emit = defineEmits<{ open: [slug: string] }>();

const copy = {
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

type Link = {from:string; to:string};
const key = 'studio.noteLinks.'+(props.live?'api':'demo');
const error = ref(false);
const choice = ref('');
function stored():Link[] {
  try {
    const data = JSON.parse(localStorage.getItem(key) || '[]');
    if (Array.isArray(data)) return data.filter(edge=>typeof edge?.from==='string' && typeof edge?.to==='string');
  } catch { error.value = true; }
  return [];
}
const manual = ref(stored());
const edges = computed(()=>props.live ? manual.value : [...connections,...manual.value]);
const related = computed(()=>props.notes.filter(note=>edges.value.some(edge=>
  (edge.from===props.slug && edge.to===note.slug) || (edge.to===props.slug && edge.from===note.slug))));
const choices = computed(()=>props.notes.filter(note=>note.slug!==props.slug && !related.value.includes(note)));
function change(id:string, remove=false) {
  if (!id) return;
  const next = remove ? manual.value.filter(edge=>!matches(edge,id)) : [...manual.value,{from:props.slug,to:id}];
  try {
    localStorage.setItem(key, JSON.stringify(next));
    manual.value=next;
    choice.value='';
    error.value=false;
  } catch { error.value=true; }
}
function matches(edge:Link,id:string) {
  return (edge.from===props.slug && edge.to===id) || (edge.to===props.slug && edge.from===id);
}
const nodes = computed(() => {
  if (!props.live) return topics.flatMap(topic=>{
    const note=props.notes.find(item=>item.slug===topic.slug);
    return note ? [{...topic,title:note.title}] : [];
  });
  const orbit=related.value.slice(0,6);
  return props.notes.filter(note=>note.slug===props.slug||orbit.includes(note)).map(note=>{
    const i=orbit.indexOf(note);
    const angle=i<0?0:2*Math.PI*i/orbit.length-Math.PI/2;
    return {slug:note.slug,title:note.title,label:Array.from(note.title).slice(0,5).join(''),
      x:i<0?50:50+34*Math.cos(angle),y:i<0?42:42+36*Math.sin(angle)};
  });
});
const lines = computed(() =>
  edges.value.flatMap(({ from, to }) => {
    const start = nodes.value.find((node) => node.slug === from);
    const end = nodes.value.find((node) => node.slug === to);
    return start && end ? [{ start, end }] : [];
  }),
);
</script>

<template>
  <section v-if="notes.length>1" class="note-graph" :aria-label="text.links">
    <h3>{{ text.links }}</h3>
    <div v-if="related.length" class="graph" :class="{local:live}">
      <svg viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true">
        <line
          v-for="{ start, end } in lines"
          :key="JSON.stringify([start.slug,end.slug])"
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
        <button
          v-if="manual.some(edge=>matches(edge,note.slug))"
          class="unlink" type="button" :aria-label="text.remove+note.title" @click="change(note.slug,true)"
        >
          ×
        </button>
      </li>
    </ul>
    <form v-if="choices.length" @submit.prevent="change(choice)">
      <select v-model="choice" :aria-label="text.link" required>
        <option value="" disabled>{{ text.link }}</option>
        <option v-for="note in choices" :key="note.slug" :value="note.slug">{{ note.title }}</option>
      </select>
      <button :disabled="!choice">{{ text.add }}</button>
    </form>
    <small v-if="error" role="alert">{{ text.saveError }}</small>
    <small v-else>{{ text.local }}</small>
  </section>
</template>

<style scoped>
.graph.local{height:220px;margin-top:26px}
form,li{display:flex;align-items:center;gap:6px}
form{margin-top:14px;font-size:13px}
form select{min-width:0;flex:1;min-height:40px;color:var(--ink);background:var(--paper)}
form button{color:var(--accent);min-height:40px}
li .unlink{width:32px;flex:none;font-size:20px;color:var(--muted);justify-content:center}
small{display:block;font-size:12px;color:var(--muted);margin-top:8px}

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
