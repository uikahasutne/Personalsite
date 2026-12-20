<script setup lang="ts">
import { MarkdownReader } from '@blog/markdown';
import '@blog/markdown/style.css';
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';

interface Draft {
  id: string;
  title: string;
  markdown: string;
  updatedAt: number;
}

const messages = {
  eyebrow: '创作工作台', desk: '稿件', newDraft: '新建草稿', empty: '暂无草稿',
  local: '草稿仅保存在当前浏览器', title: '标题', untitled: '未命名草稿',
  editor: 'Markdown 正文', preview: '预览', emptyPreview: '输入正文后即可预览',
  importFile: '导入 Markdown', exportFile: '导出 Markdown', save: '保存',
  saved: '已保存到本机', pending: '等待自动保存', initial: '开始写作',
  readError: '读取本机草稿失败。', saveError: '保存失败，请重试或导出 Markdown。',
  importError: '读取 Markdown 文件失败，请重试。',
  discard: '当前修改尚未保存。放弃修改并继续吗？',
};
const storageKey = 'personalsite:studio:drafts:v8';
const drafts = ref<Draft[]>([]);
const activeId = ref<string>(crypto.randomUUID());
const title = ref('');
const markdown = ref('');
const baseline = ref(JSON.stringify(['', '']));
const error = ref('');
const importer = ref<HTMLInputElement>();
const importing = ref(false);
const dirty = computed(() => JSON.stringify([title.value, markdown.value]) !== baseline.value);
const persisted = computed(() => drafts.value.some(({ id }) => id === activeId.value));
let autosave: ReturnType<typeof setTimeout> | undefined;

function isDraft(value: unknown): value is Draft {
  if (!value || typeof value !== 'object') return false;
  const draft = value as Partial<Draft>;
  return typeof draft.id === 'string' && typeof draft.title === 'string' &&
    typeof draft.markdown === 'string' && typeof draft.updatedAt === 'number';
}

function readDrafts(): Draft[] {
  const stored: unknown = JSON.parse(localStorage.getItem(storageKey) ?? '[]');
  if (!Array.isArray(stored) || !stored.every(isDraft)) throw new Error(messages.readError);
  return stored;
}

function save(): boolean {
  if (!dirty.value) return true;
  try {
    const stored = readDrafts();
    const existing = stored.find(d=>d.id===activeId.value);
    const conflict = existing && JSON.stringify([existing.title,existing.markdown]) !== baseline.value;
    const id = conflict ? crypto.randomUUID() : activeId.value;
    const next = [
      { id, title: title.value, markdown: markdown.value, updatedAt: Date.now() },
      ...stored.filter(d => d.id !== id),
    ];
    localStorage.setItem(storageKey, JSON.stringify(next));
    activeId.value = id;
    drafts.value = next;
    baseline.value = JSON.stringify([title.value, markdown.value]);
    error.value = conflict ? '另一窗口已更新原稿，当前内容已另存为副本。' : '';
    return true;
  } catch {
    error.value = messages.saveError;
    return false;
  }
}

function openDraft(draft?: Draft) {
  if (!save() && !window.confirm(messages.discard)) return;
  error.value = '';
  activeId.value = draft?.id ?? crypto.randomUUID();
  title.value = draft?.title ?? '';
  markdown.value = draft?.markdown ?? '';
  baseline.value = JSON.stringify([title.value, markdown.value]);
}

watch([title, markdown], () => {
  clearTimeout(autosave);
  if (dirty.value) autosave = setTimeout(save, 700);
});

function beforeUnload(event: BeforeUnloadEvent) {
  if (save()) return;
  event.preventDefault();
  event.returnValue = '';
}

onMounted(() => {
  try {
    const stored = readDrafts();
    drafts.value = stored;
    if (stored[0]) openDraft(stored[0]);
  } catch {
    error.value = messages.readError;
  }
  window.addEventListener('beforeunload', beforeUnload);
});

onBeforeUnmount(() => {
  clearTimeout(autosave);
  window.removeEventListener('beforeunload', beforeUnload);
  save();
});

async function importMarkdown(event: Event) {
  const input = event.currentTarget as HTMLInputElement;
  const file = input.files?.[0];
  input.value = '';
  if (!file) return;
  importing.value = true;
  try {
    const source = await file.text();
    if (!save() && !window.confirm(messages.discard)) return;
    error.value = '';
    activeId.value = crypto.randomUUID();
    baseline.value = JSON.stringify(['', '']);
    title.value = file.name.replace(/\.(md|markdown)$/i, '');
    markdown.value = source;
    save();
  } catch {
    error.value = messages.importError;
  } finally {
    importing.value = false;
  }
}

