<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import type { MarkdownLocale, MarkdownReaderEmits, MarkdownReaderProps, TocEntry } from '../types';
import { getMessages, resolveLocale } from '../i18n/messages';
import { renderMarkdown, type MermaidRecord, type ParsedMarkdown } from '../core/markdown';
import { highlightCode } from '../core/highlight';
import { MathRenderError, renderMathToString } from '../core/math';
import {
  buildMermaidFrameDocument,
  MermaidRenderError,
  renderMermaid,
  type MermaidRenderResult,
} from '../core/mermaid';
import { detectTheme, type MarkdownTheme } from '../core/theme';

const props = withDefaults(defineProps<MarkdownReaderProps>(), {
  locale: 'zh-CN',
  preview: false,
});

const emit = defineEmits<MarkdownReaderEmits>();

const resolvedLocale = computed<MarkdownLocale>(() => resolveLocale(props.locale));
const messages = computed(() => getMessages(resolvedLocale.value));

const parsed = computed<ParsedMarkdown>(() =>
  renderMarkdown(typeof props.source === 'string' ? props.source : '', {
    preview: Boolean(props.preview),
    locale: resolvedLocale.value,
  }),
);

const html = computed(() => parsed.value.html);

/* ------------------------------------------------------------------ */
/* Theme                                                               */
/* ------------------------------------------------------------------ */

const theme = ref<MarkdownTheme>(detectTheme());
let themeCleanup: (() => void) | null = null;
let mounted = false;

/* ------------------------------------------------------------------ */
/* TOC                                                                 */
/* ------------------------------------------------------------------ */

let lastTocKey = '';
watch(
  () => parsed.value.toc,
  (entries: TocEntry[]) => {
    const key = JSON.stringify(entries);
    if (key === lastTocKey) return;
    lastTocKey = key;
    emit(
      'toc',
      entries.map((entry) => ({ ...entry })),
    );
  },
  { immediate: true, flush: 'post' },
);

/* ------------------------------------------------------------------ */
/* DOM references and hydration                                        */
/* ------------------------------------------------------------------ */

const rootRef = ref<HTMLElement | null>(null);
let parseToken = 0;
let mermaidRun = 0;
let diagramObserver: IntersectionObserver | undefined;
let mermaidSequence = 0;
const timers = new Set<ReturnType<typeof setTimeout>>();

function hydrateAll(state: ParsedMarkdown, token: number): void {
  const root = rootRef.value;
  if (!root) return;
  void hydrateCode(state, token);
  void hydrateMath(state, token);
  void hydrateMermaids(state, token);
}

async function hydrateCode(state: ParsedMarkdown, token: number): Promise<void> {
  const root = rootRef.value;
  if (!root) return;
  const jobs: Promise<void>[] = [];
  for (const record of state.codes.values()) {
    if (!record.lang) continue;
    const node = root.querySelector<HTMLElement>(`code[data-md-code-body="${record.id}"]`);
    if (!node) continue;
    jobs.push(
      highlightCode(record.code, record.lang).then((highlighted) => {
        if (highlighted === null) return;
        if (token !== parseToken || !mounted || !node.isConnected) return;
        node.innerHTML = highlighted;
        node.closest('.md-code')?.setAttribute('data-md-highlighted', 'true');
      }),
    );
  }
  await Promise.all(jobs);
}

