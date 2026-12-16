import { describe, expect, it } from 'vitest';
import {
  buildMermaidFrameDocument,
  createMermaidConfig,
  MAX_MERMAID_EDGES,
  MAX_MERMAID_LINES,
  MAX_MERMAID_SOURCE_LENGTH,
  prepareMermaidSource,
  sanitizeMermaidSvg,
  stripMermaidDirectives,
} from '../src/core/mermaid';
import { mountReader, waitForCondition } from './helpers';

describe('mermaid source preparation', () => {
  it('strips YAML frontmatter and %%{...}%% directives completely', () => {
    const source = [
      '---',
      'title: Evil',
      'config:',
      '  securityLevel: loose',
      '  flowchart:',
      '    htmlLabels: true',
      '---',
      '%%{init: {"securityLevel":"loose","themeVariables":{"fontFamily":"<img src=x onerror=alert(1)>"}}}%%',
      'flowchart TD',
      'A[开始] --> B[结束]',
    ].join('\n');
    const stripped = stripMermaidDirectives(source);
    expect(stripped).toBe('flowchart TD\nA[开始] --> B[结束]');
    expect(stripped).not.toContain('%%{');
    expect(stripped).not.toContain('securityLevel');
    expect(stripped).not.toContain('htmlLabels');
  });

  it('removes directives on single-line, mid-document and malformed lines', () => {
    expect(stripMermaidDirectives('%%{init: {"theme":"dark"}}%%\nflowchart LR\nA-->B')).toBe(
      'flowchart LR\nA-->B',
    );
    expect(
      stripMermaidDirectives('flowchart LR\n%%{wrap}%%\nA-->B'),
    ).toBe('flowchart LR\nA-->B');
    expect(
      stripMermaidDirectives('flowchart LR\n%%{init: {"securityLevel":"loose"}\nA-->B'),
    ).toBe('flowchart LR\nA-->B');
    expect(stripMermaidDirectives('%%{init: {"securityLevel":"loose"}}%%')).toBe('');
  });

  it('rejects empty, oversized and overly complex diagrams', () => {
    expect(prepareMermaidSource('%%{init: {"securityLevel":"loose"}}%%')).toEqual({
      ok: false,
      reason: 'invalid',
    });
    expect(prepareMermaidSource('---\nconfig:\n  securityLevel: loose\n---')).toEqual({
      ok: false,
      reason: 'invalid',
    });
    expect(prepareMermaidSource('x'.repeat(MAX_MERMAID_SOURCE_LENGTH + 1))).toEqual({
      ok: false,
      reason: 'too-large',
    });
    const tooManyLines = Array.from({ length: MAX_MERMAID_LINES + 1 }, () => 'A').join('\n');
    expect(prepareMermaidSource(tooManyLines)).toEqual({ ok: false, reason: 'too-large' });

    const tooManyEdges = [
      'flowchart LR',
      ...Array.from({ length: MAX_MERMAID_EDGES + 1 }, (_, index) => `A${index} --> B${index}`),
    ].join('\n');
    expect(prepareMermaidSource(tooManyEdges)).toEqual({ ok: false, reason: 'too-complex' });

    const allowed = prepareMermaidSource('flowchart LR\nA --> B');
    expect(allowed).toEqual({ ok: true, source: 'flowchart LR\nA --> B' });
  });

  it('creates a strict immutable security configuration per theme', () => {
    const light = createMermaidConfig('light');
    expect(light.securityLevel).toBe('strict');
    expect(light.htmlLabels).toBe(false);
    expect(light.startOnLoad).toBe(false);
    expect(light.suppressErrorRendering).toBe(true);
    expect(light.maxTextSize).toBe(MAX_MERMAID_SOURCE_LENGTH);
    expect(light.maxEdges).toBe(MAX_MERMAID_EDGES);
    expect(light.theme).toBe('default');
    for (const key of ['securityLevel', 'htmlLabels', 'startOnLoad', 'theme', 'maxEdges', 'themeVariables', 'fontFamily']) {
      expect(light.secure).toContain(key);
    }
    expect(light.flowchart?.htmlLabels).toBe(false);

    const dark = createMermaidConfig('dark');
    expect(dark.theme).toBe('dark');
  });
});

