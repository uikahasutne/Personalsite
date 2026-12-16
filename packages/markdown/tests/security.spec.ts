import { describe, expect, it } from 'vitest';
import { mountReader } from './helpers';
import {
  isPreviewAllowedImageUrl,
  isSafeImageUrl,
  isSafeLinkUrl,
  getUrlScheme,
} from '../src/core/url';
import { renderMarkdown } from '../src/core/markdown';

function collectHrefs(root: Element): string[] {
  return Array.from(root.querySelectorAll('a[href]')).map((node) => node.getAttribute('href') ?? '');
}

function collectSrcs(root: Element): string[] {
  return Array.from(root.querySelectorAll('img[src]')).map((node) => node.getAttribute('src') ?? '');
}

function hasEventHandlerAttribute(root: Element): string[] {
  const offenders: string[] = [];
  for (const element of Array.from(root.querySelectorAll('*'))) {
    for (const attribute of Array.from(element.attributes)) {
      if (/^on/i.test(attribute.name)) offenders.push(`${element.tagName}:${attribute.name}`);
    }
  }
  return offenders;
}

describe('URL policy helpers', () => {
  it('classifies schemes after stripping control characters and whitespace', () => {
    expect(getUrlScheme('java\tscript:alert(1)')).toBe('javascript');
    expect(getUrlScheme('  JaVaScRiPt:alert(1)')).toBe('javascript');
    expect(getUrlScheme('https://example.com/a')).toBe('https');
    expect(getUrlScheme('#section')).toBeNull();
    expect(getUrlScheme('/articles/hello')).toBeNull();
  });

  it('allows only http(s), mailto, tel and relative links', () => {
    expect(isSafeLinkUrl('https://example.com')).toBe(true);
    expect(isSafeLinkUrl('http://example.com')).toBe(true);
    expect(isSafeLinkUrl('mailto:hi@example.com')).toBe(true);
    expect(isSafeLinkUrl('tel:+8612345')).toBe(true);
    expect(isSafeLinkUrl('/articles/a')).toBe(true);
    expect(isSafeLinkUrl('#heading')).toBe(true);
    expect(isSafeLinkUrl('javascript:alert(1)')).toBe(false);
    expect(isSafeLinkUrl('JaVaScRiPt:alert(1)')).toBe(false);
    expect(isSafeLinkUrl('java\tscript:alert(1)')).toBe(false);
    expect(isSafeLinkUrl('data:text/html,<script>alert(1)</script>')).toBe(false);
    expect(isSafeLinkUrl('vbscript:msgbox(1)')).toBe(false);
    expect(isSafeLinkUrl('file:///etc/passwd')).toBe(false);
    expect(isSafeLinkUrl('blob:https://example.com/uuid')).toBe(false);
    expect(isSafeLinkUrl('')).toBe(false);
  });

  it('allows raster base64 data images and rejects unsafe image URLs', () => {
    expect(isSafeImageUrl('https://example.com/a.png')).toBe(true);
    expect(isSafeImageUrl('/images/a.png')).toBe(true);
    expect(isSafeImageUrl('data:image/png;base64,iVBORw0KGgo=')).toBe(true);
    expect(isSafeImageUrl('data:image/jpeg;base64,/9j/4AAQ')).toBe(true);
    expect(isSafeImageUrl('data:image/svg+xml;base64,PHN2Zz4=')).toBe(false);
    expect(isSafeImageUrl('data:text/html;base64,PHNjcmlwdD4=')).toBe(false);
    expect(isSafeImageUrl('javascript:alert(1)')).toBe(false);
    expect(isSafeImageUrl('vbscript:msgbox(1)')).toBe(false);
    expect(isSafeImageUrl('file:///c:/secret.png')).toBe(false);
    expect(isSafeImageUrl('blob:https://example.com/id')).toBe(false);
  });

  it('blocks remote/protocol-relative images in preview but allows relative and data', () => {
    expect(isPreviewAllowedImageUrl('https://example.com/a.png')).toBe(false);
    expect(isPreviewAllowedImageUrl('http://example.com/a.png')).toBe(false);
    expect(isPreviewAllowedImageUrl('//example.com/a.png')).toBe(false);
    expect(isPreviewAllowedImageUrl('\\\\example.com/a.png')).toBe(false);
    expect(isPreviewAllowedImageUrl('/images/a.png')).toBe(true);
    expect(isPreviewAllowedImageUrl('./a.png')).toBe(true);
    expect(isPreviewAllowedImageUrl('data:image/png;base64,iVBORw0KGgo=')).toBe(true);
    expect(isPreviewAllowedImageUrl('javascript:alert(1)')).toBe(false);
  });
});

