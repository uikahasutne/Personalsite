import { onUnmounted, watch, type Ref } from 'vue';
import { useRouter } from 'vue-router';

// Keep the old frame while the lazy route mounts and its first image decodes.
function waitForPage() {
  return new Promise<void>((resolve) => {
    const observer = new MutationObserver(check);
    const timeout = window.setTimeout(done, 500);
    function done() {
      observer.disconnect();
      clearTimeout(timeout);
      resolve();
    }
    function check() {
      const main = [...document.querySelectorAll<HTMLElement>('.d > main')]
        .find((node) => node.getClientRects().length);
      if (!main) return;
      observer.disconnect();
      const image = main.querySelector<HTMLImageElement>('img:not([loading="lazy"])');
      if (image) void image.decode().then(done, done);
      else done();
    }
    observer.observe(document.getElementById('app')!, { childList: true, subtree: true });
    check();
  });
}

export function usePageTransition(still: Ref<boolean>) {
  const router = useRouter();
  let active: ViewTransition | undefined;
  const stop = () => active?.skipTransition();
  watch(still, stop);
  const remove = router.beforeResolve((to, from) => {
    stop();
    if (still.value || to.path === from.path || !document.startViewTransition || document.hidden) return;
    return new Promise<void>((proceed) => {
      const transition = document.startViewTransition(async () => {
        // Release the guard after capture. Let the router and Vue flush before looking for the new main.
        proceed();
        await new Promise((resolve) => window.setTimeout(resolve, 0));
        if (active === transition) await waitForPage();
      });
      active = transition;
      // A second navigation or a viewport resize can skip the animation.
      void transition.ready.catch(() => {});
      void transition.finished.then(() => {
        if (active === transition) active = undefined;
      });
    });
  });
  onUnmounted(() => {
    remove();
    stop();
  });
}
