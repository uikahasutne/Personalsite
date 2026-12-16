import { describe, expect, it } from 'vitest';
import { mountReader, settle } from './helpers';

describe('Markdown rendering', () => {
  it('renders CommonMark/GFM structures into real DOM elements', async () => {
    const source = [
      '# 标题',
      '',
      '段落含 **加粗**、*斜体*、~~删除线~~ 与 `行内代码`。',
      '',
      '- 项目一',
      '- 项目二',
      '',
      '1. 第一',
      '2. 第二',
      '',
      '> 引用段落',
      '',
      '| 名称 | 数量 |',
      '| --- | ---: |',
      '| 苹果 | 3 |',
      '| 香蕉 | 5 |',
      '',
      '---',
      '',
      '[普通链接](https://example.com)',
    ].join('\n');

    const wrapper = mountReader({ source });
    const root = wrapper.element as HTMLElement;
    await settle();

    expect(root.querySelector('h1#标题')?.textContent).toBe('标题');
    expect(root.querySelector('p strong')?.textContent).toBe('加粗');
    expect(root.querySelector('p em')?.textContent).toBe('斜体');
    expect(root.querySelector('p s')?.textContent).toBe('删除线');
    expect(root.querySelector('p code')?.textContent).toBe('行内代码');
    expect(root.querySelectorAll('ul li').length).toBe(2);
    expect(root.querySelectorAll('ol li').length).toBe(2);
    expect(root.querySelector('blockquote p')?.textContent).toBe('引用段落');

    const tableRegion = root.querySelector<HTMLElement>('.md-table-scroll');
    expect(tableRegion?.getAttribute('role')).toBe('region');
    expect(tableRegion?.getAttribute('tabindex')).toBe('0');
    expect(tableRegion?.getAttribute('aria-label')).toBe('表格');
    expect(tableRegion?.querySelectorAll('th').length).toBe(2);
    expect(tableRegion?.querySelectorAll('tbody tr').length).toBe(2);
    expect(tableRegion?.querySelector('tbody tr td:last-child')?.textContent).toBe('3');

    expect(root.querySelector('hr')).not.toBeNull();
    expect(root.querySelector('a.md-link')?.textContent).toBe('普通链接');
    expect(root.querySelector('a.md-link')?.getAttribute('href')).toBe('https://example.com');
  });

  it('re-renders cleanly when the source changes', async () => {
    const wrapper = mountReader({
      source: '# 第一版\n\n第一段\n\n```ts\nconst a = 1;\n```',
    });
    const root = wrapper.element as HTMLElement;
    await settle();
    expect(root.querySelector('h1')?.textContent).toBe('第一版');

    await wrapper.setProps({
      source: '# Second\n\nSecond paragraph\n\n```ts\nconst b = 2;\n```',
    });
    await settle();
    expect(root.querySelector('h1')?.textContent).toBe('Second');
    expect(root.textContent).toContain('Second paragraph');
    expect(root.textContent).not.toContain('第一版');
    expect(root.querySelector('code[data-md-code-body]')?.textContent).toBe('const b = 2;');
  });

  it('renders empty and whitespace-only sources without errors', async () => {
    const wrapper = mountReader({ source: '' });
    await settle();
    expect((wrapper.element as HTMLElement).querySelector('.md-content')?.innerHTML).toBe('');
    await wrapper.setProps({ source: '   \n\n  ' });
    await settle();
    expect((wrapper.element as HTMLElement).textContent?.trim()).toBe('');
  });

  it('handles non-string source values defensively at runtime', async () => {
    const wrapper = mountReader({ source: undefined as unknown as string });
    await settle();
    expect((wrapper.element as HTMLElement).querySelector('.md-content')?.innerHTML).toBe('');
  });
});
