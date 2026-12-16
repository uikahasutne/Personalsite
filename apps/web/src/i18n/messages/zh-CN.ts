const zhCN = {
  'meta.title': '个人博客',
  'meta.titleHome': '个人博客 · 慢慢写，认真生活',
  'meta.titleNotFound': '页面未找到 · 个人博客',

  'a11y.skipToContent': '跳到主要内容',
  'a11y.brandHome': '个人博客，返回首页',

  'brand.name': '个人博客',

  'controls.theme.legend': '主题',
  'controls.theme.light': '浅色',
  'controls.theme.dark': '深色',
  'controls.theme.system': '跟随系统',
  'controls.motion.label': '界面动效',
  'controls.motion.hint': '默认跟随系统，可随时手动开关',

  'hero.title': '慢慢写，认真生活。',
  'hero.lead':
    '这里会慢慢收下技术文章、个人项目，也有音乐、游戏、相册和日常的细碎光景。愿意的话，常来看看。',

  'status.heading': '站点状态',
  'status.checkingTitle': '正在确认站点状态…',
  'status.checkingDescription': '正在确认页面与内容服务是否可用。',
  'status.upTitle': '站点运行正常',
  'status.upDescription': '页面与内容服务均可用。',
  'status.downTitle': '站点暂时无法访问',
  'status.downDescription': '服务正在恢复，请稍后再试。',
  'status.errorTitle': '暂时无法确认站点状态',
  'status.errorTimeout': '请求超时，请稍后再试。',
  'status.errorNetwork': '暂时连接不上站点服务，请稍后再试。',
  'status.errorUnexpected': '站点返回了无法识别的响应，请稍后再试。',
  'status.errorHttp': '站点服务暂时异常（HTTP {status}），请稍后再试。',
  'status.retry': '重试',
  'status.refresh': '重新检测',
  'status.retryHint': '若多次重试仍失败，可在技术详情中查看错误信息。',
  'status.details.title': '技术详情',
  'status.details.endpoint': '接口',
  'status.details.endpointValue': 'GET /api/v1/health',
  'status.details.checkedAt': '检测时间',
  'status.details.latency': '响应耗时',
  'status.details.httpStatus': 'HTTP 状态',
  'status.details.serviceStatus': '服务状态',
  'status.details.errorCode': '错误码',
  'status.details.requestId': '请求编号',
  'status.details.message': '返回信息',
  'status.latencyValue': '{ms} 毫秒',

  'footer.rights': '© {year} 个人博客',

  'notFound.eyebrow': '404',
  'notFound.title': '这一页还没有被写下',
  'notFound.description': '你访问的地址不存在，或已经搬走了。',
  'notFound.backHome': '返回首页',
  'notFound.viewStatus': '查看站点状态',
} as const;

export type MessageKey = keyof typeof zhCN;

export default zhCN;
