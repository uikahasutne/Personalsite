import { flushPromises, mount, type VueWrapper } from '@vue/test-utils';
import { nextTick } from 'vue';
import { afterEach } from 'vitest';
import MarkdownReader from '../src/components/MarkdownReader.vue';
import type { MarkdownReaderProps } from '../src/types';

const mountedWrappers: VueWrapper[] = [];

afterEach(() => {
  while (mountedWrappers.length > 0) {
    mountedWrappers.pop()?.unmount();
  }
});

export function mountReader(props: MarkdownReaderProps, attachToBody = true): VueWrapper {
  const wrapper = mount(MarkdownReader, {
    props,
    attachTo: attachToBody ? document.body : undefined,
  });
  mountedWrappers.push(wrapper);
  return wrapper;
}

export async function settle(ms = 0): Promise<void> {
  await flushPromises();
  await nextTick();
  if (ms > 0) {
    await new Promise((resolve) => setTimeout(resolve, ms));
  }
  await flushPromises();
  await nextTick();
}

export function rootOf(wrapper: VueWrapper): HTMLElement {
  return wrapper.element as HTMLElement;
}

export async function waitForCondition(
  check: () => boolean,
  timeoutMs = 8000,
): Promise<void> {
  const start = Date.now();
  while (!check()) {
    if (Date.now() - start > timeoutMs) {
      throw new Error('Timed out waiting for condition');
    }
    await settle(15);
  }
  await settle();
}
