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
  'chevron-down': [{ kind: 'path', d: 'm6 9 6 6 6-6' }],
  'chevron-left': [{ kind: 'path', d: 'm15 6-6 6 6 6' }],
  'chevron-right': [{ kind: 'path', d: 'm9 6 6 6-6 6' }],
  activity: [{ kind: 'path', d: 'M3.5 12h4l2.3-5.6 4.2 11.2 2.3-5.6h4.2' }],
  'arrow-left': [
    { kind: 'line', x1: 19.5, y1: 12, x2: 4.5, y2: 12 },
    { kind: 'path', d: 'm10.5 6.5-5.5 5.5 5.5 5.5' },
  ],
  'arrow-right': [
    { kind: 'line', x1: 4.5, y1: 12, x2: 19.5, y2: 12 },
    { kind: 'path', d: 'm13.5 6.5 5.5 5.5-5.5 5.5' },
  ],
  menu: [
    { kind: 'line', x1: 4, y1: 7, x2: 20, y2: 7 },
    { kind: 'line', x1: 4, y1: 12, x2: 20, y2: 12 },
    { kind: 'line', x1: 4, y1: 17, x2: 20, y2: 17 },
  ],
  close: [
    { kind: 'line', x1: 6, y1: 6, x2: 18, y2: 18 },
    { kind: 'line', x1: 18, y1: 6, x2: 6, y2: 18 },
  ],
  search: [
    { kind: 'circle', cx: 11, cy: 11, r: 6.5 },
    { kind: 'line', x1: 16, y1: 16, x2: 20.5, y2: 20.5 },
  ],
  eye: [
    { kind: 'path', d: 'M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12Z' },
    { kind: 'circle', cx: 12, cy: 12, r: 3 },
  ],
  calendar: [
    { kind: 'rect', x: 3, y: 5, width: 18, height: 16, rx: 2 },
    { kind: 'line', x1: 3, y1: 10, x2: 21, y2: 10 },
    { kind: 'line', x1: 8, y1: 3, x2: 8, y2: 7 },
    { kind: 'line', x1: 16, y1: 3, x2: 16, y2: 7 },
  ],
  folder: [
    {
      kind: 'path',
      d: 'M3.5 7.5a2 2 0 0 1 2-2h4l2 2h7a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2Z',
    },
  ],
  tag: [
    {
      kind: 'path',
      d: 'M4 4h8.2l7.6 7.6a1.8 1.8 0 0 1 0 2.6l-5.6 5.6a1.8 1.8 0 0 1-2.6 0L4 12.2Z',
    },
    { kind: 'circle', cx: 8, cy: 8, r: 1.4 },
  ],
  archive: [
    { kind: 'rect', x: 3, y: 4, width: 18, height: 5, rx: 1.5 },
    {
      kind: 'path',
      d: 'M5 9v9.5A1.5 1.5 0 0 0 6.5 20h11a1.5 1.5 0 0 0 1.5-1.5V9',
    },
    { kind: 'line', x1: 9.5, y1: 13.5, x2: 14.5, y2: 13.5 },
  ],
  clock: [
    { kind: 'circle', cx: 12, cy: 12, r: 8.5 },
    { kind: 'path', d: 'M12 7.5V12l3 1.8' },
  ],
  'book-open': [
    {
      kind: 'path',
      d: 'M12 6.6C10.5 5.4 8.4 4.8 5.5 4.8H4v13.1h1.5c2.9 0 5 .6 6.5 1.8 1.5-1.2 3.6-1.8 6.5-1.8H20V4.8h-1.5c-2.9 0-5 .6-6.5 1.8Z',
    },
    { kind: 'line', x1: 12, y1: 6.6, x2: 12, y2: 19.7 },
  ],
  list: [
    { kind: 'line', x1: 8, y1: 6, x2: 20, y2: 6 },
    { kind: 'line', x1: 8, y1: 12, x2: 20, y2: 12 },
    { kind: 'line', x1: 8, y1: 18, x2: 20, y2: 18 },
    { kind: 'line', x1: 4, y1: 6, x2: 4.01, y2: 6 },
    { kind: 'line', x1: 4, y1: 12, x2: 4.01, y2: 12 },
    { kind: 'line', x1: 4, y1: 18, x2: 4.01, y2: 18 },
  ],
  megaphone: [
    { kind: 'path', d: 'M4 10.2v3.6l10.5 3.8V6.4L4 10.2Z' },
    { kind: 'path', d: 'M14.5 9a3 3 0 0 1 0 6' },
    { kind: 'path', d: 'M7.2 14.8V18' },
  ],
  'external-link': [
    { kind: 'path', d: 'M14 4h6v6' },
    { kind: 'path', d: 'M20 4 11 13' },
    { kind: 'path', d: 'M18 14v4a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4' },
  ],
} as const satisfies Record<string, readonly IconShape[]>;

export type IconName = keyof typeof iconShapes;
