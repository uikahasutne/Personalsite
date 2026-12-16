import type { MermaidConfig } from 'mermaid';
import type { MarkdownTheme } from './theme';

export const MAX_MERMAID_SOURCE_LENGTH = 12000;
export const MAX_MERMAID_LINES = 300;
export const MAX_MERMAID_EDGES = 160;
export const MERMAID_TIMEOUT_MS = 6000;

export type MermaidFailureReason = 'too-large' | 'too-complex' | 'timeout' | 'invalid' | 'sanitize';

export class MermaidRenderError extends Error {
  readonly reason: MermaidFailureReason;

  constructor(reason: MermaidFailureReason, message?: string) {
    super(message ?? `mermaid-${reason}`);
    this.name = 'MermaidRenderError';
    this.reason = reason;
  }
}

export interface MermaidRenderResult {
  /** Sanitized SVG markup, safe to embed inside a sandboxed iframe document. */
  svg: string;
  width: number;
  height: number;
}

const EDGE_TOKEN_RE =
  /(?:<-->|o--o|x--x|-->>|->>|-->|---|-\.->|==>|--x|--o|=>|--\)|--\)|\.\.>|\.\.-|~~~)/g;

/**
 * Remove Mermaid frontmatter config and %%{...}%% directives before the
 * diagram ever reaches Mermaid. Directives are the vector for overriding
 * securityLevel/htmlLabels/themeVariables, so none of them are forwarded.
 */
export function stripMermaidDirectives(source: string): string {
  let text = source.replace(/\r\n?/g, '\n');

  // Strip YAML frontmatter at the top (config: / title: / displayMode:).
  const lines = text.split('\n');
  let firstContent = 0;
  while (firstContent < lines.length && (lines[firstContent] ?? '').trim() === '') firstContent += 1;
  if (firstContent < lines.length && (lines[firstContent] ?? '').trim() === '---') {
    let end = -1;
    for (let index = firstContent + 1; index < lines.length; index += 1) {
      if ((lines[index] ?? '').trim() === '---') {
        end = index;
        break;
      }
    }
    if (end !== -1) {
      lines.splice(firstContent, end - firstContent + 1);
      text = lines.join('\n');
    }
  }

  // Remove %%{...}%% directives (also drop any line that still opens one) and
  // blank lines left behind so the cleaned source stays compact.
  text = text.replace(/%%\{[\s\S]*?\}%%/g, '');
  text = text
    .split('\n')
    .filter((line) => line.trim() !== '' && !line.includes('%%{'))
    .join('\n');

  return text.trim();
}

export function prepareMermaidSource(
  source: string,
): { ok: true; source: string } | { ok: false; reason: 'too-large' | 'too-complex' | 'invalid' } {
  if (source.length > MAX_MERMAID_SOURCE_LENGTH) return { ok: false, reason: 'too-large' };
  if (source.split('\n').length > MAX_MERMAID_LINES) return { ok: false, reason: 'too-large' };

  const stripped = stripMermaidDirectives(source);
  if (!stripped) return { ok: false, reason: 'invalid' };
  if (stripped.length > MAX_MERMAID_SOURCE_LENGTH) return { ok: false, reason: 'too-large' };

  const edgeCount = stripped.match(EDGE_TOKEN_RE)?.length ?? 0;
  if (edgeCount > MAX_MERMAID_EDGES) return { ok: false, reason: 'too-complex' };

  return { ok: true, source: stripped };
}

/**
 * Configuration is re-applied before every render and every security-relevant
 * key is listed in `secure`, so even a directive that slipped through could
 * not relax it.
 */
export function createMermaidConfig(theme: MarkdownTheme): MermaidConfig {
  return {
    startOnLoad: false,
    securityLevel: 'strict',
    suppressErrorRendering: true,
    htmlLabels: false,
    maxTextSize: MAX_MERMAID_SOURCE_LENGTH,
    maxEdges: MAX_MERMAID_EDGES,
    deterministicIds: true,
    deterministicIDSeed: 'blog-markdown',
    theme: theme === 'dark' ? 'dark' : 'default',
    fontFamily: 'system-ui, "Microsoft YaHei", "PingFang SC", sans-serif',
    logLevel: 'fatal',
    secure: [
      'securityLevel',
      'startOnLoad',
      'suppressErrorRendering',
      'htmlLabels',
      'maxTextSize',
      'maxEdges',
      'deterministicIds',
      'deterministicIDSeed',
      'theme',
      'themeVariables',
      'fontFamily',
      'altFontFamily',
      'look',
      'layout',
      'wrap',
      'darkMode',
      'flowchart',
      'sequence',
      'gantt',
      'class',
      'state',
      'er',
      'journey',
      'pie',
      'mindmap',
      'timeline',
      'gitGraph',
      'sankey',
      'xychart',
      'quadrantChart',
      'requirement',
      'block',
      'packet',
      'architecture',
      'radar',
      'treemap',
      'c4',
      'kanban',
    ],
    flowchart: { htmlLabels: false, useMaxWidth: true, curve: 'basis' },
    sequence: { useMaxWidth: true },
  };
}

