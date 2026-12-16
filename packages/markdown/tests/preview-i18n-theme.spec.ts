import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { mountReader, settle, waitForCondition } from './helpers';

const LINK_SOURCE = [
  '[external](https://example.com/a)',
  '',
  '[internal](/articles/hello)',
  '',
  '[hash](#target)',
  '',
  '[mail](mailto:hi@example.com)',
  '',
  '[danger](javascript:alert(1))',
  '',
  '## Target',
  '',
  '![remote](https://example.com/pic.png)',
  '',
  '![local](/images/pic.png)',
  '',
  '```ts',
  'const value: number = 1;',
  '```',
].join('\n');

afterEach(() => {
  delete (window as unknown as { matchMedia?: unknown }).matchMedia;
});

describe('preview mode isolation', () => {
  it('keeps links navigable in reading mode and inert in preview mode', async () => {
    const normal = mountReader({ source: LINK_SOURCE });
    await settle();
    const normalRoot = normal.element as HTMLElement;
    const normalLinks = Array.from(normalRoot.querySelectorAll<HTMLAnchorElement>('a.md-link'));
    expect(normalRoot.querySelectorAll('a[href]').length).toBe(4);
    const normalExternal = normalLinks.find((a) => a.getAttribute('data-md-inert-link') === null && a.getAttribute('href') === 'https://example.com/a');
    expect(normalExternal?.getAttribute('target')).toBe('_blank');
    expect(normalExternal?.getAttribute('rel')).toBe('noopener noreferrer nofollow');
    normal.unmount();

    const preview = mountReader({ source: LINK_SOURCE, preview: true });
    await settle();
    const root = preview.element as HTMLElement;
    expect(root.getAttribute('data-md-preview')).toBe('true');
    expect(root.querySelectorAll('a[href]').length).toBe(0);
    const inertLinks = Array.from(root.querySelectorAll<HTMLAnchorElement>('a.md-link--inert'));
    expect(inertLinks.length).toBe(4);
    for (const link of inertLinks) {
      expect(link.hasAttribute('href')).toBe(false);
      expect(link.getAttribute('aria-disabled')).toBe('true');
      expect(link.getAttribute('data-md-inert-link')).toMatch(/^(https:\/\/example\.com\/a|\/articles\/hello|#target|mailto:hi@example\.com)$/);
      expect(link.getAttribute('title')).toContain('预览模式不跳转：');
    }
    // Dangerous links never become anchors at all.
    expect(root.textContent).toContain('[danger](javascript:alert(1))');

    // Clicking preview links is cancelled and never changes the URL.
    const beforeHref = window.location.href;
    for (const link of inertLinks) {
      const click = new MouseEvent('click', { bubbles: true, cancelable: true });
      link.dispatchEvent(click);
      expect(click.defaultPrevented).toBe(true);
    }
    await settle();
    expect(window.location.href).toBe(beforeHref);

    // Remote image is blocked without any image element pointing at it.
    expect(root.querySelectorAll('img[src^="http"]').length).toBe(0);
    const blocked = root.querySelector('.md-image-blocked');
    expect(blocked?.textContent).toBe('预览模式不加载外部图片：remote');
    const localImage = root.querySelector<HTMLImageElement>('img.md-image');
    expect(localImage?.getAttribute('src')).toBe('/images/pic.png');

    // Local code still renders and highlights in preview.
    await waitForCondition(
      () => root.querySelector('.md-code')?.getAttribute('data-md-highlighted') === 'true',
    );
  });

  it('reacts to preview prop toggles without re-emitting toc or leaking remote media', async () => {
    const wrapper = mountReader({ source: LINK_SOURCE });
    await settle();
    const tocEmits = wrapper.emitted('toc')!.length;
    expect(wrapper.element.querySelectorAll('a[href]').length).toBe(4);
    expect(wrapper.element.querySelectorAll('img[src^="http"]').length).toBe(1);

    await wrapper.setProps({ preview: true });
    await settle();
    expect(wrapper.element.querySelectorAll('a[href]').length).toBe(0);
    expect(wrapper.element.querySelectorAll('img[src^="http"]').length).toBe(0);
    expect(wrapper.element.querySelector('.md-image-blocked')).not.toBeNull();

    await wrapper.setProps({ preview: false });
    await settle();
    expect(wrapper.element.querySelectorAll('a[href]').length).toBe(4);
    expect(wrapper.element.querySelectorAll('img[src^="http"]').length).toBe(1);
    expect(wrapper.emitted('toc')!.length).toBe(tocEmits);
  });
});

describe('localized interface copy', () => {
  const source = [
    '| A | B |',
    '| - | - |',
    '| 1 | 2 |',
    '',
    '![图片说明](/images/a.png)',
    '',
    '```ts',
    'const a = 1;',
    '```',
    '',
    '```mermaid',
    'flowchart LR',
    'A --> B',
    '```',
  ].join('\n');

  it('renders zh-CN, en and ja copy and falls back to zh-CN for unknown locales', async () => {
    const wrapper = mountReader({ source, locale: 'zh-CN' });
    await settle();
    const root = wrapper.element as HTMLElement;
    expect(root.querySelector('.md-table-scroll')?.getAttribute('aria-label')).toBe('表格');
    expect(root.querySelector('img.md-image')?.getAttribute('aria-label')).toBe('放大图片：图片说明');
    expect(root.querySelector('[data-md-copy]')?.getAttribute('aria-label')).toBe('复制代码');
    expect(root.querySelector('.md-mermaid-source summary')?.textContent).toBe('查看图表源码');
    expect(root.querySelector('.md-mermaid-label')?.textContent).toBe('Mermaid 图表');

    await wrapper.setProps({ locale: 'en' });
    await settle();
    expect(root.querySelector('.md-table-scroll')?.getAttribute('aria-label')).toBe('Table');
    expect(root.querySelector('img.md-image')?.getAttribute('aria-label')).toBe('Zoom image: 图片说明');
    expect(root.querySelector('[data-md-copy]')?.getAttribute('aria-label')).toBe('Copy code');
    expect(root.querySelector('.md-mermaid-source summary')?.textContent).toBe('View diagram source');
    expect(root.querySelector('.md-mermaid-label')?.textContent).toBe('Mermaid diagram');
    expect(root.querySelector('.md-code-lang')?.textContent).toBe('ts');

    await wrapper.setProps({ locale: 'ja' });
    await settle();
    expect(root.querySelector('.md-table-scroll')?.getAttribute('aria-label')).toBe('表');
    expect(root.querySelector('img.md-image')?.getAttribute('aria-label')).toBe('画像を拡大：图片说明');
    expect(root.querySelector('[data-md-copy]')?.getAttribute('aria-label')).toBe('コードをコピー');
    expect(root.querySelector('.md-mermaid-source summary')?.textContent).toBe('図のソースを表示');
    expect(root.querySelector('.md-mermaid-label')?.textContent).toBe('Mermaid 図');

    await wrapper.setProps({ locale: 'fr' as never });
    await settle();
    expect(root.querySelector('[data-md-copy]')?.getAttribute('aria-label')).toBe('复制代码');
    expect(root.getAttribute('data-md-locale')).toBe('zh-CN');
  });

  it('localizes image, table and preview labels', async () => {
    const wrapper = mountReader({
      source: '| A |\n| - |\n| 1 |\n\n[link](https://example.com)\n\n![alt](/a.png)',
      locale: 'en',
      preview: true,
    });
    await settle();
    const root = wrapper.element as HTMLElement;
    expect(root.querySelector('.md-table-scroll')?.getAttribute('aria-label')).toBe('Table');
    expect(root.querySelector('a.md-link--inert')?.getAttribute('title')).toBe(
      'Links do not navigate in preview: https://example.com',
    );
    expect(root.querySelector('img.md-image')?.getAttribute('aria-label')).toBe('Zoom image: alt');
    await wrapper.setProps({ locale: 'ja', preview: true });
    await settle();
    expect(root.querySelector('a.md-link--inert')?.getAttribute('title')).toBe(
      'プレビューではリンクに移動しません：https://example.com',
    );
  });
});

describe('theme handling', () => {
  it('follows the html data-theme attribute and reacts to changes', async () => {
    const wrapper = mountReader({ source: '# 主题\n\n正文' });
    await settle();
    const root = wrapper.element as HTMLElement;
    expect(root.getAttribute('data-md-theme')).toBe('light');

    document.documentElement.setAttribute('data-theme', 'dark');
    await waitForCondition(() => root.getAttribute('data-md-theme') === 'dark');

    document.documentElement.setAttribute('data-theme', 'light');
    await waitForCondition(() => root.getAttribute('data-md-theme') === 'light');
  });

  it('falls back to prefers-color-scheme and follows media changes', async () => {
    let matches = true;
    let changeHandler: (() => void) | null = null;
    const mediaQueryList = {
      get matches() {
        return matches;
      },
      media: '(prefers-color-scheme: dark)',
      addEventListener: (_type: string, handler: () => void) => {
        changeHandler = handler;
      },
      removeEventListener: () => {
        changeHandler = null;
      },
      addListener: () => undefined,
      removeListener: () => undefined,
    };
    Object.defineProperty(window, 'matchMedia', {
      configurable: true,
      value: vi.fn().mockReturnValue(mediaQueryList),
    });

    const wrapper = mountReader({ source: 'body' });
    await settle();
    const root = wrapper.element as HTMLElement;
    expect(root.getAttribute('data-md-theme')).toBe('dark');

    matches = false;
    (changeHandler as unknown as (() => void) | null)?.();
    await waitForCondition(() => root.getAttribute('data-md-theme') === 'light');

    matches = true;
    (changeHandler as unknown as (() => void) | null)?.();
    await waitForCondition(() => root.getAttribute('data-md-theme') === 'dark');
    wrapper.unmount();
    expect(changeHandler).toBeNull();
  });

  it('uses an explicit html data-theme over prefers-color-scheme', async () => {
    Object.defineProperty(window, 'matchMedia', {
      configurable: true,
      value: vi.fn().mockReturnValue({
        matches: true,
        media: '(prefers-color-scheme: dark)',
        addEventListener: () => undefined,
        removeEventListener: () => undefined,
      }),
    });
    document.documentElement.setAttribute('data-theme', 'light');
    const wrapper = mountReader({ source: 'body' });
    await settle();
    expect((wrapper.element as HTMLElement).getAttribute('data-md-theme')).toBe('light');
  });

  it('keeps code token colors at WCAG AA contrast in both themes', () => {
    const css = readFileSync(resolve(process.cwd(), 'src/styles/markdown.css'), 'utf8');
    const lightStart = css.indexOf('.md-reader {');
    const darkStart = css.indexOf('.md-reader[data-md-theme="dark"]');
    expect(lightStart).toBeGreaterThanOrEqual(0);
    expect(darkStart).toBeGreaterThan(lightStart);
    const lightBlock = css.slice(lightStart, darkStart);
    const darkBlock = css.slice(darkStart, css.indexOf('}', darkStart) + 1);

    function readVars(block: string): Record<string, string> {
      const vars: Record<string, string> = {};
      for (const match of block.matchAll(/(--md-[a-z0-9-]+):\s*(#[0-9a-fA-F]{6})\s*;/g)) {
        vars[match[1]!] = match[2]!;
      }
      return vars;
    }
    function luminance(hex: string): number {
      const channel = (offset: number): number => {
        const value = Number.parseInt(hex.slice(offset, offset + 2), 16) / 255;
        return value <= 0.03928 ? value / 12.92 : ((value + 0.055) / 1.055) ** 2.4;
      };
      return 0.2126 * channel(1) + 0.7152 * channel(3) + 0.0722 * channel(5);
    }
    function contrast(foreground: string, background: string): number {
      const a = luminance(foreground);
      const b = luminance(background);
      const lighter = Math.max(a, b);
      const darker = Math.min(a, b);
      return (lighter + 0.05) / (darker + 0.05);
    }

    const tokenNames = [
      '--md-code-text',
      '--md-code-muted',
      '--md-hl-keyword',
      '--md-hl-string',
      '--md-hl-number',
      '--md-hl-comment',
      '--md-hl-title',
      '--md-hl-attr',
      '--md-hl-builtin',
      '--md-hl-literal',
      '--md-hl-meta',
    ];
    for (const [themeName, block] of [
      ['light', lightBlock],
      ['dark', darkBlock],
    ] as const) {
      const vars = readVars(block);
      const background = vars['--md-code-bg'];
      expect(background, `${themeName} code background`).toBeDefined();
      for (const token of tokenNames) {
        const foreground = vars[token];
        expect(foreground, `${themeName} ${token}`).toBeDefined();
        const ratio = contrast(foreground!, background!);
        expect(ratio, `${themeName} ${token} contrast ${ratio.toFixed(2)}`).toBeGreaterThanOrEqual(4.5);
      }
    }
  });
});
