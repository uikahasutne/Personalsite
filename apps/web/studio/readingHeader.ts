import { nextTick, onMounted, onUnmounted, ref, watch, type Ref } from 'vue';

/** Follow only the reader's scroll, leaving chapter lists and overlays independent. */
export function useReadingHeader(header: Ref<HTMLElement | undefined>, surface: Ref<HTMLElement | undefined>, route: () => string) {
  const headerHidden = ref(false);
  const headerHeight = ref(0);
  let previous = 0;
  let distance = 0;
  let direction = 0;
  let settlingUntil = 0;
  let observer: ResizeObserver | undefined;
  let disposed = false;
  const reading = () => !!surface.value?.querySelector(':scope > .essay, :scope > .note-page');
  const position = () => surface.value && getComputedStyle(surface.value).overflowY === 'auto'
    ? surface.value.scrollTop : window.scrollY;
  function reveal() {
    headerHidden.value = false;
    distance = 0;
  }
  function measure() {
    headerHeight.value = header.value?.offsetHeight ?? 0;
    previous = position();
    reveal();
  }
  function scroll(event: Event) {
    if (event.target !== document && event.target !== surface.value) return;
    if (!reading()) { reveal(); return; }
    const current = Math.max(0, position());
    const delta = current - previous;
    previous = current;
    if (current <= 48) { reveal(); return; }
    if (performance.now() < settlingUntil || Math.abs(delta) < 1) return;
    if (header.value?.querySelector(':focus-visible, .bridge, nav.open') ||
        document.querySelector('dialog[open]')) { reveal(); return; }
    const next = Math.sign(delta);
    distance = next === direction ? distance + Math.abs(delta) : Math.abs(delta);
    direction = next;
    if (distance < 24) return;
    const hide = next > 0;
    if (headerHidden.value !== hide) {
      headerHidden.value = hide;
      // Expanding the viewport can clamp scrollTop at the bottom of a desktop reader.
      // Ignore that layout adjustment while the header moves.
      settlingUntil = performance.now() + 300;
    }
    distance = 0;
  }
  watch(route, async () => {
    reveal();
    await nextTick();
    if (!disposed) previous = position();
  });
  onMounted(() => {
    measure();
    document.addEventListener('scroll', scroll, { capture: true, passive: true });
    header.value?.addEventListener('focusin', reveal);
    window.addEventListener('resize', measure, { passive: true });
    observer = new ResizeObserver(() => { headerHeight.value = header.value?.offsetHeight ?? 0; });
    if (header.value) observer.observe(header.value);
  });
  onUnmounted(() => {
    disposed = true;
    observer?.disconnect();
    document.removeEventListener('scroll', scroll, true);
    header.value?.removeEventListener('focusin', reveal);
    window.removeEventListener('resize', measure);
  });
  return { headerHidden, headerHeight };
}