async function hydrateMath(state: ParsedMarkdown, token: number): Promise<void> {
  const root = rootRef.value;
  if (!root || state.maths.size === 0) return;
  for (const record of state.maths.values()) {
    if (token !== parseToken || !mounted) return;
    const target = root.querySelector<HTMLElement>(`[data-md-math-target="${record.id}"]`);
    const fallback = root.querySelector<HTMLElement>(`[data-md-math-fallback="${record.id}"]`);
    const note = root.querySelector<HTMLElement>(`[data-md-math-note="${record.id}"]`);
    if (!target || !fallback) continue;
    const wrapper = target.closest<HTMLElement>('.md-math');
    try {
      const rendered = await renderMathToString(record.formula, record.display);
      if (token !== parseToken || !mounted) return;
      target.innerHTML = rendered;
      target.hidden = false;
      fallback.hidden = true;
      if (note) {
        note.hidden = true;
        note.textContent = '';
      }
      wrapper?.setAttribute('data-md-math-state', 'ready');
    } catch (error: unknown) {
      if (token !== parseToken || !mounted) return;
      const reason = error instanceof MathRenderError ? error.reason : 'invalid';
      target.replaceChildren();
      target.hidden = true;
      fallback.hidden = false;
      if (note) {
        note.textContent =
          reason === 'too-large' ? messages.value.mathTooLarge : messages.value.mathFailed;
        note.hidden = false;
      }
      wrapper?.setAttribute('data-md-math-state', 'error');
    }
  }
}

function createMermaidFrame(
  result: MermaidRenderResult,
  title: string,
  id: string,
): HTMLIFrameElement {
  const frame = document.createElement('iframe');
  frame.className = 'md-mermaid-frame';
  frame.setAttribute('sandbox', '');
  frame.setAttribute('referrerpolicy', 'no-referrer');
  frame.setAttribute('loading', 'lazy');
  frame.setAttribute('title', title);
  frame.setAttribute('data-md-mermaid-frame', id);
  frame.srcdoc = buildMermaidFrameDocument(result.svg);
  const ratio =
    result.width > 0 && result.height > 0 ? result.width / result.height : 4 / 3;
  const clamped = Math.min(4, Math.max(0.25, ratio));
  frame.style.aspectRatio = String(Number(clamped.toFixed(4)));
  frame.style.width = '100%';
  frame.style.height = 'auto';
  return frame;
}

function mermaidErrorText(error: unknown): string {
  const reason = error instanceof MermaidRenderError ? error.reason : 'invalid';
  const copy = messages.value;
  if (reason === 'too-large' || reason === 'too-complex') return copy.mermaidTooLarge;
  if (reason === 'timeout') return copy.mermaidTimeout;
  return copy.mermaidFailed;
}

function hydrateMermaids(state: ParsedMarkdown, token: number): void {
  diagramObserver?.disconnect();
  const run = ++mermaidRun;
  const root = rootRef.value;
  if (!root || state.mermaids.size === 0) return;
  const activeTheme = theme.value;

  async function draw(record: MermaidRecord, figure: HTMLElement) {
    if (run !== mermaidRun || token !== parseToken || !mounted) return;
    const stage = figure.querySelector<HTMLElement>('[data-md-mermaid-stage]');
    const status = figure.querySelector<HTMLElement>('[data-md-mermaid-status]');
    const sourceDetails = figure.querySelector<HTMLDetailsElement>('[data-md-mermaid-source]');

    figure.setAttribute('data-md-mermaid-state', 'loading');
    if (status) {
      status.hidden = false;
      status.textContent = messages.value.mermaidLoading;
    }
    if (stage) stage.replaceChildren();

    try {
      const result = await renderMermaid(record.source, activeTheme);
      if (run !== mermaidRun || token !== parseToken || !mounted) return;
      if (!stage) throw new MermaidRenderError('invalid');
      mermaidSequence += 1;
      const frame = createMermaidFrame(
        result,
        messages.value.mermaidFrameTitle,
        `${record.id}-${mermaidSequence}`,
      );
      stage.replaceChildren(frame);
      figure.setAttribute('data-md-mermaid-state', 'ready');
      if (status) {
        status.hidden = true;
        status.textContent = '';
      }
      if (sourceDetails) sourceDetails.open = false;
    } catch (error: unknown) {
      if (run !== mermaidRun || token !== parseToken || !mounted) return;
      figure.setAttribute('data-md-mermaid-state', 'error');
      if (stage) stage.replaceChildren();
      if (status) {
        status.hidden = false;
        status.textContent = mermaidErrorText(error);
      }
      if (sourceDetails) sourceDetails.open = true;
    }
  }

  // Keep the renderer serial, including when several diagrams enter view together.
  let pending = Promise.resolve();
  function enqueue(figure: HTMLElement) {
    const record = state.mermaids.get(figure.dataset.mdMermaid ?? '');
    if (record) pending = pending.then(() => draw(record, figure));
  }
  diagramObserver = !props.preview && typeof IntersectionObserver !== 'undefined'
    ? new IntersectionObserver((entries, observer) => {
      for (const entry of entries) {
        if (!entry.isIntersecting) continue;
        observer.unobserve(entry.target);
        enqueue(entry.target as HTMLElement);
      }
    }, {rootMargin: '800px 0px'})
    : undefined;
  for (const figure of root.querySelectorAll<HTMLElement>('[data-md-mermaid]')) {
    if (diagramObserver) diagramObserver.observe(figure);
    else enqueue(figure);
  }
}

