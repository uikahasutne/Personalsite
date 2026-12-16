import { afterEach } from 'vitest';

// jsdom has no SVG layout engine. Minimal text-metric polyfills let Mermaid
// render real diagrams in unit tests; real browser geometry is verified by
// tests/browser/verify.mjs against the built demo.
if (typeof SVGElement !== 'undefined') {
  const proto = SVGElement.prototype as unknown as Record<string, unknown>;
  if (typeof proto.getComputedTextLength !== 'function') {
    proto.getComputedTextLength = function getComputedTextLength(this: SVGElement): number {
      return Math.max((this.textContent ?? '').length, 1) * 8;
    };
  }
  if (typeof proto.getBBox !== 'function') {
    proto.getBBox = function getBBox(this: SVGElement) {
      const width = Math.max((this.textContent ?? '').length, 1) * 8;
      return { x: 0, y: 0, width, height: 18 };
    };
  }
  if (typeof proto.getScreenCTM !== 'function') {
    proto.getScreenCTM = function getScreenCTM() {
      return {
        a: 1,
        b: 0,
        c: 0,
        d: 1,
        e: 0,
        f: 0,
        inverse() {
          return this;
        },
        multiply() {
          return this;
        },
      };
    };
  }
  if (typeof proto.createSVGPoint !== 'function') {
    proto.createSVGPoint = function createSVGPoint() {
      return {
        x: 0,
        y: 0,
        matrixTransform() {
          return { x: 0, y: 0 };
        },
      };
    };
  }
}

afterEach(() => {
  document.body.innerHTML = '';
  document.body.removeAttribute('style');
  document.documentElement.removeAttribute('style');
  document.documentElement.removeAttribute('data-theme');
  document.documentElement.removeAttribute('data-motion');
  delete (window as unknown as { __xss?: unknown }).__xss;
});
