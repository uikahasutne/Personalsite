<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { site, preview } from './site';
import { author, welcome } from './edition';
import { defaults, type Appearance } from './theme';
const props = defineProps<{ scene: string; still: boolean; appearance: Appearance | null }>();
const emit = defineEmits<{ about: []; scatter: [x: number, y: number] }>();
const quotes = computed(() => props.appearance?.quotes
  ? props.appearance.sentences.split('\n').map(line=>line.trim()).filter(Boolean) : []);
const currentQuote = ref(0);
watch([()=>props.appearance?.sentences, ()=>props.appearance?.quotes, ()=>props.still], (_, __, cleanup)=>{
  currentQuote.value = 0;
  if (props.still || quotes.value.length < 2) return;
  const timer = window.setInterval(()=>{
    if (!document.hidden) currentQuote.value = (currentQuote.value+1)%quotes.value.length;
  },10000);
  cleanup(()=>clearInterval(timer));
}, {immediate:true});
const lines = computed(() => (props.appearance?.intro ?? author.intro).split(/\*\*([^*\n]+)\*\*/));
let nextId = 0;
function makeDust() {
  const count = 6 + Math.floor(Math.random() * 4);
  const phase = Math.random() * Math.PI * 2;
  return Array.from({ length: count }, (_, i) => {
    const angle = phase + (i + Math.random() * 0.6) * Math.PI * 2 / count;
    const radius = 34 + Math.random() * 54;
    return {
      '--dx': Math.cos(angle) * radius + 'px',
      '--dy': Math.sin(angle) * radius * 0.8 - 18 + 'px',
      width: (i % 4 === 0 ? 8 + Math.random() * 6 : 2 + Math.random() * 2) + 'px',
      animationDuration: 850 + Math.random() * 350 + 'ms',
    };
  });
}
const bursts = ref<{ id: number; x: number; y: number; dust: ReturnType<typeof makeDust> }[]>([]);
function sparkle(event: MouseEvent) {
  if (!props.scene || props.appearance?.sparkle === false || props.still || !event.detail || (event.target as Element).closest('a,button,dialog')) return;
  const { clientX: x, clientY: y } = event;
  emit('scatter', x, y);
  if (bursts.value.length >= 4) bursts.value.shift();
  bursts.value.push({ id: nextId++, x, y, dust: makeDust() });
}
function clearBurst(id: number) {
  bursts.value = bursts.value.filter(burst => burst.id !== id);
}
const editor = ref<HTMLDialogElement>();
const storageKey = 'studio.homeLink';
type Link = { label: string; url: string };
function valid(link: Link) {
  if (typeof link?.label !== 'string' || !link.label.trim() || typeof link.url !== 'string') return false;
  try {
    const target = new URL(link.url, location.origin);
    if (link.url.startsWith('/')) return target.origin === location.origin;
    return /^https?:\/\//i.test(link.url) && ['https:', 'http:'].includes(target.protocol);
  } catch {
    return false;
  }
}
function loadLink() {
  try {
    const saved: Link = JSON.parse(localStorage.getItem(storageKey) || 'null');
    if (valid(saved)) return saved;
  } catch {
    // The optional shortcut can be absent when storage is unavailable.
  }
}
const personalLink = ref(preview ? undefined : loadLink());
const link = computed(()=>personalLink.value ?? (site.value?.studio.button
  ? {label:site.value.studio.button,url:site.value.studio.url} : undefined));
