export type IconShape =
  | { kind: 'path'; d: string }
  | { kind: 'circle'; cx: number; cy: number; r: number }
  | { kind: 'line'; x1: number; y1: number; x2: number; y2: number }
  | { kind: 'rect'; x: number; y: number; width: number; height: number; rx: number };

export const iconShapes = {
  sun: [
    { kind: 'circle', cx: 12, cy: 12, r: 4 },
    { kind: 'line', x1: 12, y1: 2.5, x2: 12, y2: 5 },
    { kind: 'line', x1: 12, y1: 19, x2: 12, y2: 21.5 },
    { kind: 'line', x1: 2.5, y1: 12, x2: 5, y2: 12 },
    { kind: 'line', x1: 19, y1: 12, x2: 21.5, y2: 12 },
    { kind: 'line', x1: 5.3, y1: 5.3, x2: 7.1, y2: 7.1 },
    { kind: 'line', x1: 16.9, y1: 16.9, x2: 18.7, y2: 18.7 },
    { kind: 'line', x1: 18.7, y1: 5.3, x2: 16.9, y2: 7.1 },
    { kind: 'line', x1: 7.1, y1: 16.9, x2: 5.3, y2: 18.7 },
  ],
  moon: [{ kind: 'path', d: 'M20.4 14.1A8.6 8.6 0 1 1 9.9 3.6a6.8 6.8 0 0 0 10.5 10.5Z' }],
  system: [
    { kind: 'rect', x: 3, y: 4.5, width: 18, height: 12, rx: 2 },
    { kind: 'line', x1: 8.5, y1: 20.5, x2: 15.5, y2: 20.5 },
    { kind: 'line', x1: 12, y1: 16.5, x2: 12, y2: 20.5 },
  ],
  sparkles: [
    { kind: 'path', d: 'M11 3.5 12.6 8 17 9.6 12.6 11.2 11 15.7 9.4 11.2 5 9.6 9.4 8Z' },
    { kind: 'path', d: 'M18 14.2 18.8 16.4 21 17.2 18.8 18 18 20.2 17.2 18 15 17.2 17.2 16.4Z' },
    { kind: 'path', d: 'M5 16.8v2.4M3.8 18h2.4' },
  ],
  activity: [{ kind: 'path', d: 'M3.5 12h4l2.3-5.6 4.2 11.2 2.3-5.6h4.2' }],
  server: [
    { kind: 'rect', x: 3.5, y: 4.5, width: 17, height: 6, rx: 2 },
    { kind: 'rect', x: 3.5, y: 13.5, width: 17, height: 6, rx: 2 },
    { kind: 'path', d: 'M7 7.5h.01M7 16.5h.01' },
    { kind: 'line', x1: 10.5, y1: 7.5, x2: 16.5, y2: 7.5 },
    { kind: 'line', x1: 10.5, y1: 16.5, x2: 16.5, y2: 16.5 },
  ],
  refresh: [
    { kind: 'path', d: 'M20 11.5a8 8 0 0 0-14.3-3.6L4.5 9.6' },
    { kind: 'path', d: 'M4.5 4.8v4.8h4.8' },
    { kind: 'path', d: 'M4 12.5a8 8 0 0 0 14.3 3.6l1.2-1.7' },
    { kind: 'path', d: 'M19.5 19.2v-4.8h-4.8' },
  ],
  'check-circle': [
    { kind: 'circle', cx: 12, cy: 12, r: 8.5 },
    { kind: 'path', d: 'm8.2 12.3 2.6 2.6 5-5.4' },
  ],
  'alert-circle': [
    { kind: 'circle', cx: 12, cy: 12, r: 8.5 },
    { kind: 'path', d: 'M12 7.6v5M12 16.4h.01' },
  ],
  'arrow-down': [
    { kind: 'line', x1: 12, y1: 4.5, x2: 12, y2: 19 },
    { kind: 'path', d: 'm6.5 13.5 5.5 5.5 5.5-5.5' },
  ],
  'arrow-left': [
    { kind: 'line', x1: 19.5, y1: 12, x2: 4.5, y2: 12 },
    { kind: 'path', d: 'm10.5 6.5-5.5 5.5 5.5 5.5' },
  ],
  info: [
    { kind: 'circle', cx: 12, cy: 12, r: 8.5 },
    { kind: 'path', d: 'M12 11v4.8M12 7.8h.01' },
  ],
} as const satisfies Record<string, readonly IconShape[]>;

export type IconName = keyof typeof iconShapes;
