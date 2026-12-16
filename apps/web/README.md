# apps/web · 访客端

前台提供首页、文章列表与详情、分类、标签和归档。开发服务通过 /api 连接本地 Spring Boot。

## 技术栈

- Vue 3.5.47、Vue Router 4.6.5、Pinia 3.0.4
- Vite 8.4.4、TypeScript 6.0.3、vue-tsc 3.4.2
- Tailwind CSS 4.3.5（`@tailwindcss/vite`）
- 主题 tokens：`@blog/theme`（`workspace:*`），入口 `@blog/theme/tokens.css`
- ESLint 10 + `eslint-plugin-vue` 10 + `typescript-eslint` 8
- 共享渲染包 @blog/markdown 由工作区根锁管理。

## 目录

```text
apps/web/
  index.html                 首屏前同步解析并写入 data-theme / data-motion，避免主题闪烁
  vite.config.ts             监听 127.0.0.1:5173，代理 /api -> http://127.0.0.1:8080
  src/
    main.ts                  导入 tokens.css 与样式，初始化偏好、注册 v-reveal 指令后挂载
    App.vue                  站点外壳、跳转主内容链接、页头页脚、阅读页降噪背景
    api/http.ts              统一请求层：/api/v1、10s 超时、AbortSignal、ApiError 归一化
    api/articles.ts          CORE 公开接口客户端与响应结构校验
    api/health.ts            /api/v1/health 客户端（保持第一阶段实现）
    components/
      AppHeader.vue          响应式导航：桌面横向导航，移动端独立菜单（Esc/外部点击/路由关闭）
      AppFooter.vue          品牌、真实路由导航与版权
      SiteBackdrop.vue       装饰光斑与纹理（阅读页 is-quiet 降噪）
      ArticleCard.vue        文章卡片（bento / list / related 变体）
      ArticleToc.vue         目录列表、层级缩进与当前标题高亮
      StatePanel.vue         空态/错误/重试面板
      HealthPanel.vue        真实站点状态面板（保持第一阶段实现）
      ThemeSwitcher.vue / MotionToggle.vue / BrandMark.vue / AppIcon.vue / icon-data.ts
    directives/reveal.ts     滚动渐入（仅动效开启时启用；关闭或降级时立即可见）
    i18n/                    中文为类型来源，en / ja 同键预留
    lib/
      articles.ts            列表查询参数解析/序列化、Asia/Shanghai 日期与月份、预计阅读时间
      errors.ts              ApiError -> 界面错误文案
      navigation.ts          主导航项与激活判断
    router/index.ts          6 条 CORE 路由 + 404，懒加载内容页，文档标题与滚动行为
    stores/                  preferences（主题/动效）、health（探活状态）
    styles/main.css          Tailwind 入口、tokens 语义映射、--home-art 接口与各页面样式
    types/markdown.ts        TocItem / MarkdownLocale 契约类型
    views/
      HomeView.vue           全屏插画首屏、签名、滚动提示、不对称 Bento、最新文章、分类/归档入口、站点状态
      ArticlesView.vue       文章列表：搜索、分类/标签/月份筛选、URL 同步、分页、空/错/加载态
      ArticleDetailView.vue  阅读外壳：目录、进度、预计阅读时间、上一篇/下一篇、相关、访问计数、版权
      CategoriesView.vue / TagsView.vue / ArchivesView.vue
      NotFoundView.vue
```

## 路由与查询契约

| 路径 | 页面 | 说明 |
|---|---|---|
| `/` | 首页 | 全屏插画首屏 + 签名 + 滚动提示；最新文章 Bento（page=1&size=5）；真实分类/归档入口；站点状态 |
| `/articles` | 文章列表 | 查询参数 `page`、`q`、`categoryId`、`tagId`、`month`，与 URL 双向同步，可深链 |
| `/articles/:slug` | 文章详情 | 目录、阅读进度、预计阅读时间、上一篇/下一篇、相关文章、访问计数、版权 |
| `/categories` | 分类 | `CountedTerm[]`，每项链接 `/articles?categoryId=:id` |
| `/tags` | 标签 | `CountedTerm[]`，每项链接 `/articles?tagId=:id` |
| `/archives` | 归档 | 按年分组、月份倒序，每月链接 `/articles?month=YYYY-MM` |

