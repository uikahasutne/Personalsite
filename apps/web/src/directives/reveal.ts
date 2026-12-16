import type { Directive } from 'vue';

interface RevealState {
  observer: IntersectionObserver | null;
}

const states = new WeakMap<HTMLElement, RevealState>();

function motionIsOn(): boolean {
  return document.documentElement.dataset.motion === 'on';
}

// Scroll reveal that never hides content when motion is off or IntersectionObserver is missing.
export const vReveal: Directive<HTMLElement> = {
  mounted(el) {
    if (!motionIsOn() || typeof IntersectionObserver === 'undefined') {
      el.classList.add('is-revealed');
      return;
    }

    el.classList.add('reveal-item');
    const state: RevealState = { observer: null };
    const observer = new IntersectionObserver(
      (entries) => {
        for (const entry of entries) {
          if (entry.isIntersecting) {
            el.classList.add('is-revealed');
            observer.disconnect();
            state.observer = null;
            break;
          }
        }
      },
      { rootMargin: '0px 0px -6% 0px', threshold: 0.05 },
    );
    state.observer = observer;
    states.set(el, state);
    observer.observe(el);
  },
  unmounted(el) {
    const state = states.get(el);
    state?.observer?.disconnect();
    states.delete(el);
  },
};