describe('mermaid SVG sanitization and iframe document', () => {
  const maliciousSvg = [
    '<?xml version="1.0" encoding="UTF-8"?>',
    '<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" id="d" width="640" height="480" viewBox="0 0 640 480" style="max-width:640px" onload="window.__xss=1">',
    '<script>window.__xss=2</script>',
    '<style>@import url("https://evil.example/x.css"); .node{fill:url(#grad);background:url(https://evil.example/bg.png)} .bad{behavior:url(x);width:expression(alert(1))}</style>',
    '<defs><marker id="arrow"><path d="M0 0"/></marker></defs>',
    '<a href="https://evil.example" xlink:href="javascript:alert(1)"><text>linked</text></a>',
    '<a href="#local"><text>local</text></a>',
    '<foreignObject width="10" height="10"><iframe xmlns="http://www.w3.org/1999/xhtml" src="https://evil.example"></iframe></foreignObject>',
    '<image href="https://evil.example/img.png" width="10" height="10"/>',
    '<use href="https://evil.example/sprite.svg#x"/>',
    '<use href="#arrow"/>',
    '<rect class="x" onmouseover="window.__xss=3" onclick="alert(1)" fill="url(#grad)" width="10" height="10"/>',
    '<set attributeName="href" to="javascript:alert(1)"/>',
    '<animate attributeName="x" from="0" to="10" dur="1s"/>',
    '<textarea xmlns="http://www.w3.org/1999/xhtml">x</textarea>',
    '<text>safe label</text>',
    '</svg>',
  ].join('');

  it('removes scripts, foreign content, event handlers, external references and unsafe CSS', () => {
    const result = sanitizeMermaidSvg(maliciousSvg);
    expect(result).not.toBeNull();
    const svg = result!.svg;
    expect(result!.width).toBe(640);
    expect(result!.height).toBe(480);

    expect(svg).not.toContain('evil.example');
    expect(svg).not.toContain('javascript:');
    expect(svg).not.toContain('expression(');
    expect(svg).not.toContain('@import');
    expect(svg).not.toContain('<script');
    expect(svg.toLowerCase()).not.toContain('foreignobject');
    expect(svg.toLowerCase()).not.toContain('<iframe');
    expect(svg.toLowerCase()).not.toContain('<image');
    expect(svg.toLowerCase()).not.toContain('<set');
    expect(svg.toLowerCase()).not.toContain('<animate');
    expect(svg).not.toMatch(/\son[a-z]+\s*=/i);
    expect(svg).not.toContain('behavior:');
    expect(svg).not.toContain('url(https://');
    expect(svg).toContain('url(#grad)');
    expect(svg).not.toContain('<a ');
    expect(svg).toContain('href="#arrow"');
    expect(svg).toContain('safe label');
    expect(svg).toContain('linked');
    expect(svg).toContain('local');
    expect(svg).toContain('viewBox="0 0 640 480"');
    expect(svg).not.toMatch(/<svg[^>]*\swidth=/);
    expect(svg).not.toMatch(/<svg[^>]*\sheight=/);
    expect(svg).not.toMatch(/<svg[^>]*\sstyle=/);
    expect(svg.indexOf('xlink:href="javascript')).toBe(-1);
  });

  it('derives viewBox from numeric width/height and rejects non-SVG or malformed markup', () => {
    const simple = sanitizeMermaidSvg(
      '<svg xmlns="http://www.w3.org/2000/svg" width="200px" height="100px"><text>x</text></svg>',
    );
    expect(simple).not.toBeNull();
    expect(simple?.width).toBe(200);
    expect(simple?.height).toBe(100);
    expect(simple?.svg).toContain('viewBox="0 0 200 100"');

    expect(sanitizeMermaidSvg('<div>not svg</div>')).toBeNull();
    expect(sanitizeMermaidSvg('<svg><unclosed></svg>')).toBeNull();
    expect(sanitizeMermaidSvg('')).toBeNull();
  });

  it('builds a sandboxed frame document with a deny-all CSP', () => {
    const doc = buildMermaidFrameDocument(
      '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><text>ok</text></svg>',
    );
    expect(doc).toContain('Content-Security-Policy');
    expect(doc).toContain("default-src 'none'");
    expect(doc).toContain("style-src 'unsafe-inline'");
    expect(doc).toContain("img-src data:");
    expect(doc).toContain("connect-src 'none'");
    expect(doc).toContain("frame-src 'none'");
    expect(doc).toContain("form-action 'none'");
    expect(doc).toContain('referrer');
    expect(doc).toContain('<text>ok</text>');
    expect(doc).not.toContain('<script');
  });
});

