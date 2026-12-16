# 第三阶段接口与任务依赖（待 T06 通过后执行）

沿用 FOUNDATION 和 CORE。所有路径相对 /api/v1。管理接口必须 ADMIN。成功体直接返回，输入拒绝未知字段与越界值。新增迁移依次评审，禁止改 V1、V2。

## T07M 媒体与 T07E 编辑器

POST /admin/media 以 multipart/form-data 传单个 file，201 返回 Media = {id,originalName,mimeType,sizeBytes,width,height,url,createdAt}。GET /admin/media?page=1&size=20&q= 按原名筛选、创建时间和 id 倒序分页。公开 GET /media/{key} 仅返回规范化图片，url 固定为 /api/v1/media/{key}，key 为小写 32 位随机十六进制串。上传即持链接可访问，界面明确提示。DELETE /admin/media/{id} 成功 204，文章（含草稿）或配置引用时 409 MEDIA_IN_USE。资源不存在 404 MEDIA_NOT_FOUND。非法图片 400 INVALID_IMAGE，超限 413 FILE_TOO_LARGE。初期 PNG、JPEG，至多 8 MiB、每边 8192 像素、总像素 2000 万。其他媒体类型在对应模块扩展。

文章沿用 CORE。自动保存只写有效草稿，已发布文章必须显式提交更改。编辑中防止旧响应覆盖新输入和跨文章误写。Markdown 导入导出使用 UTF-8，正文不裁剪，验证换行、缩进、空行及特殊字符。共享渲染使用 preview。管理端统一 apiRequest 支持 FormData 与 DELETE。

## T07S 配置与 T07W 访客端

GET /settings 和 GET /admin/settings 返回相同公开对象。PUT /admin/settings 提交完整对象，成功返回 revision 加一后的对象。以事务比较 revision，过期返回 409 SETTINGS_CONFLICT。禁止任何凭据和可执行代码。初始 revision 为 0。导入导出为同结构 JSON，导入先校验预览，明确确认后以当前 revision 保存。

```json
{
  "revision": 0, "name": "个人博客", "logo": "", "avatar": "",
  "signature": "愿每一次到站，都有故事可写。", "backgrounds": {},
  "accent": "#9381C9", "font": "system", "opacity": 80, "blur": 16,
  "motion": true, "particles": true,
  "navigation": ["home","articles","categories","tags","archives"],
  "modules": ["latest","categories","archives"],
  "socials": [], "footer": "", "player": {"enabled":true,"volume":50},
  "seo": {"title":"","description":""}, "announcement": ""
}
```

name 去空白后 1–40，signature 和 footer 各 ≤200，announcement ≤500，SEO 标题 ≤100、描述 ≤300。logo、avatar 与背景值仅空串或存在的本地媒体 url。backgrounds 键限导航可选值及 articleDetail。accent 为 #RRGGBB，font 为 system/serif/sans，opacity 40–100、blur 0–32、volume 0–100 均整数。导航和模块按数组顺序渲染，去掉即隐藏，不允许重复，导航必须含 home。导航可选值为示例加 moments、music、games、albums、projects、about、links、guestbook，模块可额外选 moments、collections。预留模块和播放器随对应路由实现启用，禁止死链或自动播放。socials 至多 10 个 {label,url}，标签 1–40，绝对 https URL ≤500，无用户信息。普通文本禁止解释为 HTML。前台加载和后续导航重读设置，失败保留最近有效值或现有设计，尊重系统减少动效与手动偏好。

## 调度

首批 T07M（server）、T07E（管理编辑）、T07W（访客）、T07A（管理媒体和配置）。Coordinator 预先合入后台共享依赖、HTTP 支持和媒体客户端。T07M 通过后串行 T07S（server 配置 V4，含媒体引用保护），再接分类标签管理与文章删除 T07C。T07I 最终复查导入导出、权限、文件、主题内容更新与持久化，备份恢复脚本和演练纳入 T11。
