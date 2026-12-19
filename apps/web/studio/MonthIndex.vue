<script setup lang="ts">
import { computed, ref, watch } from 'vue';

const props = defineProps<{
  dates: string[];
  selected: string;
}>();
const emit = defineEmits<{
  pick: [date: string];
}>();

const weekdays = ['一', '二', '三', '四', '五', '六', '日'];
const isoPattern = /^\d{4}-\d{2}-\d{2}$/;

const validDates = computed(() => new Set(props.dates.filter((d) => isoPattern.test(d))));
const latest = computed(() => {
  let max = '';
  for (const d of validDates.value) if (d > max) max = d;
  return max;
});

type View = { year: number; month: number };
const pad = (n: number) => String(n).padStart(2, '0');
const keyOf = (v: View) => `${v.year}-${pad(v.month)}`;
const fromKey = (key: string): View => {
  const year = Number(key.slice(0, 4));
  const month = Number(key.slice(5, 7));
  return { year: year || 1970, month: month >= 1 && month <= 12 ? month : 1 };
};
const initialView = (): View => {
  if (latest.value) return fromKey(latest.value.slice(0, 7));
  const now = new Date();
  return { year: now.getFullYear(), month: now.getMonth() + 1 };
};

const view = ref<View>(initialView());
watch(latest, (next, prev) => {
  if (!next) return;
  if (!prev || keyOf(view.value) === prev.slice(0, 7)) {
    view.value = fromKey(next.slice(0, 7));
  }
});

function shift(delta: number) {
  const month = view.value.month + delta;
  if (month < 1) view.value = { year: view.value.year - 1, month: 12 };
  else if (month > 12) view.value = { year: view.value.year + 1, month: 1 };
  else view.value = { year: view.value.year, month };
}

const days = computed(() => {
  const { year, month } = view.value;
  const total = new Date(Date.UTC(year, month, 0)).getUTCDate();
  const rows: { iso: string; n: number; label: string; has: boolean }[] = [];
  for (let n = 1; n <= total; n++) {
    const iso = `${year}-${pad(month)}-${pad(n)}`;
    rows.push({ iso, n, label: `${year}年${month}月${n}日`, has: validDates.value.has(iso) });
  }
  return rows;
});
const leading = computed(() => {
  const first = new Date(Date.UTC(view.value.year, view.value.month - 1, 1));
  return (first.getUTCDay() + 6) % 7;
});

function choose(iso: string) {
  emit('pick', iso === props.selected ? '' : iso);
}
</script>

<template>
  <div class="month-index">
    <div class="head">
      <button type="button" class="nav" aria-label="上个月" @click="shift(-1)">
        <span aria-hidden="true">‹</span>
      </button>
      <span class="title">{{ view.year }}年{{ view.month }}月</span>
      <button type="button" class="nav" aria-label="下个月" @click="shift(1)">
        <span aria-hidden="true">›</span>
      </button>
    </div>
    <div class="weeks" aria-hidden="true">
      <span v-for="w in weekdays" :key="w">{{ w }}</span>
    </div>
    <div class="dates">
      <span v-for="n in leading" :key="'pad-' + n" class="pad" aria-hidden="true"></span>
      <button
        v-for="day in days"
        :key="day.iso"
        type="button"
        class="day"
        :class="{ 'has-dot': day.has, 'is-selected': day.iso === selected }"
        :disabled="!day.has"
        :aria-label="day.label"
        :aria-pressed="day.iso === selected"
        @click="choose(day.iso)"
      >
        <span class="num">{{ day.n }}</span>
        <span class="dot" aria-hidden="true"></span>
      </button>
    </div>
  </div>
</template>

<style scoped>
.month-index {
  width: 100%;
  max-width: 340px;
  font-size: 14px;
  line-height: 1;
  color: var(--ink);
  user-select: none;
}
.head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}
.title {
  font-size: 14px;
  font-weight: 700;
  letter-spacing: 0.02em;
}
.nav {
  min-height: 0;
  width: 32px;
  height: 32px;
  padding: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
  line-height: 1;
  color: var(--muted);
  border-radius: 50%;
}
.nav:hover {
  color: var(--accent);
}
.weeks,
.dates {
  display: grid;
  grid-template-columns: repeat(7, 1fr);
}
.weeks {
  margin-bottom: 2px;
  color: var(--muted);
  font-size: 14px;
}
.weeks span {
  text-align: center;
  line-height: 20px;
}
.dates {
  row-gap: 2px;
}
.pad {
  height: 33px;
}
.day {
  position: relative;
  min-height: 0;
  width: 100%;
  height: 33px;
  padding: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 14px;
  line-height: 1;
  color: var(--muted);
  border-radius: 50%;
  font-variant-numeric: tabular-nums;
}
.day:disabled {
  cursor: default;
  color: var(--muted);
  opacity: 1;
}
.day.has-dot {
  color: var(--ink);
  font-weight: 700;
}
.dot {
  position: absolute;
  left: 50%;
  bottom: 1px;
  width: 3px;
  height: 3px;
  margin-left: -1.5px;
  border-radius: 50%;
  background: var(--accent);
  opacity: 0;
}
.has-dot .dot {
  opacity: 1;
}
.day.is-selected,
.day.is-selected:hover {
  background: var(--accent);
  color: var(--paper, #fff);
  font-weight: 700;
}
.day.is-selected .dot {
  background: var(--paper, #fff);
}
.nav:focus-visible,
.day:focus-visible {
  outline-offset: 1px;
}
</style>

