import { afterEach, describe, expect, it, vi } from 'vitest';
import { highlightCode, MAX_HIGHLIGHT_LENGTH, resolveHighlightLanguage } from '../src/core/highlight';
import { mountReader, settle, waitForCondition } from './helpers';

const TS_CODE = [
  "const greeting = '你好';",
  'function add(a: number, b: number): number {',
  '  return a + b; // comment',
  '}',
].join('\n');

const SCRIPT_CODE = 'const payload = "<script>window.__xss=1</script>";\n<img src=x onerror="window.__xss=2">';

const PLAIN_CODE = 'plain text with <b>tags</b>\nsecond line';

function sourceWithBlocks(): string {
  return [
    '```ts',
    TS_CODE,
    '```',
    '',
    '```js',
    SCRIPT_CODE,
    '```',
    '',
    '```',
    PLAIN_CODE,
    '```',
    '',
    '```unknownlang',
    'mystery <tag>',
    '```',
  ].join('\n');
}

function installClipboard(writeText: (text: string) => Promise<void>): void {
  Object.defineProperty(navigator, 'clipboard', {
    configurable: true,
    value: { writeText },
  });
}

const originalExecCommand = document.execCommand;

afterEach(() => {
  vi.restoreAllMocks();
  delete (navigator as unknown as { clipboard?: unknown }).clipboard;
  if (originalExecCommand) {
    document.execCommand = originalExecCommand;
  } else {
    delete (document as unknown as { execCommand?: unknown }).execCommand;
  }
});

