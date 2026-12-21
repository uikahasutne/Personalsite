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
    return Array.from(groups, ([name,items]) => ({name, cover:'', color:'#235967', items}));
  }
  return samples.map(book => ({
    ...book, items:rows.filter(p => book.slugs.includes(p.slug)),
  })).filter(book => book.items.length);
}
export const review: Record<string, [string,string]> = {
  'cache-hit-rate': ['为什么只看缓存命中时的耗时会误判整体速度？','未命中的请求仍要回源。把命中耗时和回源耗时按各自的概率加权，才能估算平均耗时。'],
  'slow-query-notes': ['如何验证新索引确实改善了查询？','在相同数据和筛选条件下对比执行计划、实际扫描行数与耗时，同时核对结果集。'],
  'cursor-pagination': ['两条记录的发布时间相同时，该怎样设计游标？','将发布时间和唯一标识一起作为排序键，并在下一页沿用同一组比较条件。'],
  'state-machine-testing': ['怎样替换测试里的固定延时？','等待用户能看到的状态变化，例如提交按钮恢复可用，再核对结果，并为失败分支设置超时。'],
};
export const studyLabels = {new:'未学习',review:'复习中',done:'已掌握'};
export type Study = keyof typeof studyLabels;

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
  links:'知识关联', link:'关联另一篇笔记', add:'添加', remove:'解除关联', local:'手动关联仅存于本机',
  saveError:'此浏览器无法保存关联，请检查存储权限。',
  session:'本轮复习', start:'开始复习',
  localStudy:'学习记录保存在本机', again:'还要复习', done:'已掌握', goBack:'结束复习',
  prompt:'看到这个标题，你还记得主要内容吗？', excerpt:'原文摘要', reveal:'查看答案',
  empty:'本轮复习完成', reread:'重读笔记', missing:'没有摘要，建议打开原文复习。',
};
