<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import type { MarkdownLocale, TocEntry } from '@blog/markdown';
import ArticleBody from '../../ArticleBody.example.vue';
import { DEMO_MODES, SAMPLES, type DemoMode } from './samples';

const params = new URLSearchParams(window.location.search);

function readMode(): DemoMode {
  const raw = params.get('mode');
  return raw && (DEMO_MODES as string[]).includes(raw) ? (raw as DemoMode) : 'full';
}

function readLocale(): MarkdownLocale {
  const raw = params.get('locale');
  return raw === 'en' || raw === 'ja' || raw === 'zh-CN' ? raw : 'zh-CN';
}

const mode = ref<DemoMode>(readMode());
const source = ref<string>(SAMPLES[mode.value]);
const locale = ref<MarkdownLocale>(readLocale());
const preview = ref<boolean>(params.get('preview') === '1');
const theme = ref<'light' | 'dark'>(params.get('theme') === 'dark' ? 'dark' : 'light');
const toc = ref<TocEntry[]>([]);

const tocCount = computed(() => toc.value.length);

function applyTheme(): void {
  document.documentElement.setAttribute('data-theme', theme.value);
}

function toggleTheme(): void {
  theme.value = theme.value === 'dark' ? 'light' : 'dark';
}

function handleToc(entries: TocEntry[]): void {
  toc.value = entries;
}

function resetSample(): void {
  source.value = SAMPLES[mode.value];
}

watch(theme, applyTheme);

onMounted(() => {
  applyTheme();
  document.documentElement.dataset.demoMode = mode.value;
});
</script>

<template>
  <div class="demo-shell" :data-demo-mode="mode">
    <header class="demo-header">
      <div class="demo-brand">
        <span class="demo-mark" aria-hidden="true">M</span>
        <div>
          <h1 class="demo-title">@blog/markdown 接入示例</h1>
          <p class="demo-subtitle">CORE 契约：MarkdownReader · source / locale / preview / toc</p>
        </div>
      </div>

      <div class="demo-controls">
        <label class="demo-control">
          <span>语言</span>
          <select v-model="locale" data-testid="locale-select" aria-label="界面语言">
            <option value="zh-CN">中文</option>
            <option value="en">English</option>
            <option value="ja">日本語</option>
          </select>
        </label>

        <label class="demo-control demo-check">
          <input v-model="preview" type="checkbox" data-testid="preview-toggle" />
          <span>预览模式</span>
        </label>

        <button type="button" class="demo-button" data-testid="theme-toggle" @click="toggleTheme">
          {{ theme === 'dark' ? '切换浅色' : '切换深色' }}
        </button>

        <button type="button" class="demo-button" @click="resetSample">重置示例</button>
      </div>
    </header>

    <div class="demo-workspace">
      <section class="demo-editor" aria-label="Markdown 源文编辑">
        <div class="demo-panel-head">
          <span>Markdown 源文</span>
          <span class="demo-chip">mode: {{ mode }}</span>
        </div>
        <textarea
          v-model="source"
          class="demo-textarea"
          data-testid="source-input"
          spellcheck="false"
          aria-label="Markdown 源文"
        ></textarea>
      </section>

      <div class="demo-reading">
        <aside class="demo-toc" aria-label="目录">
          <div class="demo-panel-head">
            <span>目录（toc 事件）</span>
            <span class="demo-chip">{{ tocCount }} 项</span>
          </div>
          <ol v-if="toc.length > 0" class="demo-toc-list" data-testid="toc-list">
            <li
              v-for="entry in toc"
              :key="entry.id"
              :class="`demo-toc-level-${entry.level}`"
              :data-toc-id="entry.id"
            >
              <a :href="`#${entry.id}`">{{ entry.text }}</a>
            </li>
          </ol>
          <p v-else class="demo-toc-empty">当前文档没有标题。</p>
        </aside>

        <article class="demo-article glass-surface" aria-label="渲染结果">
          <ArticleBody
            :source="source"
            :locale="locale"
            :preview="preview"
            @toc="handleToc"
          />
        </article>
      </div>
    </div>
  </div>
</template>