function exportMarkdown() {
  const url = URL.createObjectURL(new Blob([markdown.value], { type: 'text/markdown;charset=utf-8' }));
  const link = document.createElement('a');
  link.href = url;
  link.download = (title.value.trim().replace(/[<>:"/\\|?*]/g, '_') || messages.untitled) + '.md';
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
</script>

<template>
  <section class="draft-desk" :aria-label="messages.eyebrow">
    <header class="desk-heading">
      <div>
        <p class="eyebrow">{{ messages.eyebrow }}</p>
        <h2>{{ messages.desk }}</h2>
      </div>
      <button class="primary" type="button" @click="openDraft()">{{ messages.newDraft }}</button>
    </header>
    <div class="desk-layout">
      <aside class="draft-sidebar" :aria-label="messages.desk">
        <p class="local-note">{{ messages.local }}</p>
        <ul v-if="drafts.length">
          <li v-for="draft in drafts" :key="draft.id">
            <button
              type="button"
              :aria-current="draft.id === activeId ? 'true' : undefined"
              @click="draft.id !== activeId && openDraft(draft)"
            >
              <strong>{{ draft.title || messages.untitled }}</strong>
              <small>{{ new Date(draft.updatedAt).toLocaleDateString('zh-CN') }}</small>
            </button>
          </li>
        </ul>
        <p v-else class="local-note">{{ messages.empty }}</p>
      </aside>
      <div class="draft-workspace">
        <input v-model="title" class="draft-title" :aria-label="messages.title" :placeholder="messages.untitled" />
        <div class="draft-toolbar">
          <input ref="importer" type="file" accept=".md,.markdown,text/markdown" hidden @change="importMarkdown" />
          <button type="button" :disabled="importing" @click="importer?.click()">{{ messages.importFile }}</button>
          <button type="button" @click="exportMarkdown">{{ messages.exportFile }}</button>
          <button type="button" :disabled="!dirty" @click="save">{{ messages.save }}</button>
        </div>
        <p v-if="error" class="error" role="alert">{{ error }}</p>
        <p v-else class="save-status" role="status">{{ dirty ? messages.pending : persisted ? messages.saved : messages.initial }}</p>
        <div class="sheet">
          <label class="editor-panel">
            <span class="panel-heading">{{ messages.editor }}</span>
            <textarea v-model="markdown" spellcheck="false" />
          </label>
          <section class="preview-panel" :aria-label="messages.preview">
            <h3 class="panel-heading">{{ messages.preview }}</h3>
            <MarkdownReader v-if="markdown" :source="markdown" preview />
            <p v-else class="local-note">{{ messages.emptyPreview }}</p>
          </section>
        </div>
      </div>
    </div>
  </section>
</template>

<style scoped>
.draft-desk {
  container-type: inline-size;
  color: #222a24;
  background: #fff;
  border: 1px solid #d9e0d9;
  border-radius: 12px;
  padding: clamp(12px, 3vw, 28px);
}
.desk-heading, .draft-toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.desk-heading { justify-content: space-between; margin-bottom: 16px; }
.desk-heading h2 { margin: 0; font-size: 28px; letter-spacing: -.04em; }
.eyebrow, .panel-heading {
  color: #285842;
  font-size: 13px;
  font-weight: 650;
  margin: 0 0 8px;
}
.desk-layout, .sheet { display: grid; gap: 12px; }
.draft-sidebar {
  background: #f5f7f4;
  border-radius: 8px;
  padding: 12px;
}
.draft-sidebar ul { list-style: none; padding: 0; margin: 0; max-height: 220px; overflow: auto; }
.draft-sidebar li + li { margin-top: 4px; }
.draft-sidebar button { width: 100%; text-align: left; overflow-wrap: anywhere; }
.draft-sidebar button[aria-current] { background: #e1eee5; border-color: #a9c3b1; }
.draft-sidebar small { display: block; color: #536356; margin-top: 4px; }
.draft-desk button {
  font: inherit;
  color: #214d38;
  background: #fff;
  border: 1px solid #d4dfd6;
  border-radius: 6px;
  padding: 7px 10px;
  cursor: pointer;
}
.draft-desk .primary { color: #fff; background: #285842; border-color: #285842; }
.draft-desk button:disabled { opacity: .55; cursor: default; }
.draft-desk :is(button, input, textarea):focus-visible { outline: 2px solid #347552; outline-offset: 2px; }
.draft-workspace, .preview-panel, .editor-panel { min-width: 0; }
.draft-title {
  display: block;
  width: 100%;
  color: inherit;
  background: #fff;
  border: 1px solid #d9e0d9;
  border-radius: 6px;
  padding: 8px 12px;
  margin-bottom: 10px;
  font: 650 19px/1.35 system-ui, sans-serif;
}
.local-note, .save-status, .error { color: #536356; margin: 0 0 8px; font-size: 12px; }
.save-status, .error { margin-top: 8px; }
.error { color: #9a2424; }
.editor-panel, .preview-panel { display: block; padding: 12px; border: 1px solid #d9e0d9; border-radius: 8px; }
.editor-panel textarea {
  display: block;
  width: 100%;
  min-height: 265px;
  color: inherit;
  background: #fafbf9;
  border: 1px solid #d9e0d9;
  border-radius: 6px;
  padding: 10px;
  resize: vertical;
  font: 14px/1.6 ui-monospace, monospace;
}
.preview-panel { overflow: auto; overflow-wrap: anywhere; }
@container (min-width: 520px) {
  .desk-layout { grid-template-columns: 150px minmax(0, 1fr); }
}
@container (min-width: 760px) {
  .sheet { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
</style>
