<script setup lang="ts">
import SeaBreeze from './SeaBreeze.vue';
import { ref } from 'vue';
import { author, welcome } from './edition';
const props = defineProps<{ scene: string; still: boolean }>();
defineEmits<{ about: [] }>();
const backdrop = ref<HTMLElement>();
function drift(event: PointerEvent) {
  if (!backdrop.value || props.still || event.pointerType !== 'mouse' || innerWidth < 900) return;
  backdrop.value.style.translate = (0.5 - event.clientX / innerWidth) * 14 + 'px ' +
    (0.5 - event.clientY / innerHeight) * 10 + 'px';
}
function ripple(event: PointerEvent) {
  if (!props.scene || props.still || (event.target as HTMLElement).closest('a,button')) return;
  const ring = document.createElement('i');
  ring.className = 'ripple';
  ring.style.left = event.pageX + 'px';
  ring.style.top = event.pageY + 'px';
  (event.currentTarget as HTMLElement).append(ring);
  ring.animate([{ scale: 0.1, opacity: 0.8 }, { scale: 1, opacity: 0 }], 680)
    .finished.finally(() => ring.remove());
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
const link = ref(loadLink());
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
    link.value = next;
    editor.value?.close();
  } catch {
    error.value = welcome.failed;
  }
}
</script>
<template>
  <main class="welcome" @pointermove="drift" @pointerdown="ripple">
    <div v-if="scene" ref="backdrop" class="backdrop" />
    <SeaBreeze />
    <section>
      <template v-if="scene">
        <button class="avatar" aria-label="关于我" @click="$emit('about')">
          <img class="portrait" :src="author.avatar" alt="" />
        </button>
        <h1>{{ author.name }}</h1>
        <p>{{ author.intro }}</p>
      </template>
      <template v-else>
        <img class="portrait" :src="author.avatar" alt="" />
        <h1>
          {{ welcome.hello }}<strong>{{ author.name }}</strong>
        </h1>
        <p>
          {{ welcome.start
          }}<span><em>{{ welcome.focus }}</em>{{ welcome.end }}</span>
        </p>
      </template>
      <div class="links">
        <a :href="author.github" aria-label="GitHub" title="GitHub"><svg viewBox="0 0 24 24" aria-hidden="true">
                                                                      <path
                                                                        d="M8 20v-3c-4 1-4-2-6-2m14 5v-3c0-1 0-2-1-2 4-1 6-3 6-6 0-2-1-3-2-4 .2-1 0-2-.4-3-2 .2-3 1-4 1.5a11 11 0 0 0-5.2 0C8 2.7 7 2.2 5.4 2 5 3 4.8 4 5 5 4 6 3 7 3 9c0 3 2 5 6 6-1 0-1 1-1 2"
                                                                      />
                                                                    </svg>
          <template v-if="!scene">GitHub</template></a>
        <a v-if="link" class="shortcut" :href="link.url" :title="link.label" :aria-label="link.label">
          <template v-if="!scene">{{ link.label }}</template>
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
