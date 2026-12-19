import type { Post } from './edition';

// Preview-only grouping. API notes have no notebook metadata yet.
const samples = [
  { name: '缓存与性能', cover: '/hill.png', color: '#235967', slugs: ['cache-hit-rate'] },
  { name: '数据库手记', cover: '/train.png', color: '#465f46', slugs: ['slow-query-notes', 'cursor-pagination'] },
  { name: '前端测试', cover: '/desk.png', color: '#835139', slugs: ['state-machine-testing'] },
];
export function groupNotes(rows: Post[], live: boolean) {
  if (live) return rows.length ? [{name:'公开笔记', cover:'', color:'#235967', items:rows}] : [];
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
