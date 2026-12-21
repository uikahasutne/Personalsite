const ADMIN_DEV_PORT = '5174'
const WEB_DEV_PORT = '5173'
const ADMIN_PREVIEW_PORT = '4174'
const WEB_PREVIEW_PORT = '4173'

/**
 * 管理端与访客端按 FOUNDATION 分别运行在 5174 / 5173（preview 为 4174 / 4173）。
 * 生成访客端文章详情地址；同源部署（未带端口）时保持当前来源不变。
 */
export function publicArticleUrl(slug: string, contentType: string): string {
  const url = new URL(window.location.href)
  if (url.port === ADMIN_DEV_PORT) url.port = WEB_DEV_PORT
  else if (url.port === ADMIN_PREVIEW_PORT) url.port = WEB_PREVIEW_PORT
  const note = contentType === 'NOTE'
  url.pathname = note ? '/d/notes' : '/d/articles'
  url.search = new URLSearchParams({ [note ? 'note' : 'post']: slug }).toString()
  url.hash = ''
  return url.toString()
}
