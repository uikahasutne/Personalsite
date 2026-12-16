import { describe, expect, it } from 'vitest';
import { renderMarkdown } from '../src/core/markdown';
import { createHeadingIdAllocator, slugifyHeading } from '../src/core/anchors';
import { mountReader, settle } from './helpers';

describe('heading anchors', () => {
  it('slugifies Unicode, punctuation and spaces deterministically', () => {
    expect(slugifyHeading('你好，世界！')).toBe('你好世界');
    expect(slugifyHeading('Hello, World!')).toBe('hello-world');
    expect(slugifyHeading('  Multiple   Spaces -- and_underscores  ')).toBe('multiple-spaces-and-underscores');
    expect(slugifyHeading('C++ & Rust: 2026')).toBe('c-rust-2026');
    expect(slugifyHeading('!!!')).toBe('');
  });

  it('dedupes repeated and colliding slugs with stable suffixes', () => {
    const allocate = createHeadingIdAllocator();
    expect(allocate('Intro')).toBe('intro');
    expect(allocate('Intro')).toBe('intro-2');
    expect(allocate('Intro 2')).toBe('intro-2-2');
    expect(allocate('Intro')).toBe('intro-3');
    expect(allocate('!!!')).toBe('section');
    expect(allocate('???')).toBe('section-2');
  });

  it('generates stable unique ids and toc entries from real markdown', () => {
    const source = [
      '# 你好，世界！',
      '',
      '## Hello, World!',
      '',
      '## Hello, World!',
      '',
      '## Hello World 2',
      '',
      '## Use `code` and **bold** [link](https://example.com) &amp; more',
      '',
      '## !!!',
      '',
      '## ???',
      '',
      '## ![icon](https://example.com/icon.png) Icon heading',
      '',
      '### Formula $x^2$',
    ].join('\n');

    const result = renderMarkdown(source, { preview: false, locale: 'zh-CN' });
    expect(result.toc).toEqual([
      { id: '你好世界', text: '你好，世界！', level: 1 },
      { id: 'hello-world', text: 'Hello, World!', level: 2 },
      { id: 'hello-world-2', text: 'Hello, World!', level: 2 },
      { id: 'hello-world-2-2', text: 'Hello World 2', level: 2 },
      { id: 'use-code-and-bold-link-more', text: 'Use code and bold link & more', level: 2 },
      { id: 'section', text: '!!!', level: 2 },
      { id: 'section-2', text: '???', level: 2 },
      { id: 'icon-icon-heading', text: 'icon Icon heading', level: 2 },
      { id: 'formula-x2', text: 'Formula x^2', level: 3 },
    ]);
    const ids = result.toc.map((entry) => entry.id);
    expect(new Set(ids).size).toBe(ids.length);
    expect(result.html).toContain('id="你好世界"');
    expect(result.html).toContain('id="hello-world-2"');
    expect(result.html).toContain('id="section-2"');
  });

  it('emits toc on mount, renders matching heading ids, and emits again on source change', async () => {
    const source = '# 介绍\n\n## 安装\n\n## 安装\n\n### 使用 `pnpm`';
    const wrapper = mountReader({ source });
    await settle();

    const emitted = wrapper.emitted('toc');
    expect(emitted).toBeTruthy();
    expect(emitted!.length).toBe(1);
    const firstToc = emitted![0]![0] as Array<{ id: string; text: string; level: number }>;
    expect(firstToc).toEqual([
      { id: '介绍', text: '介绍', level: 1 },
      { id: '安装', text: '安装', level: 2 },
      { id: '安装-2', text: '安装', level: 2 },
      { id: '使用-pnpm', text: '使用 pnpm', level: 3 },
    ]);

    const root = wrapper.element as HTMLElement;
    const headings = Array.from(root.querySelectorAll('h1,h2,h3,h4,h5,h6'));
    for (const entry of firstToc) {
      const heading = headings.find((node) => node.id === entry.id);
      expect(heading, `heading for ${entry.id}`).not.toBeNull();
      expect(heading?.textContent).toContain(entry.text === '使用 pnpm' ? '使用 pnpm' : entry.text);
      expect(heading?.tagName).toBe(`H${entry.level}`);
    }
    const ids = headings.map((h) => h.id);
    expect(ids).toEqual(['介绍', '安装', '安装-2', '使用-pnpm']);

    // A second mount of the same source yields identical ids (stable anchors).
    const second = mountReader({ source });
    await settle();
    const secondToc = second.emitted('toc')![0]![0];
    expect(secondToc).toEqual(firstToc);

    // Source change recomputes ids and emits a fresh toc.
    await wrapper.setProps({ source: '## New Title\n\n## 新标题\n\n## New Title' });
    await settle();
    const allEmits = wrapper.emitted('toc')!;
    expect(allEmits.length).toBe(2);
    expect(allEmits[1]![0]).toEqual([
      { id: 'new-title', text: 'New Title', level: 2 },
      { id: '新标题', text: '新标题', level: 2 },
      { id: 'new-title-2', text: 'New Title', level: 2 },
    ]);
    const updatedRoot = wrapper.element as HTMLElement;
    expect(updatedRoot.querySelector('#介绍')).toBeNull();
    expect(updatedRoot.querySelector('#new-title-2')?.textContent).toBe('New Title');
  });

  it('does not duplicate toc emits when only locale or preview changes', async () => {
    const source = '# Title\n\n## 小节';
    const wrapper = mountReader({ source });
    await settle();
    expect(wrapper.emitted('toc')!.length).toBe(1);

    await wrapper.setProps({ locale: 'en' });
    await settle();
    await wrapper.setProps({ locale: 'ja', preview: true });
    await settle();
    expect(wrapper.emitted('toc')!.length).toBe(1);
    expect(wrapper.emitted('toc')![0]![0]).toEqual([
      { id: 'title', text: 'Title', level: 1 },
      { id: '小节', text: '小节', level: 2 },
    ]);
  });

  it('emits an empty toc for documents without headings and after clearing source', async () => {
    const wrapper = mountReader({ source: 'plain paragraph only' });
    await settle();
    expect(wrapper.emitted('toc')![0]![0]).toEqual([]);
    await wrapper.setProps({ source: '# Later' });
    await settle();
    expect(wrapper.emitted('toc')!.at(-1)![0]).toEqual([
      { id: 'later', text: 'Later', level: 1 },
    ]);
    await wrapper.setProps({ source: '' });
    await settle();
    expect(wrapper.emitted('toc')!.at(-1)![0]).toEqual([]);
  });
});
