import MarkdownIt, {
  type Env,
  type MarkdownIt as MarkdownItInstance,
  type RendererRule,
  type StateBlock,
  type StateCore,
  type StateInline,
  type Token,
} from 'markdown-it';
import type { MarkdownLocale, TocEntry } from '../types';
import { createHeadingIdAllocator, type HeadingIdAllocator } from './anchors';
import { escapeHtml } from './escape';
import { getMessages, interpolate, resolveLocale, type Messages } from '../i18n/messages';
import { MAX_MATH_LENGTH } from './math';
import { isExternalLinkUrl, isPreviewAllowedImageUrl, isSafeImageUrl, isSafeLinkUrl } from './url';

export interface CodeBlockRecord {
  id: string;
  /** Original code, with only the markdown fence's final newline removed. */
  code: string;
  lang: string | null;
}

export interface MathRecord {
  id: string;
  formula: string;
  display: boolean;
}

export interface MermaidRecord {
  id: string;
  source: string;
}

export interface ImageRecord {
  id: string;
  src: string;
  alt: string;
  title: string;
}

export interface ParsedMarkdown {
  html: string;
  toc: TocEntry[];
  codes: Map<string, CodeBlockRecord>;
  maths: Map<string, MathRecord>;
  mermaids: Map<string, MermaidRecord>;
  images: Map<string, ImageRecord>;
}

export interface RenderMarkdownOptions {
  preview: boolean;
  locale: MarkdownLocale;
}

interface RenderState {
  preview: boolean;
  locale: MarkdownLocale;
  messages: Messages;
  allocateHeadingId: HeadingIdAllocator;
  toc: TocEntry[];
  codes: Map<string, CodeBlockRecord>;
  maths: Map<string, MathRecord>;
  mermaids: Map<string, MermaidRecord>;
  images: Map<string, ImageRecord>;
  counters: { code: number; math: number; mermaid: number; image: number };
  linkClosers: string[];
}

function nextId(state: RenderState, kind: keyof RenderState['counters']): string {
  state.counters[kind] += 1;
  return `${kind}-${state.counters[kind]}`;
}

function getState(env: Env | Record<string, unknown> | undefined): RenderState | undefined {
  return (env as { mdState?: RenderState } | undefined)?.mdState;
}

function extractInlineText(token: Token): string {
  const parts: string[] = [];
  for (const child of token.children ?? []) {
    switch (child.type) {
      case 'text':
      case 'text_special':
      case 'code_inline':
      case 'math_inline':
        parts.push(child.content);
        break;
      case 'image':
        parts.push(imageAltText(child));
        break;
      case 'softbreak':
      case 'hardbreak':
        parts.push(' ');
        break;
      default:
        if (child.children && child.children.length > 0) {
          parts.push(extractInlineText(child));
        }
        break;
    }
  }
  return parts.join('').replace(/\s+/g, ' ').trim();
}

function attrString(token: Token, name: string): string {
  const value = token.attrGet(name);
  return value === null || value === undefined ? '' : String(value);
}

function imageAltText(token: Token): string {
  if (!token.children || token.children.length === 0) return token.content ?? '';
  const parts: string[] = [];
  for (const child of token.children) {
    switch (child.type) {
      case 'text':
      case 'text_special':
      case 'code_inline':
        parts.push(child.content);
        break;
      case 'image':
        parts.push(imageAltText(child));
        break;
      case 'softbreak':
      case 'hardbreak':
        parts.push(' ');
        break;
      default:
        break;
    }
  }
  return parts.join('');
}

/* ------------------------------------------------------------------ */
/* Math                                                                */
/* ------------------------------------------------------------------ */