describe('code blocks and syntax highlighting', () => {
  it('keeps a fence title as inert metadata without changing the source or language', () => {
    const title = "a'<img src=x>&.ts";
    const wrapper = mountReader({ source: ['```ts title="' + title + '"', TS_CODE, '```'].join('\n') });
    const figure = wrapper.get('figure.md-code');
    expect(figure.attributes('data-filename')).toBe(title);
    expect(figure.attributes('data-lang')).toBe('ts');
    expect(figure.find('img').exists()).toBe(false);
    expect(figure.get('pre code').element.textContent).toBe(TS_CODE);
    wrapper.unmount();
  });

  it('renders fenced code safely, highlights lazily, and keeps original text', async () => {
    const wrapper = mountReader({ source: sourceWithBlocks() });
    const root = wrapper.element as HTMLElement;
    await settle();

    const tsFigure = root.querySelector<HTMLElement>('.md-code[data-lang="ts"]');
    expect(tsFigure).not.toBeNull();
    expect(tsFigure?.querySelector('.md-code-lang')?.textContent).toBe('ts');
    expect(tsFigure?.querySelector('.md-pre')?.getAttribute('tabindex')).toBe('0');

    await waitForCondition(
      () =>
        root.querySelector('.md-code[data-lang="ts"]')?.getAttribute('data-md-highlighted') ===
          'true' &&
        root.querySelector('.md-code[data-lang="js"]')?.getAttribute('data-md-highlighted') ===
          'true',
    );

    const tsCode = root.querySelector<HTMLElement>('.md-code[data-lang="ts"] code[data-md-code-body]');
    expect(tsCode?.innerHTML).toContain('hljs-keyword');
    expect(tsCode?.textContent).toBe(TS_CODE);

    const jsCode = root.querySelector<HTMLElement>('.md-code[data-lang="js"] code[data-md-code-body]');
    expect(jsCode?.textContent).toBe(SCRIPT_CODE);
    expect(root.querySelector('script')).toBeNull();
    expect(root.querySelector('img')).toBeNull();
    expect((window as unknown as { __xss?: unknown }).__xss).toBeUndefined();

    // Unknown language and fence without language stay escaped plain text.
    const unknownFigure = root.querySelector<HTMLElement>('.md-code[data-lang="unknownlang"]');
    expect(unknownFigure?.getAttribute('data-md-highlighted')).toBeNull();
    expect(unknownFigure?.querySelector('code')?.textContent).toBe('mystery <tag>');
    expect(unknownFigure?.querySelector('code')?.innerHTML).toBe('mystery &lt;tag&gt;');

    const plainFigure = root.querySelector<HTMLElement>('.md-code[data-lang=""]');
    expect(plainFigure?.querySelector('.md-code-lang')?.textContent).toBe('纯文本');
    expect(plainFigure?.getAttribute('data-md-highlighted')).toBeNull();
    expect(plainFigure?.querySelector('code')?.textContent).toBe(PLAIN_CODE);
    expect(plainFigure?.querySelector('code')?.innerHTML).toContain('&lt;b&gt;tags&lt;/b&gt;');
  });

  it('copies the exact original source including Unicode and script-looking text', async () => {
    const writeText = vi.fn<(text: string) => Promise<void>>().mockResolvedValue(undefined);
    installClipboard(writeText);
    const wrapper = mountReader({ source: sourceWithBlocks() });
    const root = wrapper.element as HTMLElement;
    await waitForCondition(
      () =>
        root.querySelector('.md-code[data-lang="ts"]')?.getAttribute('data-md-highlighted') ===
          'true' &&
        root.querySelector('.md-code[data-lang="js"]')?.getAttribute('data-md-highlighted') ===
          'true',
    );

    const tsButton = root.querySelector<HTMLButtonElement>('.md-code[data-lang="ts"] [data-md-copy]');
    expect(tsButton).not.toBeNull();
    expect(tsButton?.getAttribute('aria-label')).toBe('复制代码');
    tsButton!.click();
    await waitForCondition(() => writeText.mock.calls.length === 1);
    expect(writeText).toHaveBeenCalledWith(TS_CODE);
    expect(tsButton?.getAttribute('data-md-copy-state')).toBe('copied');
    expect(tsButton?.querySelector('[data-md-copy-label]')?.textContent).toBe('已复制');
    expect(wrapper.find('[role="status"]').text()).toBe('已复制');

    const jsButton = root.querySelector<HTMLButtonElement>('.md-code[data-lang="js"] [data-md-copy]');
    jsButton!.click();
    await waitForCondition(() => writeText.mock.calls.length === 2);
    expect(writeText).toHaveBeenLastCalledWith(SCRIPT_CODE);

    // Label resets back to the localized idle text after the feedback delay.
    await waitForCondition(
      () => tsButton?.querySelector('[data-md-copy-label]')?.textContent === '复制代码',
      5000,
    );
    expect(tsButton?.hasAttribute('data-md-copy-state')).toBe(false);
  });

  it('shows a localized failure state when clipboard access is denied', async () => {
    installClipboard(vi.fn().mockRejectedValue(new Error('denied')));
    document.execCommand = vi.fn().mockReturnValue(false);
    const wrapper = mountReader({ source: '```ts\nconst a = 1;\n```', locale: 'en' });
    const root = wrapper.element as HTMLElement;
    await settle();
    const button = root.querySelector<HTMLButtonElement>('[data-md-copy]');
    expect(button?.getAttribute('aria-label')).toBe('Copy code');
    button!.click();
    await waitForCondition(
      () => button?.getAttribute('data-md-copy-state') === 'failed',
    );
    expect(button?.querySelector('[data-md-copy-label]')?.textContent).toBe('Copy failed');
    expect(wrapper.find('[role="status"]').text()).toBe('Copy failed');

    // The code itself remains visible and selectable after a failed copy.
    expect(root.querySelector('code[data-md-code-body]')?.textContent).toBe('const a = 1;');
  });

  it('falls back to document.execCommand when navigator.clipboard is unavailable', async () => {
    delete (navigator as unknown as { clipboard?: unknown }).clipboard;
    let captured = '';
    let capturedCommand = '';
    document.execCommand = vi.fn((command: string) => {
      capturedCommand = command;
      const textarea = document.querySelector<HTMLTextAreaElement>('textarea[aria-hidden="true"]');
      captured = textarea?.value ?? '';
      return true;
    });
    const wrapper = mountReader({ source: '```ts\nconst fallback = "保留";\n```', locale: 'ja' });
    const root = wrapper.element as HTMLElement;
    await settle();
    const button = root.querySelector<HTMLButtonElement>('[data-md-copy]');
    expect(button?.getAttribute('aria-label')).toBe('コードをコピー');
    button!.click();
    await waitForCondition(
      () => button?.getAttribute('data-md-copy-state') === 'copied',
    );
    expect(capturedCommand).toBe('copy');
    expect(captured).toBe('const fallback = "保留";');
    expect(button?.querySelector('[data-md-copy-label]')?.textContent).toBe('コピーしました');
    expect(document.querySelector('textarea[aria-hidden="true"]')).toBeNull();
  });

  it('skips highlighting for oversized code blocks and maps language aliases', async () => {
    expect(resolveHighlightLanguage('ts')).toBe('typescript');
    expect(resolveHighlightLanguage('js')).toBe('javascript');
    expect(resolveHighlightLanguage('c++')).toBe('cpp');
    expect(resolveHighlightLanguage('html')).toBe('xml');
    expect(resolveHighlightLanguage('plaintext')).toBeNull();
    expect(resolveHighlightLanguage('not-a-language')).toBeNull();
    expect(await highlightCode('x'.repeat(MAX_HIGHLIGHT_LENGTH + 1), 'ts')).toBeNull();

    const huge = 'const big = 1;\n'.repeat(7000);
    const wrapper = mountReader({ source: '```ts\n' + huge + '\n```' });
    const root = wrapper.element as HTMLElement;
    await settle(200);
    const figure = root.querySelector<HTMLElement>('.md-code');
    expect(figure?.getAttribute('data-md-highlighted')).toBeNull();
    expect(figure?.querySelector('code')?.textContent).toBe(huge);
    expect(figure?.querySelector('code')?.innerHTML).not.toContain('hljs-');
  });

  it('renders localized labels in all three locales', async () => {
    const wrapper = mountReader({ source: '```js\nlet x = 1;\n```', locale: 'en' });
    await settle();
    expect(wrapper.element.querySelector('.md-code-lang')?.textContent).toBe('js');
    expect(wrapper.element.querySelector('[data-md-copy]')?.getAttribute('aria-label')).toBe('Copy code');
    await wrapper.setProps({ locale: 'ja' });
    await settle();
    expect(wrapper.element.querySelector('[data-md-copy]')?.getAttribute('aria-label')).toBe(
      'コードをコピー',
    );
    await wrapper.setProps({ locale: 'zh-CN' });
    await settle();
    expect(wrapper.element.querySelector('[data-md-copy]')?.getAttribute('aria-label')).toBe('复制代码');
  });
});
