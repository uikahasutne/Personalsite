<script setup lang="ts">
import StudioMarkdown from './StudioMarkdown.vue';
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
const layouts={split:'分栏',source:'源码',preview:'预览'};
const layout=ref<keyof typeof layouts>('split');
const focused=ref(false);
const editor=ref<HTMLTextAreaElement>();
const outline=computed(()=>{
  const headings=[];
  let fence='';
  let offset=0;
  for(const line of markdown.value.split('\n')){
    const marker=line.match(/^ {0,3}(`{3,}|~{3,})/)?.[1];
    if(marker&&!fence)fence=marker;
    else if(marker?.startsWith(fence)&&marker.length>=fence.length)fence='';
    const match=!fence&&line.match(/^(#{1,6})\s+(.+)/);
    if(match)headings.push({offset,text:match[2],level:match[1]!.length});
    offset+=line.length+1;
  }
  return headings;
});
function jump(offset:number){
  if(!editor.value)return;
  editor.value.focus();
  editor.value.setSelectionRange(offset,offset);
  const line=markdown.value.slice(0,offset).split('\n').length-1;
  editor.value.scrollTop=Math.max(0,line*parseFloat(getComputedStyle(editor.value).lineHeight)-35);
}
function snippet(value:string){
  const area=editor.value;
  if(!area)return;
  const start=area.selectionStart;
  area.setRangeText(value,start,area.selectionEnd,'end');
  markdown.value=area.value;
  area.focus();
}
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
  <section class="draft-desk" :class="{focused}" :aria-label="messages.eyebrow" @keydown.esc="focused=false">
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
        <div class="draft-toolbar modes">
          <button v-for="(label,id) in layouts" :key="id" :aria-pressed="id===layout" @click="layout=id">{{ label }}</button>
          <button :aria-pressed="focused" @click="focused=!focused">{{ focused?'退出专注':'专注写作' }}</button>
          <small>{{ markdown.replace(/\s/g,'').length }} 字 · 约 {{ Math.max(1,Math.ceil(markdown.length/420)) }} 分钟</small>
        </div>
        <div v-if="layout!=='preview'" class="draft-toolbar insert">
          <button @click="snippet('\n> [!TIP]\n> 提示内容\n\n')">提示框</button>
          <button @click="snippet('\n```ts title=&quot;example.ts&quot;\nconst answer = 42;\n```\n\n')">代码片段</button>
          <button @click="snippet('\n## 背景\n\n## 实现\n\n## 验证\n\n## 小结\n')">技术手记模板</button>
          <select v-if="outline.length" aria-label="文章大纲" @change="jump(Number(($event.target as HTMLSelectElement).value));($event.target as HTMLSelectElement).selectedIndex=0">
            <option value="">文章大纲</option>
            <option v-for="entry in outline" :key="entry.offset" :value="entry.offset">{{ '\u3000'.repeat(entry.level-1)+entry.text }}</option>
          </select>
        </div>
        <div class="sheet" :class="{single:layout!=='split'}">
          <label v-show="layout!=='preview'" class="editor-panel">
            <span class="panel-heading">{{ messages.editor }}</span>
            <textarea ref="editor" v-model="markdown" spellcheck="false" />
          </label>
          <section v-show="layout!=='source'" class="preview-panel" :aria-label="messages.preview">
            <h3 class="panel-heading">{{ messages.preview }}</h3>
            <StudioMarkdown v-if="markdown" :source="markdown" preview />
            <p v-else class="local-note">{{ messages.emptyPreview }}</p>
          </section>
        </div>
      </div>
    </div>
  </section>
</template>

<style scoped>
.draft-desk.focused .desk-layout,.sheet.single {grid-template-columns:minmax(0,1fr)}
.focused .draft-sidebar,.focused .desk-heading {display:none}
.draft-desk .modes button[aria-pressed=true] {background:#285842;color:white}
.modes,.insert {margin:8px 0}
.modes small {margin-left:auto;color:#55655a}
.draft-desk .insert button,.insert select {border:0;background:#eef4ef;font-size:13px;max-width:100%;padding:6px 10px;border-radius:6px}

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