const draft = ref({ label: '', url: '' });
const error = ref('');
function edit() {
  draft.value = link.value ? { ...link.value } : { label: '', url: '' };
  error.value = '';
  editor.value?.showModal();
}
defineExpose({ edit });
function save(next?: Link) {
  if (next && !valid(next)) {
    error.value = welcome.invalid;
    return;
  }
  try {
    if (next) localStorage.setItem(storageKey, JSON.stringify(next));
    else localStorage.removeItem(storageKey);
    personalLink.value = next;
    editor.value?.close();
  } catch {
    error.value = welcome.failed;
  }
}
</script>
<template>
  <main class="welcome" @click="sparkle">
    <span
      v-for="burst in bursts" :key="burst.id" class="stardust" aria-hidden="true"
      :style="{ left: burst.x + 'px', top: burst.y + 'px' }"
      @animationend.self="clearBurst(burst.id)" @animationcancel.self="clearBurst(burst.id)"
    >
      <i v-for="(style, index) in burst.dust" :key="index" :style="style" />
    </span>
    <section :data-font="appearance?.font" :data-density="appearance?.density" :data-frame="appearance?.frame">
      <template v-if="scene">
        <button v-if="appearance?.avatar !== false" class="avatar" aria-label="关于我" @click="$emit('about')">
          <img class="portrait" :src="site?.avatar || author.avatar" alt="" />
        </button>
        <h1>{{ appearance?.name ?? author.name }}</h1>
        <p v-if="quotes.length" class="quote-stack">
          <span v-for="(quote,i) in quotes" :key="i" :aria-hidden="i!==currentQuote">{{ quote }}</span>
        </p>
        <p v-else-if="appearance?.intro !== ''">
          <template v-for="(part, index) in lines" :key="index">
            <em v-if="index % 2">{{ part }}</em><template v-else>{{ part }}</template>
          </template>
        </p>
      </template>
      <template v-else>
        <img class="portrait" :src="site?.avatar || author.avatar" alt="" />
        <h1>
          {{ welcome.hello }}<strong>{{ author.name }}</strong>
        </h1>
        <p>
          {{ welcome.start
          }}<span><em>{{ welcome.focus }}</em>{{ welcome.end }}</span>
        </p>
      </template>
      <p v-if="site?.announcement" class="site-notice">{{ site.announcement }}</p>
      <div v-if="link || (appearance?.socials ?? defaults.socials).length" class="links">
        <a
          v-for="(item,index) in appearance?.socials ?? defaults.socials" :key="index"
          :href="item.url" :aria-label="item.label"
          :target="item.newTab ? '_blank' : undefined" rel="noopener noreferrer"
        >
          <svg viewBox="0 0 24 24" aria-hidden="true">
            <path v-if="item.icon==='github'" d="M8 20v-3c-4 1-4-2-6-2m14 5v-3c0-1 0-2-1-2 4-1 6-3 6-6 0-2-1-3-2-4 .2-1 0-2-.4-3-2 .2-3 1-4 1.5a11 11 0 0 0-5.2 0C8 2.7 7 2.2 5.4 2 5 3 4.8 4 5 5 4 6 3 7 3 9c0 3 2 5 6 6-1 0-1 1-1 2" />
            <path v-else-if="item.icon==='mail'" d="M2 5h20v14H2zM2 6l10 8 10-8" />
            <path v-else-if="item.icon==='camera'" d="M3 7h4l2-3h6l2 3h4v13H3zM16 13a4 4 0 1 1-8 0 4 4 0 1 1 8 0" />
            <path v-else-if="item.icon==='globe'" d="M22 12a10 10 0 1 1-20 0 10 10 0 1 1 20 0M2 12h20M12 2q-9 10 0 20 9-10 0-20" />
            <path v-else d="M10 14l4-4M8 11l-3 3a4 4 0 0 0 6 6l3-3m2-4 3-3a4 4 0 0 0-6-6l-3 3" />
          </svg>
          <span v-if="scene" class="social-caption" aria-hidden="true">{{ item.label }}</span>
          <template v-else>{{ item.label }}</template>
        </a>
        <a v-if="link" class="shortcut" :href="link.url" :title="link.label" :aria-label="link.label">
          <span>{{ link.label }}</span>
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 19 19 5M6 5h13v13" /></svg>
        </a>
      </div>
    </section>
    <dialog ref="editor" :aria-label="welcome.edit">
      <form @submit.prevent="save(draft)" @input="error = ''">
        <h2>{{ welcome.edit }}</h2>
        <small>{{ welcome.hint }}</small>
        <label>{{ welcome.label }}<input v-model.trim="draft.label" autofocus maxlength="24" required placeholder="我的文章" /></label>
        <label>{{ welcome.url }}<input v-model.trim="draft.url" inputmode="url" required placeholder="/d/articles" /></label>
        <div v-if="error" role="alert">{{ error }}</div>
        <div class="actions">
          <button v-if="link" type="button" @click="save()">{{ welcome.remove }}</button>
          <button type="button" @click="editor?.close()">{{ welcome.cancel }}</button>
          <button type="submit">{{ welcome.save }}</button>
        </div>
      </form>
    </dialog>
  </main>
</template>
<style scoped>
.welcome {
  min-height: calc(100svh - 156px);
  display: grid;
  place-items: center;
  text-align: center;
  padding: 60px 20px 11vh;
}
.portrait {
  width: 90px;
  margin: 0 auto 30px;
}
h1 {
  font:
    400 clamp(22px, 2.2vw, 32px) / 1.5 system-ui,
    sans-serif;
  letter-spacing: -0.03em;
}
strong {
  font: 600 1.13em Georgia;
  color: var(--accent);
  letter-spacing: -0.035em;
}
p {
  font: normal clamp(26px, 3.2vw, 46px) / 1.65 var(--title);
  color: var(--ink);
  letter-spacing: 0.022em;
  margin-top: 6px;
  text-wrap: balance;
}
span {
  display: inline-block;
}
em {
  font-style: normal;
  text-decoration: underline;
  text-decoration-color: #e6ae65;
  text-underline-offset: 0.18em;
  text-decoration-thickness: 2px;
}
.links,
.links a {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
}
.links {
  flex-wrap: wrap;
  margin-top: clamp(54px, 10vh, 105px);
  gap: 26px;
  color: var(--muted);
  font-size: 14px;
}
.shortcut svg {
  width: 14px;
  flex: none;
}
dialog {
  width: min(410px, 92vw);
  padding: 26px;
  text-align: left;
  border: 1px solid var(--edge);
  border-radius: 16px;
  background: var(--paper);
  color: var(--ink);
}
dialog::backdrop {
  background: #03172588;
}
label, .actions {
  display: block;
  margin-top: 18px;
  font-size: 14px;
}
input {
  display: block;
  width: 100%;
  font: inherit;
  font-size: 16px;
  background: #0002;
  color: inherit;
  border: 1px solid var(--edge);
  border-radius: 6px;
  padding: 8px 10px;
}
input::placeholder {
  color: #b7c9d4;
}
.actions {
  display: flex;
  gap: 16px;
}
.actions button:nth-last-child(2) {
  margin-left: auto;
}
[role='alert'], button[type='submit'] {
  color: var(--accent);
}
@media (max-width: 700px) {
  .portrait {
    width: 76px;
    margin-bottom: 24px;
  }
  p {
    font-size: clamp(23px, 6.6vw, 32px);
    max-width: 13em;
    margin: 16px auto 0;
  }
  .welcome {
    padding-bottom: 9vh;
  }
}
</style>