type MermaidModule = typeof import('mermaid');

let mermaidPromise: Promise<MermaidModule> | null = null;

function loadMermaid(): Promise<MermaidModule> {
  if (!mermaidPromise) {
    mermaidPromise = import('mermaid').catch((error: unknown) => {
      mermaidPromise = null;
      throw error;
    });
  }
  return mermaidPromise;
}

const SVG_NS = 'http://www.w3.org/2000/svg';

const FORBIDDEN_SVG_ELEMENTS = new Set([
  'script',
  'foreignobject',
  'iframe',
  'object',
  'embed',
  'audio',
  'video',
  'canvas',
  'meta',
  'base',
  'link',
  'form',
  'input',
  'button',
  'textarea',
  'select',
  'image',
  'animate',
  'animatemotion',
  'animatetransform',
  'set',
  'discard',
  'handler',
  'listener',
]);

const DROP_ATTRIBUTES = new Set([
  'src',
  'srcset',
  'action',
  'formaction',
  'poster',
  'background',
  'ping',
  'data',
  'codebase',
  'cite',
  'longdesc',
  'usemap',
  'manifest',
]);

/** Remove constructs that can execute script or fetch external resources from CSS. */
export function sanitizeCssText(css: string): string {
  return css
    .replace(/@import[^;]*(?:;|$)/gi, '')
    .replace(/@font-face\s*\{[^}]*\}/gi, '')
    .replace(/expression\s*\([^)]*\)/gi, '0')
    .replace(/expression\s*\(/gi, '0(')
    .replace(/javascript\s*:/gi, '')
    .replace(/vbscript\s*:/gi, '')
    .replace(/data\s*:\s*text\/html/gi, '')
    .replace(/-moz-binding\s*:[^;}]*(?:;|(?=}))?/gi, '')
    .replace(/behavior\s*:[^;}]*(?:;|(?=}))?/gi, '')
    .replace(/url\s*\(\s*(['"]?)(?!#)[^)]*\)/gi, 'none');
}

function sanitizeAttributeValue(name: string, value: string): string | null {
  const lower = value.toLowerCase();
  if (/javascript\s*:|vbscript\s*:/.test(lower)) return null;
  if (name === 'style' || /url\s*\(/i.test(value)) {
    return sanitizeCssText(value);
  }
  if (/expression\s*\(/i.test(value)) return null;
  return value;
}

function parseViewBox(value: string | null): { width: number; height: number } | null {
  if (!value) return null;
  const parts = value.trim().split(/[\s,]+/).map(Number);
  if (parts.length !== 4) return null;
  const width = parts[2];
  const height = parts[3];
  if (width === undefined || height === undefined) return null;
  if (!Number.isFinite(width) || !Number.isFinite(height) || width <= 0 || height <= 0) return null;
  return { width, height };
}

function parseNumericLength(value: string | null): number | null {
  if (!value) return null;
  const match = /^\s*(\d+(?:\.\d+)?)(?:px)?\s*$/i.exec(value);
  if (!match) return null;
  const parsed = Number(match[1]);
  return Number.isFinite(parsed) && parsed > 0 ? parsed : null;
}

/**
 * Parse Mermaid's SVG output with an XML parser, strip script/foreignObject/
 * event handlers/external references and return sanitized markup. Returns null
 * when the markup cannot be parsed safely (caller falls back to source).
 */
export function sanitizeMermaidSvg(svg: string): MermaidRenderResult | null {
  if (typeof DOMParser === 'undefined' || typeof XMLSerializer === 'undefined') return null;
  let doc: Document;
  try {
    doc = new DOMParser().parseFromString(svg, 'image/svg+xml');
  } catch {
    return null;
  }
  if (!doc || !doc.documentElement) return null;
  if (doc.documentElement.localName === 'parsererror') return null;
  if (doc.getElementsByTagName('parsererror').length > 0) return null;
  if (doc.documentElement.localName !== 'svg') return null;

  const root = doc.documentElement;

  // Width/height are measured before removing presentation attributes.
  let measured = parseViewBox(root.getAttribute('viewBox'));
  if (!measured) {
    const attrWidth = parseNumericLength(root.getAttribute('width'));
    const attrHeight = parseNumericLength(root.getAttribute('height'));
    if (attrWidth && attrHeight) {
      measured = { width: attrWidth, height: attrHeight };
      root.setAttribute('viewBox', `0 0 ${attrWidth} ${attrHeight}`);
    }
  }
  if (!measured) {
    measured = { width: 800, height: 600 };
    root.setAttribute('viewBox', '0 0 800 600');
  }

  // Walk a static list so removals/unwrapping do not confuse the traversal.
  const all = Array.from(root.getElementsByTagName('*'));
  for (const element of all) {
    if (!element.parentNode) continue;
    const name = element.localName.toLowerCase();

    if (element.namespaceURI !== SVG_NS) {
      element.remove();
      continue;
    }
    if (name === 'a') {
      element.replaceWith(...Array.from(element.childNodes));
      continue;
    }
    if (FORBIDDEN_SVG_ELEMENTS.has(name)) {
      element.remove();
      continue;
    }
    if (name === 'style') {
      element.textContent = sanitizeCssText(element.textContent ?? '');
      continue;
    }

    for (const attr of Array.from(element.attributes)) {
      const attrName = attr.name.toLowerCase();
      const localName = attr.localName.toLowerCase();
      if (attrName.startsWith('on')) {
        element.removeAttributeNode(attr);
        continue;
      }
      if (attrName === 'xmlns' || attrName.startsWith('xmlns:')) continue;
      if (localName === 'href') {
        const target = attr.value.trim();
        if (!target.startsWith('#')) element.removeAttributeNode(attr);
        continue;
      }
      if (DROP_ATTRIBUTES.has(localName)) {
        element.removeAttributeNode(attr);
        continue;
      }
      const sanitized = sanitizeAttributeValue(attrName, attr.value);
      if (sanitized === null) {
        element.removeAttributeNode(attr);
      } else if (sanitized !== attr.value) {
        element.setAttribute(attr.name, sanitized);
      }
    }
  }

  // The root element itself could carry inline styles, sizing or handlers.
  for (const attr of Array.from(root.attributes)) {
    const attrName = attr.name.toLowerCase();
    if (attrName.startsWith('on')) root.removeAttributeNode(attr);
  }
  root.removeAttribute('style');
  root.removeAttribute('width');
  root.removeAttribute('height');

  let serialized: string;
  try {
    serialized = new XMLSerializer().serializeToString(root);
  } catch {
    return null;
  }
  return { svg: serialized, width: measured.width, height: measured.height };
}

/**
 * Build the standalone HTML document embedded in the sandboxed iframe.
 * CSP blocks scripts, frames, forms and every external fetch; the iframe also
 * uses sandbox="" (no allow-scripts, no allow-same-origin) as a second layer.
 */
export function buildMermaidFrameDocument(sanitizedSvg: string): string {
  return [
    '<!doctype html>',
    '<html lang="en">',
    '<head>',
    '<meta charset="utf-8">',
    '<meta http-equiv="Content-Security-Policy" content="default-src \'none\'; style-src \'unsafe-inline\'; img-src data:; font-src \'none\'; media-src \'none\'; connect-src \'none\'; frame-src \'none\'; object-src \'none\'; base-uri \'none\'; form-action \'none\'">',
    '<meta name="referrer" content="no-referrer">',
    '<style>html,body{margin:0;padding:0;background:transparent;overflow:auto}svg{display:block;width:100%;height:auto;max-width:100%;margin:0 auto}</style>',
    '</head>',
    '<body>',
    sanitizedSvg,
    '</body>',
    '</html>',
  ].join('');
}

function cleanupMermaidNodes(id: string): void {
  if (typeof document === 'undefined') return;
  for (const candidate of [id, `d${id}`]) {
    const node = document.getElementById(candidate);
    if (node && node.parentNode && !node.closest('.md-reader')) {
      node.parentNode.removeChild(node);
    }
  }
}

let renderCounter = 0;
let renderQueue: Promise<unknown> = Promise.resolve();

async function renderMermaidNow(source: string, theme: MarkdownTheme): Promise<MermaidRenderResult> {
  const prepared = prepareMermaidSource(source);
  if (!prepared.ok) throw new MermaidRenderError(prepared.reason);

  const mermaid = await loadMermaid();
  const api = mermaid.default;
  api.initialize(createMermaidConfig(theme));

  renderCounter += 1;
  const id = `md-mermaid-${renderCounter}`;
  let timer: ReturnType<typeof setTimeout> | undefined;
  try {
    const renderPromise = api.render(id, prepared.source);
    const timeoutPromise = new Promise<never>((_, reject) => {
      timer = setTimeout(() => reject(new MermaidRenderError('timeout')), MERMAID_TIMEOUT_MS);
    });
    const result = await Promise.race([renderPromise, timeoutPromise]);
    const sanitized = sanitizeMermaidSvg(result.svg);
    if (!sanitized) throw new MermaidRenderError('sanitize');
    return sanitized;
  } catch (error: unknown) {
    if (error instanceof MermaidRenderError) throw error;
    throw new MermaidRenderError('invalid', error instanceof Error ? error.message : undefined);
  } finally {
    if (timer !== undefined) clearTimeout(timer);
    cleanupMermaidNodes(id);
  }
}

/** Serialized, sanitized Mermaid rendering (lazy loads Mermaid on first use). */
export function renderMermaid(source: string, theme: MarkdownTheme): Promise<MermaidRenderResult> {
  const task = renderQueue.then(
    () => renderMermaidNow(source, theme),
    () => renderMermaidNow(source, theme),
  );
  renderQueue = task.then(
    () => undefined,
    () => undefined,
  );
  return task;
}