function mathInlineRule(state: StateInline, silent: boolean): boolean {
  const src = state.src;
  const pos = state.pos;
  if (src.charCodeAt(pos) !== 0x24 /* $ */) return false;
  if (src.charCodeAt(pos + 1) === 0x24) return false; // $$ is block math
  const start = pos + 1;
  if (start >= state.posMax) return false;

  const first = src.charCodeAt(start);
  if (first === 0x20 || first === 0x09 || first === 0x0a || first === 0x24) return false;

  let end = start;
  let closed = false;
  while (end < state.posMax) {
    const ch = src.charCodeAt(end);
    if (ch === 0x5c /* \ */) {
      end += 2;
      continue;
    }
    if (ch === 0x24) {
      const prev = src.charCodeAt(end - 1);
      if (prev === 0x20 || prev === 0x09 || prev === 0x0a || prev === 0x24) {
        end += 1;
        continue;
      }
      // "$5 ... $10": a closing dollar directly before a digit is currency.
      const next = src.charCodeAt(end + 1);
      if (next >= 0x30 && next <= 0x39) return false;
      closed = true;
      break;
    }
    if (ch === 0x0a && src.charCodeAt(end + 1) === 0x0a) return false;
    end += 1;
  }
  if (!closed) return false;

  const content = src.slice(start, end);
  if (!content.trim()) return false;
  if (content.length > MAX_MATH_LENGTH) return false;

  if (!silent) {
    const token = state.push('math_inline', 'math', 0);
    token.content = content;
    token.markup = '$';
  }
  state.pos = end + 1;
  return true;
}

function mathBlockRule(
  state: StateBlock,
  startLine: number,
  endLine: number,
  silent: boolean,
): boolean {
  if (state.sCount[startLine]! - state.blkIndent >= 4) return false;
  const start = state.bMarks[startLine]! + state.tShift[startLine]!;
  const max = state.eMarks[startLine]!;
  if (start + 2 > max) return false;
  if (state.src.charCodeAt(start) !== 0x24 || state.src.charCodeAt(start + 1) !== 0x24) {
    return false;
  }

  const firstLineRest = state.src.slice(start + 2, max);
  const trimmedRest = firstLineRest.trim();
  let content: string;
  let nextLine = startLine + 1;

  if (trimmedRest.length > 0 && trimmedRest.endsWith('$$')) {
    const inner = trimmedRest.slice(0, -2).trim();
    if (!inner) return false;
    content = inner;
  } else {
    const collected: string[] = [];
    if (trimmedRest.length > 0) collected.push(firstLineRest);
    let found = false;
    for (let line = startLine + 1; line < endLine; line += 1) {
      const lineStart = state.bMarks[line]! + state.tShift[line]!;
      const lineEnd = state.eMarks[line]!;
      if (lineStart > lineEnd) continue;
      const raw = state.src.slice(lineStart, lineEnd);
      const trimmed = raw.trim();
      if (trimmed.endsWith('$$')) {
        const beforeClose = trimmed.slice(0, -2);
        if (beforeClose.trim().length > 0) collected.push(beforeClose);
        found = true;
        nextLine = line + 1;
        break;
      }
      collected.push(raw);
    }
    if (!found) return false;
    content = collected.join('\n').trim();
    if (!content) return false;
  }

  if (silent) return true;
  const token = state.push('math_block', 'math', 0);
  token.block = true;
  token.content = content;
  token.markup = '$$';
  token.map = [startLine, nextLine];
  state.line = nextLine;
  return true;
}

function renderMath(state: RenderState, formula: string, display: boolean): string {
  const id = nextId(state, 'math');
  state.maths.set(id, { id, formula, display });
  const escapedFormula = escapeHtml(formula);
  const target =
    `<span class="md-math-target" data-md-math-target="${id}"></span>` +
    `<code class="md-math-fallback" data-md-math-fallback="${id}" hidden>${escapedFormula}</code>` +
    `<span class="md-math-note" data-md-math-note="${id}" role="status" hidden></span>`;
  if (display) {
    return (
      `<figure class="md-math md-math--block" data-md-math="${id}" data-md-math-display="block">` +
      target +
      `</figure>`
    );
  }
  return (
    `<span class="md-math md-math--inline" data-md-math="${id}" data-md-math-display="inline">` +
    target +
    `</span>`
  );
}

