<script setup lang="ts">
import { publishedPostsOnly } from './edition';
import { computed, ref } from 'vue';
import type { Post } from './edition';
import { series as demoSeries } from './series';

const props = defineProps<{ rows: Post[]; month: string; series: string; mode: string }>();
defineEmits<{ month: [value: string]; series: [value: string] }>();

const dates = computed(() => {
  const counts = new Map<string, number>();
  for (const { date } of props.rows) {
    if (/^\d{4}-\d{2}-\d{2}$/.test(date) && Number.isFinite(Date.parse(date))) {
      counts.set(date, (counts.get(date) ?? 0) + 1);
    }
  }
  return [...counts].sort(([a], [b]) => b.localeCompare(a));
});
const months = computed(() => {
  const counts = new Map<string, number>();
  for (const [date, count] of dates.value) {
    const key = date.slice(0, 7);
    counts.set(key, (counts.get(key) ?? 0) + count);
  }
  return [...counts];
});
const groups = computed(() => {
  if (publishedPostsOnly || props.mode === 'api') return [];
  const slugs = new Set(props.rows.map(({ slug }) => slug));
  return Object.entries(demoSeries)
    .map(([name, members]) => ({ name, count: members.filter(slug => slugs.has(slug)).length }))
    .filter(({ count }) => count > 0);
});
const heatmap = computed(() => {
  const latest = dates.value[0]?.[0];
  if (!latest) return [];
  const counts = new Map(dates.value);
  const day = new Date(latest);
  day.setUTCDate(day.getUTCDate() + (7 - day.getUTCDay()) % 7 - 97);
  return Array.from({ length: 98 }, () => {
    const date = day.toISOString().slice(0, 10);
    day.setUTCDate(day.getUTCDate() + 1);
    return { date, count: counts.get(date) ?? 0 };
  });
});
const heatmapTotal = computed(() => heatmap.value.reduce((sum, { count }) => sum + count, 0));
const hovered = ref(-1);
const cursor = ref(97);
const tip = ref({left:'',top:''});
const dayLabel = (date:string, count:number) => `${date} · 发布 ${count} 篇文章`;
function inspect(event:Event, index:number) {
  const cell = event.currentTarget as HTMLElement;
  hovered.value = index;
  tip.value = {
    left: `clamp(0px, ${cell.offsetLeft + cell.offsetWidth/2}px - 90px, 100% - 180px)`,
    top: cell.offsetTop + 'px',
  };
}
function move(event:KeyboardEvent, index:number) {
  const steps:Record<string,number> = {ArrowLeft:-7,ArrowRight:7,ArrowUp:-1,ArrowDown:1};
  const step = steps[event.key];
  if (!step) return;
  event.preventDefault();
  const next = index + step;
  if (!heatmap.value[next]) return;
  const group = (event.currentTarget as HTMLElement).parentElement;
  group?.querySelectorAll('button')[next]?.focus();
}
</script>

<template>
  <section v-if="heatmap.length" class="rail-section">
    <h2>写作足迹</h2>
    <div
      class="heatmap" role="group" :aria-label="`过去十四周发布 ${heatmapTotal} 篇文章，使用方向键查看每天的贡献`"
      @pointerleave="hovered=-1" @keydown.esc="hovered=-1"
    >
      <button
        v-for="({ date, count },i) in heatmap" :key="date" class="day" type="button"
        :data-level="Math.min(count, 3)" :aria-label="dayLabel(date,count)" :tabindex="cursor===i?0:-1"
        :class="{inspected:hovered===i}" @pointerenter="inspect($event,i)" @click="inspect($event,i)"
        @focus="cursor=i;inspect($event,i)" @blur="hovered=-1" @keydown="move($event,i)"
      />
      <span v-if="heatmap[hovered]" role="tooltip" :style="tip">{{ dayLabel(heatmap[hovered]!.date,heatmap[hovered]!.count) }}</span>
    </div>
    <p class="period">{{ heatmap[0]?.date }} 至 {{ heatmap.at(-1)?.date }}</p>
  </section>

  <section v-if="groups.length" class="rail-section">
    <h2>系列</h2>
    <ul>
      <li v-for="{ name, count } in groups" :key="name">
        <button
          type="button" :aria-pressed="props.series === name"
          @click="$emit('series', props.series === name ? '' : name)"
        >
          <span>{{ name }}</span><span class="count">{{ count }}</span>
        </button>
      </li>
    </ul>
  </section>

  <section v-if="months.length" class="rail-section">
    <h2>月份归档</h2>
    <ul>
      <li v-for="[value, count] in months" :key="value">
        <button
          type="button" :aria-pressed="month === value"
          @click="$emit('month', month === value ? '' : value)"
        >
          <span>{{ value.slice(0, 4) }} 年 {{ Number(value.slice(5)) }} 月</span><span class="count">{{ count }}</span>
        </button>
      </li>
    </ul>
  </section>
</template>

<style scoped>
.rail-section { margin-top: 24px; padding-top: 18px; border-top: 1px solid var(--edge); color: var(--ink); }
h2 { margin: 0 0 12px; font-size: 15px; letter-spacing: .08em; }
ul { padding: 0; margin: 0; list-style: none; }
button { display: flex; align-items: center; justify-content: space-between; gap: 8px; width: 100%; padding: 7px 0; border: 0; background: none; text-align: start; color: inherit; font: inherit; font-size: 13px; cursor: pointer; }
button:hover, button[aria-pressed='true'] { color: var(--accent); }
button[aria-pressed='true'] { font-weight: 700; }
.count, .period { color: var(--muted); font-size: 11px; font-variant-numeric: tabular-nums; }
.heatmap { position:relative;display: grid; grid-auto-flow: column; grid-template-columns: repeat(14, minmax(0, 1fr)); grid-template-rows: repeat(7, auto); gap: 4px; }
.day { padding:0;min-height:0;aspect-ratio: 1; border-radius: 2px; background: color-mix(in srgb, var(--accent) 12%, var(--paper)); }
.day.inspected {outline:2px solid var(--accent);outline-offset:1px}
[role=tooltip] {position:absolute;z-index:2;translate:0 calc(-100% - 8px);pointer-events:none;width:180px;max-width:100%;padding:6px 0;text-align:center;border-radius:6px;background:var(--ink);color:var(--paper);font-size:12px;box-shadow:0 3px 12px #0002}
.day[data-level='1'] { background: color-mix(in srgb, var(--accent) 45%, var(--paper)); }
.day[data-level='2'] { background: color-mix(in srgb, var(--accent) 72%, var(--paper)); }
.day[data-level='3'] { background: var(--accent); }
.period { margin: 9px 0 0; }
</style>
