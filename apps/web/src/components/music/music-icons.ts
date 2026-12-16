export type MusicIconName =
  | 'play'
  | 'pause'
  | 'prev'
  | 'next'
  | 'volume-2'
  | 'volume-x'
  | 'music'
  | 'refresh'
  | 'alert-circle'
  | 'external-link'
  | 'chevron-left'
  | 'chevron-right';

// Module-local stroke icons for the music player, kept under components/music/
// so the shared icon registry (outside this module's ownership) stays untouched.
export const musicIconShapes: Record<MusicIconName, string[]> = {
  play: ['M8 5.5v13l11-6.5Z'],
  pause: ['M8.5 5.5v13', 'M15.5 5.5v13'],
  prev: ['M6.5 5.5v13', 'M18 5.5v13L9 12Z'],
  next: ['M17.5 5.5v13', 'M6 5.5v13L15 12Z'],
  'volume-2': [
    'M4 9.5h3.5L12 5.5v13l-4.5-4H4Z',
    'M15.5 9a4.2 4.2 0 0 1 0 6',
    'M18 6.5a7.8 7.8 0 0 1 0 11',
  ],
  'volume-x': ['M4 9.5h3.5L12 5.5v13l-4.5-4H4Z', 'm16 9.5 5 5', 'm21 9.5-5 5'],
  music: [
    'M9 18V5.5l10-2V16',
    'M9 18a2.8 2.8 0 1 1-5.6 0 2.8 2.8 0 0 1 5.6 0Z',
    'M19 16a2.8 2.8 0 1 1-5.6 0 2.8 2.8 0 0 1 5.6 0Z',
  ],
  refresh: [
    'M20 11.5a8 8 0 0 0-14.3-3.6L4.5 9.6',
    'M4.5 4.8v4.8h4.8',
    'M4 12.5a8 8 0 0 0 14.3 3.6l1.2-1.7',
    'M19.5 19.2v-4.8h-4.8',
  ],
  'alert-circle': ['M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17Z', 'M12 7.6v5', 'M12 16.4h.01'],
  'external-link': [
    'M13.5 4.5h6v6',
    'M19.5 4.5 11 13',
    'M18 13.5v4a2 2 0 0 1-2 2H6.5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4',
  ],
  'chevron-left': ['m15 6-6 6 6 6'],
  'chevron-right': ['m9 6 6 6-6 6'],
};
