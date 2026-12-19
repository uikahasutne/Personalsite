<script setup lang="ts">
import { computed } from 'vue';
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
  if (props.mode === 'api') return [];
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
</script>

<template>
  <section v-if="heatmap.length" class="rail-section">
    <h2>写作足迹</h2>
    <div class="heatmap" role="img" :aria-label="`截至 ${dates[0]?.[0]} 所在周，过去十四周发布 ${heatmapTotal} 篇文章`">
      <span
        v-for="{ date, count } in heatmap" :key="date" class="day"
        :data-level="Math.min(count, 3)" :title="`${date} · ${count} 篇`"
      />
    </div>
    <p class="period">{{ heatmap[0]?.date }} 至 {{ dates[0]?.[0] }}</p>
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
.heatmap { display: grid; grid-auto-flow: column; grid-template-columns: repeat(14, minmax(0, 1fr)); grid-template-rows: repeat(7, auto); gap: 4px; }
.day { aspect-ratio: 1; border-radius: 2px; background: color-mix(in srgb, var(--accent) 12%, var(--paper)); }
.day[data-level='1'] { background: color-mix(in srgb, var(--accent) 45%, var(--paper)); }
.day[data-level='2'] { background: color-mix(in srgb, var(--accent) 72%, var(--paper)); }
.day[data-level='3'] { background: var(--accent); }
.period { margin: 9px 0 0; }
</style>
