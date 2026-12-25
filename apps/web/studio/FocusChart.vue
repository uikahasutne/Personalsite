<script setup lang="ts">
import { computed, ref } from 'vue';
import { focusMessages } from './focusMessages';
const props = defineProps<{ items: { title: string; duration: number }[] }>();
const text = focusMessages.zh;
const selected = ref('');
const total = computed(() => props.items.reduce((sum, item) => sum + item.duration, 0));
const slices = computed(() => {
  let offset = 0;
  return props.items.map((item, index) => {
    const percent = total.value ? item.duration / total.value * 100 : 0;
    // Golden-angle spacing keeps adjacent legend colors distinct as the list grows.
    const hue = (index * 137.508 + 170) % 360;
    const slice = { ...item, percent, offset, color: `hsl(${hue} 43% 45%)` };
    offset += percent;
    return slice;
  });
});
const active = computed(() => slices.value.find(item => item.title === selected.value));
function duration(ms: number) {
  const seconds = Math.floor(ms / 1000);
  return `${Math.floor(seconds / 60)} 分 ${seconds % 60} 秒`;
}
function percent(value: number) { return value < 0.1 ? '<0.1%' : `${Number(value.toFixed(1))}%`; }
</script>

<template>
  <figure v-if="items.length" class="focus-chart">
    <figcaption>{{ text.distribution }}</figcaption>
    <div class="focus-donut">
      <svg viewBox="0 0 120 120" role="img" :aria-label="`${text.distribution}，${duration(total)}`">
        <title>{{ text.distribution }}</title>
        <desc>{{ slices.map(item => `${item.title}，${duration(item.duration)}，${percent(item.percent)}`).join('；') }}</desc>
        <circle
          v-for="item in slices" :key="item.title" cx="60" cy="60" r="46" pathLength="100"
          fill="none" :stroke="item.color" :stroke-width="active?.title === item.title ? 17 : 13"
          :stroke-dasharray="`${item.percent} ${100 - item.percent}`" :stroke-dashoffset="-item.offset"
          transform="rotate(-90 60 60)" :opacity="active && active.title !== item.title ? 0.3 : 1"
        ><title>{{ item.title }} · {{ duration(item.duration) }} · {{ percent(item.percent) }}</title></circle>
      </svg>
      <div class="focus-donut-label" aria-live="polite"><strong>{{ active ? percent(active.percent) : Math.floor(total / 60000) }}</strong><span>{{ active ? text.chartSelect : '分钟' }}</span></div>
    </div>
    <ul class="focus-chart-legend">
      <li v-for="item in slices" :key="item.title">
        <button type="button" :aria-pressed="active?.title === item.title" @click="selected = active?.title === item.title ? '' : item.title">
          <i :style="{ background: item.color }" aria-hidden="true"></i>
          <span class="focus-chart-title">{{ item.title }}<small>{{ duration(item.duration) }}</small></span><strong>{{ percent(item.percent) }}</strong>
        </button>
      </li>
    </ul>
    <p>{{ text.chartHint }}</p>
  </figure>
</template>

<style scoped>
.focus-chart{margin:16px 0 0;padding:14px 0;border-top:1px solid var(--edge);border-bottom:1px solid var(--edge)}
figcaption{font-size:14px;font-weight:500;color:var(--ink);text-align:left}
.focus-donut{position:relative;width:152px;height:152px;margin:8px auto}
.focus-donut svg{display:block;width:100%;height:100%}
.focus-donut circle{stroke-linecap:butt}
.focus-donut-label{position:absolute;inset:32px;display:flex;flex-direction:column;align-items:center;justify-content:center;pointer-events:none}
.focus-donut-label strong{font:500 26px/1.2 'Segoe UI',sans-serif;font-variant-numeric:tabular-nums}
.focus-donut-label span{font-size:11px;color:var(--muted);margin-top:4px;text-align:center}
.focus-chart-legend{padding:0;margin:0;list-style:none}
.focus-chart-legend button{display:flex;align-items:center;gap:8px;width:100%;min-height:44px;padding:7px 4px;text-align:left;border-radius:4px}
.focus-chart-legend button[aria-pressed=true]{background:color-mix(in srgb,var(--accent) 10%,transparent)}
.focus-chart-legend i{width:9px;height:9px;border-radius:2px;flex-shrink:0}
.focus-chart-title{flex:1;min-width:0;overflow-wrap:anywhere;font-size:13px;line-height:1.5}
.focus-chart-title small{display:block;font-size:11px;color:var(--muted);letter-spacing:0}
.focus-chart-legend strong{font-size:12px;font-weight:500;font-variant-numeric:tabular-nums;flex-shrink:0}
.focus-chart p{font-size:11px;color:var(--muted);margin-top:8px;line-height:1.7}
</style>