/* ------------------------------------------------------------------ */
/* Headings                                                            */
/* ------------------------------------------------------------------ */

function headingRule(state: StateCore): void {
  const renderState = getState(state.env);
  if (!renderState) return;
  const tokens = state.tokens;
  for (let index = 0; index < tokens.length; index += 1) {
    const token = tokens[index];
    if (!token || token.type !== 'heading_open') continue;
    const inline = tokens[index + 1];
    if (!inline || inline.type !== 'inline') continue;
    const text = extractInlineText(inline);
    const id = renderState.allocateHeadingId(text);
    token.attrSet('id', id);
    const level = Number.parseInt(token.tag.slice(1), 10);
    if (level >= 1 && level <= 6) {
      renderState.toc.push({ id, text, level });
    }
  }
}

/* ------------------------------------------------------------------ */
/* Fences, code, mermaid                                               */
/* ------------------------------------------------------------------ */

export function normalizeFenceLanguage(info: string): string {
  const raw = info.trim().split(/\s+/)[0] ?? '';
  return raw
    .toLowerCase()
    .replace(/^\{?\.?/, '')
    .replace(/[^a-z0-9+#._-]/g, '')
    .slice(0, 32);
}

function renderMermaidBlock(state: RenderState, source: string): string {
  const id = nextId(state, 'mermaid');
  state.mermaids.set(id, { id, source });
  const messages = state.messages;
  return (
    `<figure class="md-mermaid" data-md-mermaid="${id}" data-md-mermaid-state="pending">` +
    `<figcaption class="md-mermaid-head"><span class="md-mermaid-label">${escapeHtml(messages.mermaidLabel)}</span></figcaption>` +
    `<div class="md-mermaid-stage" data-md-mermaid-stage="${id}"></div>` +
    `<p class="md-mermaid-status" role="status" data-md-mermaid-status="${id}" hidden></p>` +
    `<details class="md-mermaid-source" data-md-mermaid-source="${id}">` +
    `<summary>${escapeHtml(messages.mermaidSourceSummary)}</summary>` +
    `<pre class="md-pre" tabindex="0"><code class="language-mermaid" data-md-mermaid-code="${id}">${escapeHtml(source)}</code></pre>` +
    `</details>` +
    `</figure>`
  );
}

const COPY_ICON =
  '<svg class="md-icon" viewBox="0 0 24 24" width="16" height="16" aria-hidden="true" focusable="false">' +
  '<rect x="9" y="9" width="11" height="11" rx="2" fill="none" stroke="currentColor" stroke-width="1.8"/>' +
  '<path d="M5 15V6a2 2 0 0 1 2-2h9" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/>' +
  '</svg>';

function renderCodeBlock(state: RenderState, rawLang: string, code: string, filename = ''): string {
  const id = nextId(state, 'code');
  const lang = rawLang || null;
  state.codes.set(id, { id, code, lang });
  const messages = state.messages;
  const displayLang = lang ?? messages.plainText;
  const copyLabel = escapeHtml(messages.copyCode);
  const preLabel = escapeHtml(messages.codeBlockLabel);
  const classLang = lang ? ` class="language-${escapeHtml(lang)}"` : '';
  return (
    `<figure class="md-code" data-md-code="${id}" data-lang="${escapeHtml(lang ?? '')}"${filename ? ` data-filename="${escapeHtml(filename)}"` : ''}>` +
    `<figcaption class="md-code-head">` +
    `<span class="md-code-lang">${escapeHtml(displayLang)}</span>` +
    `<button type="button" class="md-code-copy" data-md-copy="${id}" aria-label="${copyLabel}" title="${copyLabel}">` +
    COPY_ICON +
    `<span class="md-code-copy-label" data-md-copy-label>${copyLabel}</span>` +
    `</button>` +
    `</figcaption>` +
    `<pre class="md-pre" tabindex="0" aria-label="${preLabel}">` +
    `<code${classLang} data-md-code-body="${id}">${escapeHtml(code)}</code>` +
    `</pre>` +
    `</figure>`
  );
}

/* ------------------------------------------------------------------ */
/* Images & links                                                      */
/* ------------------------------------------------------------------ */

function renderImage(state: RenderState, token: Token): string {
  const messages = state.messages;
  const rawSrc = attrString(token, 'src').trim();
  const alt = imageAltText(token);
  const title = attrString(token, 'title');

  if (!isSafeImageUrl(rawSrc)) {
    const label = alt
      ? interpolate(messages.imageBlockedUnsafe, { alt })
      : messages.imageBlockedUnsafeNoAlt;
    return `<span class="md-image-blocked md-image-blocked--unsafe" role="img" aria-label="${escapeHtml(label)}">${escapeHtml(label)}</span>`;
  }

  if (state.preview && !isPreviewAllowedImageUrl(rawSrc)) {
    const label = alt
      ? interpolate(messages.imageBlockedRemote, { alt })
      : messages.imageBlockedRemoteNoAlt;
    return `<span class="md-image-blocked" role="img" aria-label="${escapeHtml(label)}">${escapeHtml(label)}</span>`;
  }

  const id = nextId(state, 'image');
  state.images.set(id, { id, src: rawSrc, alt, title });
  const zoomLabel = alt
    ? interpolate(messages.imageZoomOpenAlt, { alt })
    : messages.imageZoomOpen;
  const attrs = [
    'class="md-image"',
    `src="${escapeHtml(rawSrc)}"`,
    `alt="${escapeHtml(alt)}"`,
    title ? `title="${escapeHtml(title)}"` : '',
    'loading="lazy"',
    'decoding="async"',
    'referrerpolicy="no-referrer"',
    `data-md-zoom="${id}"`,
    'tabindex="0"',
    'role="button"',
    'aria-haspopup="dialog"',
    `aria-label="${escapeHtml(zoomLabel)}"`,
  ].filter(Boolean);
  return `<img ${attrs.join(' ')} />`;
}

function renderLinkOpen(state: RenderState, token: Token): string {
  const rawHref = attrString(token, 'href').trim();
  const title = attrString(token, 'title');

  if (!isSafeLinkUrl(rawHref)) {
    state.linkClosers.push('</span>');
    return '<span class="md-link md-link--blocked">';
  }

  if (state.preview) {
    const inertTitle = interpolate(state.messages.linkInertTitle, { href: rawHref });
    state.linkClosers.push('</a>');
    return (
      `<a class="md-link md-link--inert" aria-disabled="true" data-md-inert-link="${escapeHtml(rawHref)}"` +
      ` title="${escapeHtml(inertTitle)}">`
    );
  }

  const external = isExternalLinkUrl(rawHref);
  const attrs = [`class="md-link${external ? ' md-link--external' : ''}"`, `href="${escapeHtml(rawHref)}"`];
  if (title) attrs.push(`title="${escapeHtml(title)}"`);
  if (external) attrs.push('target="_blank"', 'rel="noopener noreferrer nofollow"');
  state.linkClosers.push('</a>');
  return `<a ${attrs.join(' ')}>`;
}

/* ------------------------------------------------------------------ */
/* MarkdownIt setup                                                    */
/* ------------------------------------------------------------------ */

function createRenderer(): MarkdownItInstance {
  const md = new MarkdownIt({
    html: false,
    xhtmlOut: false,
    breaks: false,
    langPrefix: 'language-',
    linkify: true,
    typographer: false,
  });

  // Defense in depth: raw HTML is both disabled in options and removed as rules.
  md.disable(['html_block', 'html_inline']);

  // Shared validateLink gate; renderers apply link/image-specific rules again.
  md.validateLink = (url: string): boolean => isSafeLinkUrl(url) || isSafeImageUrl(url);

  md.block.ruler.before('fence', 'math_block', mathBlockRule, {
    alt: ['paragraph', 'reference', 'blockquote', 'list'],
  });
  md.inline.ruler.after('escape', 'math_inline', mathInlineRule);
  md.core.ruler.after('inline', 'md_heading_ids', headingRule);

  const fenceRule: RendererRule = (tokens, idx, _options, env) => {
    const state = getState(env);
    const token = tokens[idx];
    if (!state || !token) return '';
    const rawLang = normalizeFenceLanguage(token.info ?? '');
    const code = (token.content ?? '').replace(/\n$/, '');
    if (rawLang === 'mermaid') return renderMermaidBlock(state, code);
    const filename = /(?:^|\s)title="([^"\r\n]{1,120})"/.exec(token.info ?? '')?.[1];
    return renderCodeBlock(state, rawLang, code, filename);
  };

  const mathInlineRender: RendererRule = (tokens, idx, _options, env) => {
    const state = getState(env);
    const token = tokens[idx];
    if (!state || !token) return '';
    return renderMath(state, token.content, false);
  };

  const mathBlockRender: RendererRule = (tokens, idx, _options, env) => {
    const state = getState(env);
    const token = tokens[idx];
    if (!state || !token) return '';
    return renderMath(state, token.content, true);
  };

  const imageRender: RendererRule = (tokens, idx, _options, env) => {
    const state = getState(env);
    const token = tokens[idx];
    if (!state || !token) return '';
    return renderImage(state, token);
  };

  const linkOpenRender: RendererRule = (tokens, idx, _options, env) => {
    const state = getState(env);
    const token = tokens[idx];
    if (!state || !token) return '';
    return renderLinkOpen(state, token);
  };

  const linkCloseRender: RendererRule = (_tokens, _idx, _options, env) => {
    const state = getState(env);
    return state?.linkClosers.pop() ?? '</a>';
  };

  const tableOpenRender: RendererRule = (_tokens, _idx, _options, env) => {
    const state = getState(env);
    const label = escapeHtml(state?.messages.tableLabel ?? 'Table');
    return `<div class="md-table-scroll" role="region" tabindex="0" aria-label="${label}"><table>`;
  };

  const tableCloseRender: RendererRule = () => '</table></div>';

  // Even if HTML rules were somehow enabled, never emit raw HTML.
  const escapedHtmlRender: RendererRule = (tokens, idx) => escapeHtml(tokens[idx]?.content ?? '');

  md.renderer.rules.fence = fenceRule;
  md.renderer.rules.math_inline = mathInlineRender;
  md.renderer.rules.math_block = mathBlockRender;
  md.renderer.rules.image = imageRender;
  md.renderer.rules.link_open = linkOpenRender;
  md.renderer.rules.link_close = linkCloseRender;
  md.renderer.rules.table_open = tableOpenRender;
  md.renderer.rules.table_close = tableCloseRender;
  md.renderer.rules.html_block = escapedHtmlRender;
  md.renderer.rules.html_inline = escapedHtmlRender;

  return md;
}

const markdownIt = createRenderer();

export function renderMarkdown(source: string, options: RenderMarkdownOptions): ParsedMarkdown {
  const locale = resolveLocale(options.locale);
  const state: RenderState = {
    preview: options.preview,
    locale,
    messages: getMessages(locale),
    allocateHeadingId: createHeadingIdAllocator(),
    toc: [],
    codes: new Map(),
    maths: new Map(),
    mermaids: new Map(),
    images: new Map(),
    counters: { code: 0, math: 0, mermaid: 0, image: 0 },
    linkClosers: [],
  };
  const env: Env = { mdState: state } as Env & { mdState: RenderState };

  let html: string;
  try {
    html = markdownIt.render(typeof source === 'string' ? source : '', env);
  } catch {
    // Never crash the reader because of a parser failure: show escaped source.
    html =
      '<pre class="md-pre md-parse-fallback" tabindex="0"><code>' +
      escapeHtml(typeof source === 'string' ? source : '') +
      '</code></pre>';
  }

  return {
    html,
    toc: state.toc,
    codes: state.codes,
    maths: state.maths,
    mermaids: state.mermaids,
    images: state.images,
  };
}
