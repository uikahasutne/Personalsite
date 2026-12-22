import type { Post } from './edition';

// The demo shelf keeps its illustrated covers.
const samples = [
  { name: 'Java 并发', cover: '/desk.png', color: '#285269', slugs: ['juc'] },
  { name: '缓存与性能', cover: '/hill.png', color: '#235967', slugs: ['cache-hit-rate'] },
  { name: '数据库手记', cover: '/train.png', color: '#465f46', slugs: ['slow-query-notes', 'cursor-pagination'] },
  { name: '前端测试', cover: '/desk.png', color: '#835139', slugs: ['state-machine-testing'] },
];
export function groupNotes(rows: Post[], live: boolean) {
  if (live) {
    const groups = new Map<string, Post[]>();
    for (const row of rows) {
      const name = row.notebook || '公开笔记';
      const items = groups.get(name) ?? [];
      items.push(row);
      groups.set(name, items);
    }
    return Array.from(groups, ([name,items]) => ({name, cover:items[0]?.categoryCover || '', color:'#235967', items}));
  }
  return samples.map(book => ({
    ...book, items:rows.filter(p => book.slugs.includes(p.slug)),
  })).filter(book => book.items.length);
}
export const readingThemes = { study:'学习', paper:'纸张', manga:'动漫', library:'图书馆' };
export type NoteTheme = keyof typeof readingThemes;
export function loadNoteTheme(): NoteTheme {
  try {
    const saved = localStorage.getItem('studio.noteTheme');
    if (saved && Object.hasOwn(readingThemes, saved)) return saved as NoteTheme;
  } catch { /* The selector remains available in this session. */ }
  return 'study';
}

export const notebookText = {
  theme:'笔记主题', temporary:'浏览器未能保存，设置只在本页有效。',
};
