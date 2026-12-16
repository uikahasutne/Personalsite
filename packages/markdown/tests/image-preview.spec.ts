import { describe, expect, it } from 'vitest';
import { mountReader, settle } from './helpers';

const TINY_PNG =
  'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==';

const SOURCE = [
  '![风景图](/images/landscape.png "标题")',
  '',
  `![数据图](${TINY_PNG})`,
  '',
  '![远程图](https://example.com/remote.png)',
  '',
  '[带图链接 ![链接图](/images/in-link.png)](https://example.com/target)',
  '',
  '![](/images/no-alt.png)',
].join('\n');

function getLightbox(): HTMLElement | null {
  return document.querySelector<HTMLElement>('[data-md-lightbox]');
}

function closeButton(): HTMLButtonElement | null {
  return document.querySelector<HTMLButtonElement>('.md-lightbox-close');
}

describe('image zoom lightbox', () => {
  it('opens on click, exposes dialog semantics, and closes with Escape restoring focus', async () => {
    const wrapper = mountReader({ source: SOURCE });
    const root = wrapper.element as HTMLElement;
    await settle();

    const images = Array.from(root.querySelectorAll<HTMLImageElement>('img.md-image'));
    expect(images.length).toBe(5);
    for (const image of images) {
      expect(image.getAttribute('role')).toBe('button');
      expect(image.getAttribute('tabindex')).toBe('0');
      expect(image.getAttribute('aria-haspopup')).toBe('dialog');
      expect(image.hasAttribute('data-md-zoom')).toBe(true);
    }
    expect(images[0]?.getAttribute('aria-label')).toBe('放大图片：风景图');
    expect(images[0]?.getAttribute('title')).toBe('标题');
    expect(images[0]?.getAttribute('referrerpolicy')).toBe('no-referrer');
    expect(images[0]?.getAttribute('loading')).toBe('lazy');
    expect(images[4]?.getAttribute('aria-label')).toBe('放大图片');

    images[0]!.click();
    await settle();
    const overlay = getLightbox();
    expect(overlay).not.toBeNull();
    expect(overlay?.querySelector('[role="dialog"]')?.getAttribute('aria-modal')).toBe('true');
    expect(overlay?.querySelector('[role="dialog"]')?.getAttribute('aria-label')).toBe('图片预览');
    const large = overlay?.querySelector<HTMLImageElement>('[data-md-lightbox-image]');
    expect(large?.getAttribute('src')).toBe('/images/landscape.png');
    expect(large?.getAttribute('alt')).toBe('风景图');
    expect(large?.getAttribute('title')).toBe('标题');
    expect(overlay?.querySelector('.md-lightbox-caption')?.textContent).toBe('风景图');
    expect(document.activeElement).toBe(closeButton());
    expect(document.documentElement.style.overflow).toBe('hidden');
    expect(document.body.style.overflow).toBe('hidden');

    // Tab is trapped inside the dialog while open.
    const tabEvent = new KeyboardEvent('keydown', { key: 'Tab', bubbles: true, cancelable: true });
    closeButton()!.dispatchEvent(tabEvent);
    expect(tabEvent.defaultPrevented).toBe(true);
    expect(document.activeElement).toBe(closeButton());

    document.dispatchEvent(
      new KeyboardEvent('keydown', { key: 'Escape', bubbles: true, cancelable: true }),
    );
    await settle();
    expect(getLightbox()).toBeNull();
    expect(document.activeElement).toBe(images[0]);
    expect(document.documentElement.style.overflow).toBe('');
    expect(document.body.style.overflow).toBe('');
  });

  it('opens from the keyboard with Enter or Space and shows the clicked image', async () => {
    const wrapper = mountReader({ source: SOURCE });
    const root = wrapper.element as HTMLElement;
    await settle();
    const images = Array.from(root.querySelectorAll<HTMLImageElement>('img.md-image'));
    const second = images[1]!;

    second.focus();
    const enter = new KeyboardEvent('keydown', {
      key: 'Enter',
      bubbles: true,
      cancelable: true,
    });
    second.dispatchEvent(enter);
    await settle();
    expect(enter.defaultPrevented).toBe(true);
    expect(getLightbox()?.querySelector<HTMLImageElement>('[data-md-lightbox-image]')?.getAttribute('src')).toBe(
      TINY_PNG,
    );

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    await settle();
    expect(getLightbox()).toBeNull();

    second.focus();
    const space = new KeyboardEvent('keydown', {
      key: ' ',
      bubbles: true,
      cancelable: true,
    });
    second.dispatchEvent(space);
    await settle();
    expect(space.defaultPrevented).toBe(true);
    expect(getLightbox()).not.toBeNull();
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    await settle();
    expect(getLightbox()).toBeNull();
  });

  it('closes via the close button and via backdrop click, but not via panel clicks', async () => {
    const wrapper = mountReader({ source: SOURCE });
    const root = wrapper.element as HTMLElement;
    await settle();
    const image = root.querySelector<HTMLImageElement>('img.md-image')!;

    image.click();
    await settle();
    expect(getLightbox()).not.toBeNull();
    const dialog = document.querySelector<HTMLElement>('.md-lightbox-dialog')!;
    dialog.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true }));
    await settle();
    expect(getLightbox()).not.toBeNull();

    closeButton()!.click();
    await settle();
    expect(getLightbox()).toBeNull();
    expect(document.activeElement).toBe(image);

    image.click();
    await settle();
    const overlay = getLightbox()!;
    overlay.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true }));
    await settle();
    expect(getLightbox()).toBeNull();
    expect(document.activeElement).toBe(image);
  });

  it('prevents link navigation when clicking an image nested inside a link', async () => {
    const wrapper = mountReader({ source: SOURCE });
    const root = wrapper.element as HTMLElement;
    await settle();
    const linkedImage = Array.from(root.querySelectorAll<HTMLImageElement>('img.md-image')).find(
      (img) => img.getAttribute('alt') === '链接图',
    );
    expect(linkedImage).not.toBeUndefined();
    const click = new MouseEvent('click', { bubbles: true, cancelable: true });
    linkedImage!.dispatchEvent(click);
    await settle();
    expect(click.defaultPrevented).toBe(true);
    expect(getLightbox()?.querySelector<HTMLImageElement>('[data-md-lightbox-image]')?.getAttribute('src')).toBe(
      '/images/in-link.png',
    );
    expect(window.location.pathname).not.toContain('example.com');
  });

  it('blocks remote images in preview while still allowing local and data images to zoom', async () => {
    const wrapper = mountReader({ source: SOURCE, preview: true });
    const root = wrapper.element as HTMLElement;
    await settle();

    const images = Array.from(root.querySelectorAll<HTMLImageElement>('img'));
    expect(images.length).toBe(4);
    for (const image of images) {
      expect(image.getAttribute('src') ?? '').not.toMatch(/^https?:|^\/\//);
    }
    const blocked = root.querySelector<HTMLElement>('.md-image-blocked');
    expect(blocked).not.toBeNull();
    expect(blocked?.getAttribute('role')).toBe('img');
    expect(blocked?.getAttribute('aria-label')).toBe('预览模式不加载外部图片：远程图');
    expect(blocked?.textContent).toBe('预览模式不加载外部图片：远程图');
    expect(blocked?.hasAttribute('src')).toBe(false);

    // Local image still opens the lightbox in preview.
    images[0]!.click();
    await settle();
    expect(getLightbox()).not.toBeNull();
    expect(getLightbox()?.querySelector<HTMLImageElement>('[data-md-lightbox-image]')?.getAttribute('src')).toBe(
      '/images/landscape.png',
    );
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    await settle();
    expect(getLightbox()).toBeNull();
  });

  it('uses localized labels and updates while the lightbox stays open', async () => {
    const wrapper = mountReader({ source: '![风景图](/images/a.png)', locale: 'en' });
    const root = wrapper.element as HTMLElement;
    await settle();
    const image = root.querySelector<HTMLImageElement>('img.md-image')!;
    expect(image.getAttribute('aria-label')).toBe('Zoom image: 风景图');
    image.click();
    await settle();
    expect(document.querySelector('[role="dialog"]')?.getAttribute('aria-label')).toBe(
      'Image preview',
    );
    expect(closeButton()?.getAttribute('aria-label')).toBe('Close image preview');

    await wrapper.setProps({ locale: 'ja' });
    await settle();
    expect(document.querySelector('[role="dialog"]')?.getAttribute('aria-label')).toBe(
      '画像プレビュー',
    );
    expect(closeButton()?.getAttribute('aria-label')).toBe('画像プレビューを閉じる');
    expect(getLightbox()).not.toBeNull();
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    await settle();
    await wrapper.setProps({ locale: 'zh-CN' });
    await settle();
    expect(
      (wrapper.element as HTMLElement).querySelector<HTMLImageElement>('img.md-image')?.getAttribute('aria-label'),
    ).toBe('放大图片：风景图');
  });

  it('closes and cleans up when the source changes or the component unmounts', async () => {
    const wrapper = mountReader({ source: '![旧图](/images/old.png)' });
    const root = wrapper.element as HTMLElement;
    await settle();
    root.querySelector<HTMLImageElement>('img.md-image')!.click();
    await settle();
    expect(getLightbox()).not.toBeNull();

    await wrapper.setProps({ source: '![新图](/images/new.png)' });
    await settle();
    expect(getLightbox()).toBeNull();
    expect(document.body.style.overflow).toBe('');

    root.querySelector<HTMLImageElement>('img.md-image')!.click();
    await settle();
    expect(getLightbox()).not.toBeNull();
    wrapper.unmount();
    await settle();
    expect(getLightbox()).toBeNull();
    expect(document.body.style.overflow).toBe('');
    expect(document.documentElement.style.overflow).toBe('');
  });
});