describe('MarkdownReader mermaid behavior', () => {
  it('degrades oversized diagrams to readable source without loading Mermaid', async () => {
    const diagram = [
      'flowchart LR',
      ...Array.from({ length: MAX_MERMAID_EDGES + 1 }, (_, index) => `A${index} --> B${index}`),
    ].join('\n');
    const wrapper = mountReader({ source: '```mermaid\n' + diagram + '\n```' });
    const root = wrapper.element as HTMLElement;
    await waitForCondition(
      () => root.querySelector('[data-md-mermaid]')?.getAttribute('data-md-mermaid-state') === 'error',
    );
    const figure = root.querySelector<HTMLElement>('.md-mermaid')!;
    expect(figure.querySelector('[data-md-mermaid-status]')?.textContent).toBe(
      '图表过于复杂或过长，已降级为源码',
    );
    const details = figure.querySelector<HTMLDetailsElement>('.md-mermaid-source')!;
    expect(details.open).toBe(true);
    expect(details.querySelector('code')?.textContent).toBe(diagram);
    expect(figure.querySelector('iframe')).toBeNull();
    expect(root.querySelector('script')).toBeNull();
  });

  it('degrades directive-only diagrams to readable source including the original input', async () => {
    const source = '```mermaid\n%%{init: {"securityLevel":"loose","flowchart":{"htmlLabels":true}}}%%\n```';
    const wrapper = mountReader({ source });
    const root = wrapper.element as HTMLElement;
    await waitForCondition(
      () => root.querySelector('[data-md-mermaid]')?.getAttribute('data-md-mermaid-state') === 'error',
    );
    const figure = root.querySelector<HTMLElement>('.md-mermaid')!;
    expect(figure.querySelector('[data-md-mermaid-status]')?.textContent).toBe(
      '图表渲染失败，已显示源码',
    );
    const details = figure.querySelector<HTMLDetailsElement>('.md-mermaid-source')!;
    expect(details.open).toBe(true);
    expect(details.querySelector('code')?.textContent).toContain('%%{init:');
    expect(details.querySelector('code')?.textContent).toContain('securityLevel');
    expect(root.querySelector('script')).toBeNull();
    expect(root.querySelector('iframe')).toBeNull();
  });

  it('falls back for invalid Mermaid syntax and leaves no stray render nodes', async () => {
    const source = '```mermaid\nflowchart TD\nA[Start] -->\n```';
    const wrapper = mountReader({ source });
    const root = wrapper.element as HTMLElement;
    await waitForCondition(
      () => root.querySelector('[data-md-mermaid]')?.getAttribute('data-md-mermaid-state') === 'error',
      15000,
    );
    const figure = root.querySelector<HTMLElement>('.md-mermaid')!;
    expect(figure.querySelector('[data-md-mermaid-status]')?.textContent).toBe(
      '图表渲染失败，已显示源码',
    );
    expect(figure.querySelector<HTMLDetailsElement>('.md-mermaid-source')?.open).toBe(true);
    expect(figure.querySelector('iframe')).toBeNull();
    expect(document.querySelectorAll('[id^="md-mermaid-"]').length).toBe(0);
    expect(document.querySelectorAll('[id^="dmd-mermaid-"]').length).toBe(0);
  });

  it('renders valid diagrams in a sandboxed iframe with CSP', async () => {
    const source = [
      '```mermaid',
      '%%{init: {"securityLevel":"loose","flowchart":{"htmlLabels":true}}}%%',
      'flowchart LR',
      'A[安全开始] --> B[安全结束]',
      '```',
    ].join('\n');
    const wrapper = mountReader({ source });
    const root = wrapper.element as HTMLElement;
    await waitForCondition(() => {
      const state = root.querySelector('[data-md-mermaid]')?.getAttribute('data-md-mermaid-state');
      return state === 'ready' || state === 'error';
    }, 15000);
    const figure = root.querySelector<HTMLElement>('.md-mermaid')!;
    expect(figure.getAttribute('data-md-mermaid-state')).toBe('ready');
    const frame = figure.querySelector<HTMLIFrameElement>('iframe.md-mermaid-frame');
    expect(frame).not.toBeNull();
    expect(frame?.getAttribute('sandbox')).toBe('');
    expect(frame?.getAttribute('referrerpolicy')).toBe('no-referrer');
    expect(frame?.getAttribute('title')).toBe('Mermaid 图表');
    const srcdoc = frame?.getAttribute('srcdoc') ?? '';
    expect(srcdoc).toContain('Content-Security-Policy');
    expect(srcdoc).toContain("default-src 'none'");
    expect(srcdoc).toContain('<svg');
    expect(srcdoc).not.toContain('<script');
    expect(srcdoc.toLowerCase()).not.toContain('foreignobject');
    expect(srcdoc).not.toContain('securityLevel');
    expect(srcdoc).toContain('安全开始');
    expect(srcdoc).toContain('安全结束');
    expect(figure.querySelector('.md-mermaid-source')?.hasAttribute('open')).toBe(false);
    // The directive was stripped from the source passed to Mermaid; the
    // original input stays readable in the collapsed source panel.
    expect(figure.querySelector('code')?.textContent).toContain('%%{init:');
    expect(document.querySelectorAll('[id^="md-mermaid-"]').length).toBe(0);
    expect(document.querySelectorAll('[id^="dmd-mermaid-"]').length).toBe(0);
  });
});