- 列表筛选非空条件取交集；`q` 去首尾空格且最多 100 字符；`month` 必须为 `YYYY-MM`；无效的 `categoryId`/`tagId`/`month` 会被忽略而不是发给服务端；`page` 始终从 1 开始，筛选/搜索变更会重置到第 1 页。
- 列表请求始终发送 `page` 与 `size=20`，`q`/`categoryId`/`tagId`/`month` 仅在非空时发送。下一页/上一页、页码与筛选均为真实 `RouterLink` 或历史记录，浏览器前进/后退可恢复状态。
- 详情页在成功加载后调用一次 `POST /api/v1/articles/:slug/views`，用返回的 `viewCount` 更新界面；调用失败不阻断阅读，也不显示错误。切换文章视为新进入，各计一次；草稿/缺失按 404 处理为“文章不存在或尚未发布”。
- 日期与月份展示统一按 `Asia/Shanghai`（与归档口径一致）。列表/归档/分类/标签/文章均只展示服务端已发布数据；首页、分类页、标签页、归档页在无数据时显示空态，不生成指向不存在内容的链接。
- 所有请求同源相对路径 `/api/v1/...`，`credentials: 'omit'`、`cache: 'no-store'`，无外部资源请求。

## 插画与阅读

首页通过 --home-art 加载 packages/art/home-dusk.svg，手机端以 75% 为水平取景点。文章详情懒加载 @blog/markdown 的 MarkdownReader，接收 toc 事件生成目录。正文高亮、公式、图表和图片预览由共享包处理。

## 视觉与交互

- 遵循 DESIGN：日系玻璃拟态克制使用（仅页头、工具栏、目录、状态、版权、空错面板与部分卡片使用半透明表面，其余用纸色与细边框留白）；标题衬线、正文无衬线、代码等宽；断点 `48rem` / `64rem`，正文 1rem，可见辅助文字 ≥ 0.875rem。
- 深浅主题由 `@blog/theme` tokens 驱动，正文/辅助/强调色对比度实测：浅色 14.23 / 6.58 / 6.66，深色 15.49 / 10.19 / 10.36。
- 动效：滚动渐入、光斑漂移、骨架脉冲、滚动提示呼吸、阅读进度过渡均受 `data-motion` 控制；`data-motion="off"` 时所有时长归零、无运行动画、未滚动到的内容也立即可见。默认跟随 `prefers-reduced-motion`，访客显式选择可覆盖并持久化。
- 响应式导航：≥48rem 为桌面横向导航 + 主题/动效控件（标签在 ≥64rem 显示，避免 768px 拥挤）；<48rem 为品牌 + 菜单按钮，菜单内含 5 条路由与主题/动效控件，Esc、外部点击、路由变化都会关闭并恢复焦点。
- 键盘与可访问性：首 Tab 为“跳到主要内容”；每页单一 `h1`；导航当前项 `aria-current`；目录 `aria-label`，当前标题 `aria-current="location"`；阅读进度 `role="progressbar"`；错误/空态 `role="status"`；加载态 `aria-busy`；原生表单控件与 `:focus-visible` 可见焦点环。

## i18n

`src/i18n/messages/zh-CN.ts` 为文案键类型来源；`en.ts` 与 `ja.ts` 通过 `Record<MessageKey, string>` 强制同键。当前界面固定中文（`<html lang="zh-CN">`），未暴露语言切换入口；新增文案均已同步三语。

## 运行与验证

从根目录运行 pnpm --filter @blog/web dev。检查命令与数据库准备见 [根文档](../../README.md) 和 [验收清单](../../docs/PHASE2-CHECKS.md)。