/* ------------------------------------------------------------------ */
/* Copy original code                                                   */
/* ------------------------------------------------------------------ */

const liveMessage = ref('');
const copyResetTimers = new Map<HTMLElement, ReturnType<typeof setTimeout>>();

function announce(text: string): void {
  liveMessage.value = '';
  void nextTick(() => {
    liveMessage.value = text;
  });
}

function legacyCopy(text: string): boolean {
  if (typeof document === 'undefined' || !document.body) return false;
  const textarea = document.createElement('textarea');
  textarea.value = text;
  textarea.setAttribute('readonly', '');
  textarea.setAttribute('aria-hidden', 'true');
  textarea.style.position = 'fixed';
  textarea.style.top = '-1000px';
  textarea.style.left = '-1000px';
  textarea.style.opacity = '0';
  document.body.appendChild(textarea);
  const selection = typeof document.getSelection === 'function' ? document.getSelection() : null;
  const previousRange =
    selection && selection.rangeCount > 0 ? selection.getRangeAt(0).cloneRange() : null;
  let ok = false;
  try {
    textarea.select();
    textarea.setSelectionRange(0, text.length);
    ok = typeof document.execCommand === 'function' && document.execCommand('copy');
  } catch {
    ok = false;
  }
  textarea.remove();
  if (selection && previousRange) {
    selection.removeAllRanges();
    selection.addRange(previousRange);
  }
  return ok;
}

async function writeClipboard(text: string): Promise<boolean> {
  try {
    if (
      typeof navigator !== 'undefined' &&
      navigator.clipboard &&
      typeof navigator.clipboard.writeText === 'function'
    ) {
      await navigator.clipboard.writeText(text);
      return true;
    }
  } catch {
    // Permission or insecure-context failure: try the legacy path below.
  }
  try {
    return legacyCopy(text);
  } catch {
    return false;
  }
}

async function handleCopy(button: HTMLElement): Promise<void> {
  const id = button.getAttribute('data-md-copy');
  if (!id) return;
  const record = parsed.value.codes.get(id);
  if (!record) return;
  const ok = await writeClipboard(record.code);
  if (!button.isConnected) return;
  const copy = messages.value;
  const label = ok ? copy.copied : copy.copyFailed;
  button.setAttribute('data-md-copy-state', ok ? 'copied' : 'failed');
  button.setAttribute('aria-label', label);
  button.setAttribute('title', label);
  const labelNode = button.querySelector<HTMLElement>('[data-md-copy-label]');
  if (labelNode) labelNode.textContent = label;
  announce(label);

  const existing = copyResetTimers.get(button);
  if (existing !== undefined) clearTimeout(existing);
  const timer = setTimeout(() => {
    copyResetTimers.delete(button);
    timers.delete(timer);
    if (!button.isConnected) return;
    const current = messages.value;
    button.removeAttribute('data-md-copy-state');
    button.setAttribute('aria-label', current.copyCode);
    button.setAttribute('title', current.copyCode);
    const node = button.querySelector<HTMLElement>('[data-md-copy-label]');
    if (node) node.textContent = current.copyCode;
  }, 2000);
  copyResetTimers.set(button, timer);
  timers.add(timer);
}

