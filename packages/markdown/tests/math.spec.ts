import { describe, expect, it } from 'vitest';
import { MAX_MATH_LENGTH } from '../src/core/math';
import { mountReader, settle, waitForCondition } from './helpers';

describe('LaTeX rendering', () => {
  it('renders inline and block math while leaving currency and code alone', async () => {
    const source = [
      'Inline $a^2 + b^2 = c^2$ and block:',
      '',
      '$$',
      '\\int_0^1 x^2 \\, dx = \\frac{1}{3}',
      '$$',
      '',
      'Currency $5 and $10 stays text.',
      '',
      'Code `$x$` stays code.',
      '',
      'Escaped \\$20 is literal.',
    ].join('\n');

    const wrapper = mountReader({ source });
    const root = wrapper.element as HTMLElement;
    await waitForCondition(() => {
      const figures = root.querySelectorAll('[data-md-math]');
      return (
        figures.length === 2 &&
        Array.from(figures).every((node) => node.getAttribute('data-md-math-state') === 'ready')
      );
    });

    const inline = root.querySelector<HTMLElement>('.md-math--inline');
    const block = root.querySelector<HTMLElement>('.md-math--block');
    expect(inline?.querySelector('.katex')).not.toBeNull();
    expect(inline?.querySelector('.katex-display')).toBeNull();
    expect(block?.querySelector('.katex-display')).not.toBeNull();
    expect(block?.querySelector('.katex')).not.toBeNull();
    expect(block?.querySelector('.md-math-fallback')?.hasAttribute('hidden')).toBe(true);
    expect(inline?.querySelector('.md-math-fallback')?.hasAttribute('hidden')).toBe(true);

    // KaTeX produces MathML as well as HTML for accessibility.
    expect(inline?.querySelector('math')).not.toBeNull();

    const text = root.textContent ?? '';
    expect(text).toContain('Currency $5 and $10 stays text.');
    expect(text).toContain('Code $x$ stays code.');
    expect(text).toContain('Escaped $20 is literal.');
    expect(root.querySelectorAll('[data-md-math]').length).toBe(2);
    expect(root.querySelector('code.language-')).toBeNull();
    expect(root.querySelector('code:not(.md-math-fallback)')?.textContent).toBe('$x$');
  });

  it('falls back to readable source for invalid TeX and trust-disabled commands', async () => {
    const source = [
      'Broken: $\\notarealcommand{x}$',
      '',
      'Link command: $\\href{https://evil.example}{click}$',
      '',
      'Image command: $\\includegraphics{https://evil.example/a.png}$',
      '',
      'Class command: $\\htmlClass{evil}{x}$',
      '',
      '$$',
      '\\badblockcommand{',
      '$$',
    ].join('\n');

    const wrapper = mountReader({ source });
    const root = wrapper.element as HTMLElement;
    await waitForCondition(() => {
      const nodes = root.querySelectorAll('[data-md-math]');
      return (
        nodes.length === 5 &&
        Array.from(nodes).every((node) => node.getAttribute('data-md-math-state') === 'error')
      );
    });

    const maths = Array.from(root.querySelectorAll<HTMLElement>('[data-md-math]'));
    expect(maths.length).toBe(5);
    for (const math of maths) {
      const fallback = math.querySelector<HTMLElement>('.md-math-fallback');
      expect(fallback?.hasAttribute('hidden')).toBe(false);
      expect(fallback?.textContent?.length ?? 0).toBeGreaterThan(0);
      const note = math.querySelector<HTMLElement>('.md-math-note');
      expect(note?.hasAttribute('hidden')).toBe(false);
      expect(note?.textContent).toBe('公式渲染失败，已显示源码');
      const target = math.querySelector<HTMLElement>('.md-math-target');
      expect(target?.hasAttribute('hidden')).toBe(true);
      expect(target?.innerHTML).toBe('');
    }
    expect(maths[0]!.querySelector('.md-math-fallback')?.textContent).toBe('\\notarealcommand{x}');
    expect(maths[4]!.querySelector('.md-math-fallback')?.textContent).toBe('\\badblockcommand{');
    expect(maths[4]!.classList.contains('md-math--block')).toBe(true);

    // \href, \includegraphics and \htmlClass must never emit links/images/classes.
    expect(root.querySelector('a')).toBeNull();
    expect(root.querySelector('img')).toBeNull();
    expect(root.querySelector('.evil')).toBeNull();
    expect(root.textContent).not.toContain('href=');
  });

  it('escapes HTML-looking text inside math and stays safe', async () => {
    const source = [
      '$\\text{<img src=x onerror=alert(1)>}$',
      '',
      '$$',
      '\\text{<script>alert(2)</script>}',
      '$$',
      '',
      '$\\text{<img src=x onerror=window.__xss=3>}$',
    ].join('\n');
    const wrapper = mountReader({ source });
    const root = wrapper.element as HTMLElement;
    await waitForCondition(() => {
      const nodes = root.querySelectorAll('[data-md-math]');
      if (nodes.length !== 3) return false;
      const states = Array.from(nodes).map((n) => n.getAttribute('data-md-math-state'));
      return states.filter((state) => state === 'ready').length === 2 && states.filter((state) => state === 'error').length === 1;
    });
    expect(root.querySelector('img')).toBeNull();
    expect(root.querySelector('script')).toBeNull();
    expect((window as unknown as { __xss?: unknown }).__xss).toBeUndefined();
    expect(root.textContent).toContain('<img src=x onerror=alert(1)>');
    expect(root.textContent).toContain('<script>alert(2)</script>');
    // The underscore payload is not valid KaTeX text and degrades to source.
    const errorMath = root.querySelector('[data-md-math-state="error"]');
    expect(errorMath?.querySelector('.md-math-fallback')?.textContent).toContain('window.__xss=3');
    expect(errorMath?.querySelector('.md-math-note')?.textContent).toBe('公式渲染失败，已显示源码');
  });

  it('leaves oversized inline math as literal text and degrades oversized block math to source', async () => {
    const huge = 'x'.repeat(MAX_MATH_LENGTH + 1);
    const wrapper = mountReader({
      source: `Inline $${huge}$ end\n\n$$\n${huge}\n$$`,
    });
    const root = wrapper.element as HTMLElement;
    await waitForCondition(() => {
      const nodes = root.querySelectorAll('[data-md-math]');
      return nodes.length === 1 && nodes[0]!.getAttribute('data-md-math-state') === 'error';
    });
    const math = root.querySelector<HTMLElement>('[data-md-math]');
    expect(math?.classList.contains('md-math--block')).toBe(true);
    expect(math?.querySelector('.md-math-note')?.textContent).toBe('公式过于复杂，已显示源码');
    expect(math?.querySelector('.md-math-fallback')?.textContent).toBe(huge);
    expect(root.textContent).toContain(`Inline $${huge}$ end`);
  });

  it('localizes math error messages for en and ja', async () => {
    const wrapper = mountReader({ source: '$\\notarealcommand{x}$', locale: 'en' });
    const root = wrapper.element as HTMLElement;
    await waitForCondition(
      () => root.querySelector('[data-md-math]')?.getAttribute('data-md-math-state') === 'error',
    );
    expect(root.querySelector('.md-math-note')?.textContent).toBe(
      'Formula failed to render; showing the source',
    );
    await wrapper.setProps({ locale: 'ja' });
    await waitForCondition(
      () => root.querySelector('[data-md-math]')?.getAttribute('data-md-math-state') === 'error',
    );
    expect(root.querySelector('.md-math-note')?.textContent).toBe(
      '数式の描画に失敗したため、ソースを表示しています',
    );
  });

  it('renders math locally in preview mode without links or external images', async () => {
    const wrapper = mountReader({
      source: 'Inline $e^{i\\pi} + 1 = 0$ and $\\href{https://evil.example}{x}$',
      preview: true,
    });
    const root = wrapper.element as HTMLElement;
    await waitForCondition(() => {
      const nodes = root.querySelectorAll('[data-md-math]');
      return (
        nodes.length === 2 &&
        nodes[0]!.getAttribute('data-md-math-state') === 'ready' &&
        nodes[1]!.getAttribute('data-md-math-state') === 'error'
      );
    });
    expect(root.querySelector('.katex')).not.toBeNull();
    expect(root.querySelector('a[href]')).toBeNull();
    expect(root.querySelector('img')).toBeNull();
    await settle();
  });
});
