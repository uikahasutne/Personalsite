const zh = {
  name: '学习专注', close: '收起专注面板', open: '打开专注面板', today: '今日学习',
  task: '这次学习什么', placeholder: '例如：JUC 线程池与锁机制', minutes: '专注时长（分钟）',
  start: '开始专注', pause: '暂停', resume: '继续专注', finish: '结束并记录',
  breakStart: '休息 5 分钟', breakEnd: '结束休息', studying: '专注中', paused: '已暂停', resting: '休息中',
  studyDone: '本轮专注已完成，学习记录已保存。休息一下吧。', breakDone: '休息结束，可以开始下一轮学习了。',
  dismiss: '知道了', records: '学习记录', date: '查看日期', export: '导出记录', empty: '这一天还没有学习记录。',
  privacy: '仅保存在当前浏览器，不上传网站。清理浏览器数据前请导出备份。',
  error: '本地记录读写失败，请检查浏览器存储权限后重试。未能保存时请保留此页面。',
  conflict: '另一页面已启动专注，请继续当前计时。', retry: '重试', validation: '请填写学习内容，并输入 1–180 的整数分钟。',
  complete: '已完成', stopped: '提前结束', rounds: '次记录', duration: '用时', history: '历史日期',
  saving: '正在保存…', loading: '正在读取学习记录…', exportError: '导出失败，请重试。',
};
// Locale entry points are kept here alongside the Chinese interface.
export const focusMessages = {
  zh,
  en: { ...zh, name: 'Study focus', start: 'Start focus', pause: 'Pause', resume: 'Resume', finish: 'Finish and save', records: 'Study log', today: 'Today' },
  ja: { ...zh, name: '学習に集中', start: '集中を開始', pause: '一時停止', resume: '再開', finish: '終了して記録', records: '学習記録', today: '今日の学習' },
};