/* ------------------------------------------------------------------ */
/* Image lightbox                                                       */
/* ------------------------------------------------------------------ */

interface LightboxState {
  id: string;
  src: string;
  alt: string;
  title: string;
  trigger: HTMLElement | null;
}

const lightbox = ref<LightboxState | null>(null);
const dialogRef = ref<HTMLElement | null>(null);
const closeButtonRef = ref<HTMLButtonElement | null>(null);
let previousOverflow: { html: string; body: string } | null = null;

function openLightbox(imageId: string, trigger: HTMLElement | null): void {
  const record = parsed.value.images.get(imageId);
  if (!record) return;
  if (lightbox.value) closeLightbox(false);
  lightbox.value = { ...record, trigger };
  if (typeof document !== 'undefined') {
    if (!previousOverflow) {
      previousOverflow = {
        html: document.documentElement.style.overflow,
        body: document.body.style.overflow,
      };
    }
    document.documentElement.style.overflow = 'hidden';
    document.body.style.overflow = 'hidden';
    document.addEventListener('keydown', onLightboxKeydown, true);
  }
  void nextTick(() => {
    closeButtonRef.value?.focus();
  });
}

function closeLightbox(restoreFocus = true): void {
  const current = lightbox.value;
  if (!current) return;
  lightbox.value = null;
  if (typeof document !== 'undefined') {
    document.removeEventListener('keydown', onLightboxKeydown, true);
    if (previousOverflow) {
      document.documentElement.style.overflow = previousOverflow.html;
      document.body.style.overflow = previousOverflow.body;
      previousOverflow = null;
    }
  }
  if (restoreFocus && current.trigger && current.trigger.isConnected) {
    current.trigger.focus();
  }
}

function onLightboxKeydown(event: KeyboardEvent): void {
  if (!lightbox.value) return;
  if (event.key === 'Escape') {
    event.preventDefault();
    event.stopPropagation();
    closeLightbox();
    return;
  }
  if (event.key === 'Tab') {
    const dialog = dialogRef.value;
    if (!dialog) return;
    const focusables = Array.from(
      dialog.querySelectorAll<HTMLElement>('button, [href], [tabindex]:not([tabindex="-1"])'),
    ).filter((element) => !element.hasAttribute('disabled'));
    if (focusables.length === 0) {
      event.preventDefault();
      dialog.focus();
      return;
    }
    const first = focusables[0]!;
    const last = focusables[focusables.length - 1]!;
    const active = document.activeElement;
    if (event.shiftKey) {
      if (active === first || !dialog.contains(active)) {
        event.preventDefault();
        last.focus();
      }
    } else if (active === last || !dialog.contains(active)) {
      event.preventDefault();
      first.focus();
    }
  }
}

/* ------------------------------------------------------------------ */
/* Delegated events                                                     */
/* ------------------------------------------------------------------ */

function onRootClick(event: MouseEvent): void {
  const target = event.target;
  if (!(target instanceof Element)) return;
  const root = rootRef.value;
  if (!root || !root.contains(target)) return;

  const copyButton = target.closest<HTMLElement>('[data-md-copy]');
  if (copyButton) {
    event.preventDefault();
    void handleCopy(copyButton);
    return;
  }

  const zoomTarget = target.closest<HTMLElement>('[data-md-zoom]');
  if (zoomTarget) {
    event.preventDefault();
    event.stopPropagation();
    openLightbox(zoomTarget.getAttribute('data-md-zoom') ?? '', zoomTarget);
    return;
  }

  if (props.preview) {
    const link = target.closest('a');
    if (link) {
      event.preventDefault();
      event.stopPropagation();
    }
  }
}

function onRootKeydown(event: KeyboardEvent): void {
  const target = event.target;
  if (!(target instanceof Element)) return;
  if (event.key === 'Enter' || event.key === ' ' || event.key === 'Spacebar') {
    const zoomTarget = target.closest<HTMLElement>('[data-md-zoom]');
    if (zoomTarget) {
      event.preventDefault();
      event.stopPropagation();
      openLightbox(zoomTarget.getAttribute('data-md-zoom') ?? '', zoomTarget);
      return;
    }
  }
  if (props.preview) {
    const link = target.closest('a');
    if (link) event.preventDefault();
  }
}