describe('MarkdownReader safety', () => {
  it('never renders raw HTML as elements', () => {
    const source = [
      '<script>window.__xss = "script"</script>',
      '',
      '<img src="x" onerror="window.__xss = \'img\'">',
      '',
      '<svg onload="window.__xss = \'svg\'"><circle /></svg>',
      '',
      '<iframe src="https://evil.example/frame"></iframe>',
      '',
      '<style>body{background:url(https://evil.example/x.png)}</style>',
      '',
      '<!-- hidden comment -->',
      '',
      '<a href="javascript:window.__xss=\'anchor\'">click</a>',
    ].join('\n');

    const wrapper = mountReader({ source });
    const root = wrapper.element as HTMLElement;

    expect(root.querySelector('script')).toBeNull();
    expect(root.querySelector('img')).toBeNull();
    expect(root.querySelector('svg')).toBeNull();
    expect(root.querySelector('iframe')).toBeNull();
    expect(root.querySelector('style')).toBeNull();
    expect(hasEventHandlerAttribute(root)).toEqual([]);
    // Raw HTML is text; markdown-it may still auto-link the plain https URL
    // inside that text, which must be a safe external anchor.
    for (const href of collectHrefs(root)) {
      expect(isSafeLinkUrl(href)).toBe(true);
      expect(href).not.toMatch(/^javascript:/i);
    }
    expect(root.querySelector('a')?.textContent).toBe('https://evil.example/frame');
    expect((window as unknown as { __xss?: unknown }).__xss).toBeUndefined();
    expect(root.textContent).toContain('<script>window.__xss = "script"</script>');
    expect(root.textContent).toContain('<img src="x" onerror=');
  });

  it('rejects dangerous protocols in markdown links and images', () => {
    const source = [
      '[js](javascript:alert(1))',
      '',
      '[js2](JaVaScRiPt:alert(2))',
      '',
      '[entity](java&#115;cript:alert(3))',
      '',
      '[colonEntity](javascript&#58;alert(4))',
      '',
      '[hexEntity](&#x6a;avascript:alert(7))',
      '',
      '[vb](vbscript:msgbox(1))',
      '',
      '[file](file:///etc/passwd)',
      '',
      '[dataLink](data:text/html,<script>alert(1)</script>)',
      '',
      '[blob](blob:https://example.com/id)',
      '',
      '![jsImage](javascript:alert(1))',
      '',
      '![svgImage](data:image/svg+xml;base64,PHN2Zy8+)',
      '',
      '![htmlImage](data:text/html;base64,PHNjcmlwdD4=)',
      '',
      '![vbImage](vbscript:msgbox(1))',
      '',
      '[ref][r]',
      '',
      '[r]: javascript:alert(5)',
      '',
      '<javascript:alert(6)>',
    ].join('\n');

    const wrapper = mountReader({ source });
    const root = wrapper.element as HTMLElement;

    for (const href of collectHrefs(root)) {
      expect(isSafeLinkUrl(href)).toBe(true);
    }
    for (const src of collectSrcs(root)) {
      expect(isSafeImageUrl(src)).toBe(true);
    }
    for (const href of collectHrefs(root)) {
      expect(href).not.toMatch(/^(?:javascript|vbscript|file|data|blob):/i);
    }
    expect(root.querySelectorAll('img').length).toBe(0);
    expect(root.textContent).toContain('[js](javascript:alert(1))');
    expect(root.textContent).toContain('javascript:alert(6)');
    expect(hasEventHandlerAttribute(root)).toEqual([]);
  });

  it('escapes attribute injection attempts in titles and alt text', () => {
    const source = [
      '[title](https://example.com/path?q=1 "say \\" onclick=\\"window.__xss=1")',
      '',
      '![alt \\" onerror=\\"window.__xss=2](https://example.com/image.png "img title")',
      '',
      "![single ' onerror='x](https://example.com/b.png)",
    ].join('\n');

    const wrapper = mountReader({ source });
    const root = wrapper.element as HTMLElement;
    expect(hasEventHandlerAttribute(root)).toEqual([]);
    const link = root.querySelector('a[href]');
    expect(link).not.toBeNull();
    expect(link?.getAttribute('href')).toBe('https://example.com/path?q=1');
    expect(link?.getAttribute('target')).toBe('_blank');
    expect(link?.getAttribute('rel')).toBe('noopener noreferrer nofollow');
    expect(link?.getAttribute('title')).toContain('onclick=');
    const image = root.querySelector('img');
    expect(image).not.toBeNull();
    expect(image?.getAttribute('src')).toBe('https://example.com/image.png');
    expect(image?.getAttribute('alt')).toContain('onerror=');
    expect(image?.getAttribute('title')).toBe('img title');
  });

  it('keeps script-looking code inside fences as escaped text and preserves copy source', () => {
    const code = '</code></pre><script>window.__xss = "fence"</script>\n<img src=x onerror="window.__xss=1">';
    const wrapper = mountReader({ source: '```html\n' + code + '\n```' });
    const root = wrapper.element as HTMLElement;
    expect(root.querySelector('script')).toBeNull();
    expect(root.querySelector('img')).toBeNull();
    expect(hasEventHandlerAttribute(root)).toEqual([]);
    expect(root.querySelector('code[data-md-code-body]')?.textContent).toBe(code);
    expect((window as unknown as { __xss?: unknown }).__xss).toBeUndefined();
  });

  it('allows safe external and relative links with safe target/rel attributes', () => {
    const source = [
      '[external](https://example.com/a?b=1#c)',
      '',
      '[protocol-relative](//example.com/b)',
      '',
      '[internal](/articles/hello)',
      '',
      '[fragment](#part)',
      '',
      '[mail](mailto:hi@example.com)',
      '',
      '<https://example.org/auto>',
      '',
      'www.example.com',
    ].join('\n');

    const wrapper = mountReader({ source });
    const root = wrapper.element as HTMLElement;
    const links = Array.from(root.querySelectorAll('a[href]'));
    expect(links.length).toBe(6);

    const external = links.find((a) => a.getAttribute('href') === 'https://example.com/a?b=1#c');
    expect(external?.getAttribute('target')).toBe('_blank');
    expect(external?.getAttribute('rel')).toBe('noopener noreferrer nofollow');

    const protocolRelative = links.find((a) => a.getAttribute('href') === '//example.com/b');
    expect(protocolRelative?.getAttribute('target')).toBe('_blank');

    const internal = links.find((a) => a.getAttribute('href') === '/articles/hello');
    expect(internal?.hasAttribute('target')).toBe(false);
    expect(internal?.hasAttribute('rel')).toBe(false);

    const fragment = links.find((a) => a.getAttribute('href') === '#part');
    expect(fragment?.hasAttribute('target')).toBe(false);

    const mail = links.find((a) => a.getAttribute('href')?.startsWith('mailto:'));
    expect(mail?.hasAttribute('target')).toBe(false);

    const autolink = links.find((a) => a.getAttribute('href') === 'https://example.org/auto');
    expect(autolink?.getAttribute('target')).toBe('_blank');
    expect(autolink?.getAttribute('rel')).toBe('noopener noreferrer nofollow');

    // Fuzzy plain-text URLs are not auto-linked in markdown-it 15 defaults.
    expect(root.textContent).toContain('www.example.com');

    for (const href of collectHrefs(root)) {
      expect(isSafeLinkUrl(href)).toBe(true);
    }
  });

  it('never renders raw HTML on deeply nested or pathological input', () => {
    const deep = '>'.repeat(300) + ' <script>window.__xss = "deep"</script> deep';
    const wrapper = mountReader({ source: deep });
    const root = wrapper.element as HTMLElement;
    expect(root.querySelector('script')).toBeNull();
    expect(hasEventHandlerAttribute(root)).toEqual([]);
    expect((window as unknown as { __xss?: unknown }).__xss).toBeUndefined();

    // Moderate nesting still renders normally.
    const moderate = mountReader({ source: '>'.repeat(20) + ' deep text' });
    expect((moderate.element as HTMLElement).textContent).toContain('deep text');
  });

  it('renderMarkdown pure entry escapes HTML and keeps raw source safe', () => {
    const result = renderMarkdown('<script>alert(1)</script> [x](javascript:alert(1))', {
      preview: false,
      locale: 'zh-CN',
    });
    expect(result.html).not.toContain('<script');
    expect(result.html).not.toContain('href="javascript:');
    expect(result.html).toContain('&lt;script&gt;');
  });
});
