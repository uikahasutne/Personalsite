<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref } from 'vue';
import { adjustFocus, elapsed, emptyFocusState, finishFocus, localDay, pauseFocus, resumeFocus, startFocus, studyDistribution, timeOnDay, type FocusState } from './focusModel';
import FocusChart from './FocusChart.vue';
import { updateFocus } from './focusDatabase';
import { focusMessages } from './focusMessages';
const text = focusMessages.zh;
const opened = ref(false);
const launcher = ref<HTMLButtonElement>();
const panel = ref<HTMLElement>();
const state = ref<FocusState>(emptyFocusState());
const now = ref(Date.now());
const loaded = ref(false);
const busy = ref(false);
const readError = ref('');
const actionError = ref('');
const error = computed(() => readError.value || actionError.value);
const title = ref('');
const minutes = ref(25);
const adjustment = ref(5);
const adjustmentMessage = ref('');
const day = ref(localDay(Date.now()));
let timer: number | undefined;
let channel: BroadcastChannel | undefined;
let disposed = false;
const current = computed(() => state.value.current);
const used = computed(() => current.value ? elapsed(current.value, now.value) : 0);
const remaining = computed(() => current.value ? Math.max(0, current.value.minutes * 60000 - used.value) : minutes.value * 60000);
function clock(ms: number) {
  const seconds = Math.ceil(ms / 1000);
  return `${String(Math.floor(seconds / 60)).padStart(2, '0')}:${String(seconds % 60).padStart(2, '0')}`;
}
function duration(ms: number) {
  const seconds = Math.floor(ms / 1000);
  return `${Math.floor(seconds / 3600) ? Math.floor(seconds / 3600) + ' 小时 ' : ''}${Math.floor(seconds / 60) % 60} 分 ${seconds % 60} 秒`;
}
function time(ms: number) { return new Date(ms).toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' }); }
const status = computed(() => !current.value ? text.name : current.value.runningSince === null ? text.paused : current.value.kind === 'break' ? text.resting : text.studying);
const records = computed(() => state.value.records.map(record => ({ ...record, dailyTime: timeOnDay(record.spans, day.value) }))
  .filter(record => record.dailyTime > 0).sort((a, b) => b.startedAt - a.startedAt));
const distribution = computed(() => studyDistribution(state.value.records, day.value));
const todayTime = computed(() => {
  const today = localDay(now.value);
  let total = state.value.records.reduce((sum, record) => sum + timeOnDay(record.spans, today), 0);
  const session = current.value;
  if (session?.kind === 'study') {
    const spans = [...session.spans];
    if (session.runningSince !== null) spans.push({ start: session.runningSince, end: session.runningSince + used.value - session.spans.reduce((sum, s) => sum + s.end - s.start, 0) });
    total += timeOnDay(spans, today);
  }
  return total;
});
const notice = computed(() => state.value.notice === 'study' ? text.studyDone : state.value.notice === 'break' ? text.breakDone : '');
async function command(change?: (data: FocusState, time: number) => void) {
  if (busy.value) return;
  busy.value = true;
  const expectedId = current.value?.id;
  try {
    const result = await updateFocus(change ? (data, time) => {
      if (expectedId && data.current && expectedId !== data.current.id) throw new Error('active');
      change(data, time);
    } : undefined);
    if (disposed) return;
    readError.value = '';
    if (change) actionError.value = '';
    state.value = result;
    now.value = Date.now();
    loaded.value = true;
    if (change) channel?.postMessage('changed');
  } catch (reason) {
    if (!change) readError.value = text.error;
    else if (reason instanceof Error && reason.message === 'active') actionError.value = text.conflict;
    else actionError.value = reason instanceof DOMException && reason.name === 'QuotaExceededError' ? text.full : text.writeError;
    if (change) panel.value?.scrollTo(0, 0);
  } finally { busy.value = false; }
}
function start(kind: 'study' | 'break' = 'study') {
  if (kind === 'study' && (!title.value.trim() || title.value.trim().length > 200 || !Number.isInteger(minutes.value) || minutes.value < 1 || minutes.value > 180)) {
    actionError.value = text.validation; return;
  }
  void command((data, time) => startFocus(data, kind === 'break' ? text.resting : title.value, kind === 'break' ? 5 : minutes.value, kind, time, crypto.randomUUID()));
}
function adjust(sign: number) {
  adjustmentMessage.value = '';
  if (!Number.isInteger(adjustment.value) || adjustment.value < 1 || adjustment.value > 180) {
    adjustmentMessage.value = text.adjustmentInvalid; return;
  }
  void command((data, time) => adjustFocus(data, sign * adjustment.value, time));
}
async function show() {
  opened.value = true;
  await command();
  await nextTick();
  panel.value?.focus();
}
async function close() { opened.value = false; await nextTick(); launcher.value?.focus(); }
function refresh() { if (!document.hidden) void command(); }
async function exportRecords() {
  try {
    const data = await updateFocus();
    state.value = data;
    if (actionError.value === text.exportError) actionError.value = '';
    const url = URL.createObjectURL(new Blob([JSON.stringify({ version: 1, exportedAt: new Date().toISOString(), ...data }, null, 2)], { type: 'application/json' }));
    const link = document.createElement('a');
    link.href = url; link.download = `study-${localDay(Date.now())}.json`; link.click();
    window.setTimeout(() => URL.revokeObjectURL(url), 1000);
  } catch { actionError.value = text.exportError; }
}
onMounted(() => {
  if ('BroadcastChannel' in window) { channel = new BroadcastChannel('blog-study'); channel.onmessage = refresh; }
  void command();
  timer = window.setInterval(() => {
    now.value = Date.now();
    if ((current.value?.runningSince !== null && current.value && remaining.value === 0) || Math.floor(now.value / 1000) % 5 === 0) refresh();
  }, 1000);
  window.addEventListener('focus', refresh);
  document.addEventListener('visibilitychange', refresh);
});
onUnmounted(() => {
  disposed = true; window.clearInterval(timer); channel?.close();
  window.removeEventListener('focus', refresh); document.removeEventListener('visibilitychange', refresh);
});
</script>

<template>
  <div class="focus-desk">
    <button ref="launcher" class="focus-launcher" type="button" :class="{ active: current, finished: notice }" :aria-label="text.open" :aria-expanded="opened" aria-controls="focus-panel" @click="opened ? close() : show()">
      <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="13" r="8" /><path d="M9 2h6m-3 0v3m0 3v5l3 2M19 5l2 2" /></svg>
      <span>{{ status }}</span><strong v-if="current" aria-live="off">{{ clock(remaining) }}</strong><span v-else-if="notice" class="notice-dot" aria-hidden="true"></span>
    </button>
    <p v-if="(notice || error) && !opened" class="focus-reminder" :role="error ? 'alert' : 'status'">{{ error || notice }}</p>
    <section v-if="opened" id="focus-panel" ref="panel" class="focus-panel" tabindex="-1" :aria-label="text.name" @keydown.esc.stop="close()">
      <header class="focus-heading"><h2>{{ text.name }}</h2><button type="button" :aria-label="text.close" @click="close()"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="m6 6 12 12M6 18 18 6" /></svg></button></header>
      <p v-if="!loaded && !error" role="status">{{ text.loading }}</p>
      <div v-if="error" class="focus-error" role="alert">{{ error }} <button v-if="readError" type="button" :disabled="busy" @click="command()">{{ text.retry }}</button><button v-else type="button" @click="actionError = ''">{{ text.dismiss }}</button></div>
      <template v-if="loaded">
        <div v-if="notice" class="focus-notice" role="status"><p>{{ notice }}</p><button type="button" :disabled="busy" @click="command(data => { data.notice = null; })">{{ text.dismiss }}</button></div>
        <div class="focus-clock">
          <span>{{ current ? status : text.today }}</span>
          <output v-if="current" role="timer" aria-live="off" :aria-label="status">{{ clock(remaining) }}</output>
          <strong v-else>{{ duration(todayTime) }}</strong>
          <progress v-if="current" :value="used" :max="current.minutes * 60000" :aria-label="status" />
          <p v-if="current" class="focus-subject">{{ current.title }}</p>
        </div>
        <form v-if="!current" class="focus-form" @submit.prevent="start()">
          <label>{{ text.task }}<input v-model="title" name="study-title" maxlength="200" required :placeholder="text.placeholder" /></label>
          <div class="focus-duration"><label>{{ text.minutes }}<input v-model.number="minutes" name="study-minutes" type="number" min="1" max="180" step="1" required /></label><div class="focus-presets"><button v-for="value in [25, 45, 60]" :key="value" type="button" :aria-pressed="minutes === value" @click="minutes = value">{{ value }}</button></div></div>
          <button class="focus-primary" type="submit" :disabled="busy">{{ text.start }}</button>
          <button v-if="state.notice === 'study'" type="button" :disabled="busy" @click="start('break')">{{ text.breakStart }}</button>
        </form>
        <div v-else class="focus-actions">
          <button v-if="current.runningSince !== null" class="focus-primary" type="button" :disabled="busy" @click="command(pauseFocus)">{{ text.pause }}</button>
          <button v-else class="focus-primary" type="button" :disabled="busy" @click="command(resumeFocus)">{{ text.resume }}</button>
          <button type="button" :disabled="busy" @click="command(finishFocus)">{{ current.kind === 'study' ? text.finish : text.breakEnd }}</button>
        </div>
        <div v-if="current" class="focus-adjustment" role="group" :aria-label="text.adjust">
          <label for="focus-adjust-minutes">{{ text.adjustment }}</label>
          <div class="focus-adjust-controls">
            <button type="button" :disabled="busy" :aria-label="text.subtract" @click="adjust(-1)">− {{ text.subtract }}</button>
            <input id="focus-adjust-minutes" v-model.number="adjustment" type="number" min="1" max="180" step="1" aria-describedby="focus-adjust-hint" />
            <button type="button" :disabled="busy || current.minutes >= 180" :aria-label="text.add" @click="adjust(1)">+ {{ text.add }}</button>
          </div>
          <p id="focus-adjust-hint">{{ text.adjustmentHint }}</p>
          <p v-if="adjustmentMessage" role="alert">{{ adjustmentMessage }}</p>
        </div>
        <div class="focus-history">
          <div class="focus-history-heading"><h3>{{ text.records }}</h3><button type="button" :disabled="busy" @click="exportRecords">{{ text.export }}</button></div>
          <label class="focus-date"><span>{{ text.date }}</span><input v-model="day" type="date" :aria-label="text.history" /></label>
          <p class="focus-summary">{{ duration(records.reduce((sum, r) => sum + r.dailyTime, 0)) }} · {{ records.length }} {{ text.rounds }}</p>
          <FocusChart :items="distribution" />
          <p v-if="!records.length" class="focus-empty">{{ text.empty }}</p>
          <ol v-else class="focus-records"><li v-for="record in records" :key="record.id"><div><strong>{{ record.title }}</strong><span>{{ duration(record.dailyTime) }}</span></div><p><time>{{ time(record.startedAt) }}–{{ time(record.endedAt) }}</time><span>{{ record.completed ? text.complete : text.stopped }}</span></p></li></ol>
        </div>
      </template>
      <p class="focus-privacy">{{ text.privacy }}</p>
    </section>
  </div>
</template>

<style scoped>
.focus-desk{position:fixed;z-index:12;right:18px;bottom:128px;color:var(--ink);font:14px/1.6 'Microsoft YaHei',sans-serif} 
.focus-desk svg{width:20px;height:20px;fill:none;stroke:currentColor;stroke-width:1.6;stroke-linecap:round;stroke-linejoin:round}
.focus-launcher{display:flex;align-items:center;gap:8px;min-height:44px;padding:8px 12px;border:1px solid var(--edge);border-radius:8px;background:color-mix(in srgb,var(--paper) 94%,transparent);box-shadow:0 3px 14px #07182619}
.focus-launcher.active,.focus-launcher.finished{color:var(--accent)}
.focus-launcher strong{font-variant-numeric:tabular-nums;font-size:16px}
.notice-dot{width:7px;height:7px;border-radius:50%;background:currentColor}
.focus-panel{position:fixed;right:18px;bottom:184px;width:360px;max-width:calc(100vw - 24px);max-height:calc(100dvh - var(--reading-header-height) - 196px);overflow:auto;overscroll-behavior:contain;padding:20px 22px;border:1px solid var(--edge);border-radius:12px;background:color-mix(in srgb,var(--paper) 97%,transparent);box-shadow:0 12px 45px #07182626}
.focus-heading,.focus-history-heading{display:flex;align-items:center;justify-content:space-between;gap:12px}
.focus-heading h2{font-size:21px}.focus-heading button{display:grid;place-items:center;min-width:36px;min-height:36px}
.focus-clock{padding:18px 0 16px;display:grid;gap:8px}.focus-clock>span{color:var(--muted);font-size:13px}.focus-clock output{font:500 48px/1.15 'Segoe UI',sans-serif;letter-spacing:1px;font-variant-numeric:tabular-nums}.focus-clock>strong{font-size:24px;font-weight:500}.focus-clock progress{width:100%;height:4px;accent-color:var(--accent)}
.focus-subject{font-size:15px;color:var(--ink);overflow-wrap:anywhere}
.focus-form{display:grid;gap:14px}.focus-form label{display:grid;gap:6px}.focus-desk input{width:100%;min-width:0;min-height:40px;padding:8px 10px;font:inherit;color:var(--ink);background:var(--paper);border:1px solid var(--edge);border-radius:5px}.focus-desk input::placeholder{color:var(--muted);opacity:1}
.focus-duration{display:flex;align-items:end;gap:12px}.focus-duration label{flex:1}.focus-presets{display:flex;gap:4px}.focus-presets button{width:38px;min-height:40px;border:1px solid var(--edge);border-radius:5px}.focus-presets button[aria-pressed=true]{color:var(--accent);border-color:var(--accent)}
.focus-primary{background:var(--accent);color:var(--paper);border-radius:5px;padding:8px 12px;min-height:42px}.focus-primary:hover{color:var(--paper);filter:brightness(.95)}.focus-actions{display:grid;grid-template-columns:1fr 1fr;gap:8px}
.focus-adjustment{margin-top:14px}.focus-adjustment>label{font-size:12px;color:var(--muted)}.focus-adjust-controls{display:grid;grid-template-columns:1fr 64px 1fr;gap:6px;margin-top:6px;align-items:center}.focus-adjust-controls button{font-size:12px;border:1px solid var(--edge);border-radius:5px;min-height:40px}.focus-adjust-controls input{text-align:center;padding:6px 3px}.focus-adjustment p{font-size:11px;line-height:1.7;margin-top:6px}
.focus-history{border-top:1px solid var(--edge);margin-top:22px;padding-top:16px}.focus-history h3{font-size:16px}.focus-history-heading button{font-size:12px;color:var(--accent);min-height:36px}.focus-date{display:flex;align-items:center;gap:12px;margin-top:8px;font-size:13px;white-space:nowrap}.focus-date input{flex:1}.focus-summary{margin-top:10px;font-size:12px}.focus-empty{padding:16px 0;font-size:13px}
.focus-records{list-style:none;padding:0;margin:8px 0 0}.focus-records li{padding:12px 0;border-bottom:1px solid var(--edge)}.focus-records li>div,.focus-records li>p{display:flex;justify-content:space-between;gap:12px}.focus-records strong{font-size:14px;font-weight:500;overflow-wrap:anywhere;min-width:0}.focus-records li>div>span{flex-shrink:0;font-size:12px}.focus-records li>p{font-size:12px;margin-top:4px}
.focus-privacy{font-size:11px;line-height:1.8;margin-top:18px}.focus-error,.focus-notice{padding:10px 12px;margin-top:10px;border-left:3px solid var(--accent);background:var(--paper);font-size:13px}.focus-error button,.focus-notice button{color:var(--accent);min-height:32px}.focus-reminder{position:absolute;right:0;bottom:calc(100% + 8px);width:260px;background:var(--paper);color:var(--ink);padding:12px;border:1px solid var(--edge);border-radius:8px;box-shadow:0 3px 14px #07182619}.focus-desk button:disabled{opacity:.5;cursor:wait}
@media(max-width:700px){.focus-desk{right:12px;bottom:calc(144px + env(safe-area-inset-bottom))}.focus-launcher{padding:6px 10px;font-size:12px}.focus-panel{right:12px;top:auto;bottom:calc(200px + env(safe-area-inset-bottom));max-height:calc(100dvh - var(--reading-header-height) - 212px - env(safe-area-inset-bottom));padding:16px 18px}.focus-clock output{font-size:40px}}
@media(max-height:500px){
  .focus-desk{bottom:12px}
  .focus-panel{bottom:68px;max-height:calc(100dvh - var(--reading-header-height) - 80px)}
}
@media print{.focus-desk{display:none}}
</style>