/* ------------------------------------------------------------------ */
/* Reactive source / theme updates                                      */
/* ------------------------------------------------------------------ */

watch(parsed, (next) => {
  if (!mounted) return;
  const open = lightbox.value;
  if (open) {
    const nextRecord = next.images.get(open.id);
    if (!nextRecord || nextRecord.src !== open.src) closeLightbox(false);
  }
  const token = ++parseToken;
  void nextTick().then(() => {
    if (mounted && token === parseToken) hydrateAll(next, token);
  });
});

watch(theme, () => {
  if (!mounted || parsed.value.mermaids.size === 0) return;
  const token = parseToken;
  void nextTick().then(() => {
    if (mounted && token === parseToken) void hydrateMermaids(parsed.value, token);
  });
});

/* ------------------------------------------------------------------ */
/* Lifecycle                                                            */
/* ------------------------------------------------------------------ */

onMounted(() => {
  mounted = true;
  theme.value = detectTheme();

  const onThemeChange = (): void => {
    theme.value = detectTheme();
  };
  const observer =
    typeof MutationObserver !== 'undefined' && typeof document !== 'undefined'
      ? new MutationObserver(onThemeChange)
      : null;
  observer?.observe(document.documentElement, {
    attributes: true,
    attributeFilter: ['data-theme'],
  });
  const media =
    typeof window !== 'undefined' && typeof window.matchMedia === 'function'
      ? window.matchMedia('(prefers-color-scheme: dark)')
      : null;
  media?.addEventListener?.('change', onThemeChange);
  themeCleanup = () => {
    observer?.disconnect();
    media?.removeEventListener?.('change', onThemeChange);
  };

  const token = ++parseToken;
  hydrateAll(parsed.value, token);
});

onBeforeUnmount(() => {
  mounted = false;
  parseToken += 1;
  mermaidRun += 1;
  diagramObserver?.disconnect();
  closeLightbox(false);
  themeCleanup?.();
  themeCleanup = null;
  for (const timer of timers) clearTimeout(timer);
  timers.clear();
  copyResetTimers.clear();
});
</script>

<template>
  <div
    ref="rootRef"
    class="md-reader"
    :data-md-theme="theme"
    :data-md-locale="resolvedLocale"
    :data-md-preview="preview ? 'true' : undefined"
    @click="onRootClick"
    @keydown="onRootKeydown"
  >
    <div class="md-content" v-html="html"></div>
    <span class="md-sr-only" role="status" aria-live="polite">{{ liveMessage }}</span>
    <Teleport to="body">
      <div
        v-if="lightbox"
        class="md-lightbox"
        data-md-lightbox
        @click.self="closeLightbox()"
      >
        <div
          ref="dialogRef"
          class="md-lightbox-dialog"
          role="dialog"
          aria-modal="true"
          :aria-label="messages.imageZoomDialog"
          tabindex="-1"
        >
          <button
            ref="closeButtonRef"
            type="button"
            class="md-lightbox-close"
            :aria-label="messages.imageZoomClose"
            :title="messages.imageZoomClose"
            @click="closeLightbox()"
          >
            <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true" focusable="false">
              <path
                d="M6 6l12 12M18 6L6 18"
                fill="none"
                stroke="currentColor"
                stroke-width="2"
                stroke-linecap="round"
              />
            </svg>
          </button>
          <img
            class="md-lightbox-image"
            :src="lightbox.src"
            :alt="lightbox.alt || messages.imageZoomDialog"
            :title="lightbox.title || undefined"
            data-md-lightbox-image
          />
          <p v-if="lightbox.alt" class="md-lightbox-caption">{{ lightbox.alt }}</p>
        </div>
      </div>
    </Teleport>
  </div>
</template>

<style src="../styles/markdown.css"></style>
