# T05W 交付报告 · 访客端 CORE 路由、首页与阅读外壳

## 任务与执行环境

- 任务 ID：`task_961909d2ddea`（dispatch `ctx_3175366ab15a`，Orca 会话 `orca_session_id:6ad22cc8-489f-421a-91f0-d4be6f64b694`）
- 模型：DeepSeek harness 声明模型 `deepseek-v4-flash`；未使用子代理
- 工作区：`A:\Personalsite`，仅修改 `apps/web/` 与系统临时验证目录
- 约束执行：未改 `package.json`、根/局部锁、`vite.config.ts`、`tsconfig.json`、`eslint.config.js`、`index.html`、`@blog/theme`、`server/`、`apps/admin/`；未执行 Git 命令；未启动/停止/重启现有 5173、5174、8080 服务进程
- 联调前置事实：8080 仍为第一阶段后端，`/api/v1/articles`、`/api/v1/articles/{slug}`、`/api/v1/categories`、`/api/v1/tags`、`/api/v1/archives` 实际返回 404；本文不声称已完成真实文章接口联调
- 可见限制：本模型无图像输入，无法目视截图；已用程序化几何、对比度、溢出、行为断言验证，截图留 Coordinator/人工视觉复核

## 实现摘要

1. **CORE 路由与真实 API 客户端**
   - 路由：`/`、`/articles`、`/articles/:slug`、`/categories`、`/tags`、`/archives`，内容页懒加载，404 兜底；文档标题、滚动行为、`aria-current`。
   - `src/api/http.ts`：统一 `/api/v1` 请求层，10s 超时、`AbortSignal`、`credentials:'omit'`、`cache:'no-store'`、JSON 解析、CORE 错误体 `{code,message,requestId}` 归一化为 `ApiError`（timeout/network/http/unexpected/aborted）。
   - `src/api/articles.ts`：`listArticles`、`getArticle`、`recordArticleView`、`listCategories`、`listTags`、`listArchives`，逐字段校验响应结构（分页、Detail、CountedTerm、Archives、views），非法响应报 `unexpected` 而非渲染脏数据。
2. **响应式导航与站点外壳**
   - `AppHeader`：桌面横向 5 项导航（首页/文章/分类/标签/归档）+ 主题/动效控件；`<48rem` 为菜单按钮 + 独立面板（路由 + 控件），支持 Esc、外部点击、路由变化关闭，Esc 关闭后焦点回菜单按钮；首页顶部透明覆盖、滚动后转玻璃栏；详情页高亮“文章”。
   - `AppFooter` 品牌、真实路由导航、版权；`SiteBackdrop` 在阅读页 `is-quiet` 降噪；`v-reveal` 滚动渐入指令（动效关闭或降级时立即可见）。
3. **首页**
   - 全屏首屏：`100vw × 100svh`，`--home-art`（`none`）+ 紫暮底色层，左侧签名区实测 1440×900 下 x≈198–630px（13.8%–43.8%，落在插画 10–46% 低细节区），左侧深色遮罩、滚动提示、页头透明覆盖；移动端 `<48rem` 背景 `75% center` 取右侧主体 + 自下而上遮罩。
   - 不对称 Bento 最新文章：12 列桌面网格（首篇 7×2 大卡、次两篇各 5 列、第 4/5 篇各 6 列；不同文章数有降级布局），平板 2 列、移动单列；展示真实标题/摘要/分类/标签/日期/阅读数。
   - 真实分类与归档入口：`GET /categories`（按文章数排序取前 5）与 `GET /archives`（最近 4 个月），链接 `/articles?categoryId=…`、`/articles?month=YYYY-MM`；各自独立加载/空态/错误重试；另保留 `#status` 真实健康检查（`GET /api/v1/health`）。
   - 尚无动态/收藏接口：不渲染动态/收藏区块、不造假数据、不放死链。
4. **文章列表（`/articles`）**
   - 搜索（`q` 去首尾空格、≤100 字、提交/Enter、清空按钮）、分类/标签/月份下拉、生效筛选芯片（可单个移除/全部清除，未知 id 明确显示 `分类 #id` 等并保留为选项）。
   - URL 双向同步与深链：`page/q/categoryId/tagId/month`，无效值过滤，筛选/搜索变更重置 `page=1`，前进/后退恢复；分页基于服务端 `{items,page,size,total}`，默认 `size=20`，页码窗口含省略号、`aria-current`、禁用态、越界页专门空态与“回到第一页”。
   - 加载骨架、无筛选空态、筛选无结果空态、错误重试、筛选项加载失败提示与重试互不阻塞。
5. **分类 / 标签 / 归档**
   - `/categories`、`/tags`：真实 `CountedTerm[]` 卡片（名称/文章数/链接到筛选列表），加载/空/错误重试。
   - `/archives`：按年（降序）分组、月份倒序，每月文章数并链接 `/articles?month=YYYY-MM`；加载/空/错误重试。
6. **阅读详情外壳（`/articles/:slug`）**
   - 头部：分类、标题、发布日期、更新日期（与发布不同上海日期时显示）、预计阅读时间（由原始 Markdown 估算，非渲染）、访问量、标签、摘要。
   - 目录：`ArticleToc`（桌面右侧吸顶 `aside`，移动端 `<details>` 折叠），由 `toc` 事件驱动，层级缩进、锚点、当前标题高亮（滚动 spy）。
   - 阅读进度：顶部 `role="progressbar"`，随正文滚动更新；无动效时无过渡。
   - 访问统计：详情加载成功后 `POST /articles/:slug/views` **仅一次**，成功用返回 `viewCount` 更新，失败静默不阻断；每次重新进入各计一次。
   - 上一篇（较旧）/下一篇（较新）真实链接、相关文章（≤4，复用卡片）、版权声明（当前年份 + 品牌）、返回列表；缺失/草稿（404）专门“文章不存在或尚未发布”面板，其它错误可重试。
   - 正文由独立 `ArticleBody.vue` 承载（见下）。

## 契约变化与接口边界

- **未改动任何后端/CORE 契约、数据库、依赖或根锁**；前端按 `docs/CORE.md` 消费公开接口，不使用管理接口。
- **新增前端内部契约（供 Coordinator 接线）**
  1. `apps/web/src/styles/main.css` `:root`：`--home-art`（默认 `none`，接入时设 `url("/art/home-dusk.svg")`）、`--home-art-position`（桌面 `center center`，`<48rem` 自动 `75% center`）、`--home-hero-base`、`--home-hero-fallback`。首屏背景为 `var(--home-art), var(--home-hero-fallback)` 两层；已用临时 `url(data:...)` 验证变量可被覆盖生效。
  2. `apps/web/src/components/ArticleBody.vue`：与 CORE `@blog/markdown` `MarkdownReader` 同名 props（`source: string`、`locale?: 'zh-CN'|'en'|'ja'`、`preview?: boolean`）与 `toc` 事件（`{id,text,level}[]`，类型在 `src/types/markdown.ts`）。**临时边界**：当前只用 `{{ source }}` 渲染在 `<pre>` 中（纯文本、不解析 Markdown/HTML），正文顶部显示“临时纯文本 / 临时渲染边界”提示并带 `data-boundary="temporary-plaintext"`；`toc` 发空数组；未重复实现 Markdown。Coordinator 接入 T05R 时可替换其内部实现或直接以 `MarkdownReader` 替换该组件，并删除临时提示与 `article.body.temp*` 文案键。
- 未引入假数据：所有列表/统计/详情内容均来自 API 响应；首页无动态/收藏入口（尚无接口）。

## 修改文件

新增（16）：
- `apps/web/src/api/http.ts`
- `apps/web/src/api/articles.ts`
- `apps/web/src/lib/articles.ts`
- `apps/web/src/lib/errors.ts`
- `apps/web/src/lib/navigation.ts`
- `apps/web/src/directives/reveal.ts`
- `apps/web/src/types/markdown.ts`
- `apps/web/src/components/ArticleBody.vue`
- `apps/web/src/components/ArticleCard.vue`
- `apps/web/src/components/ArticleToc.vue`
- `apps/web/src/components/StatePanel.vue`
- `apps/web/src/views/ArticlesView.vue`
- `apps/web/src/views/ArticleDetailView.vue`
- `apps/web/src/views/CategoriesView.vue`
- `apps/web/src/views/TagsView.vue`
- `apps/web/src/views/ArchivesView.vue`

修改（16）：
- `apps/web/src/App.vue`
- `apps/web/src/main.ts`
- `apps/web/src/router/index.ts`
- `apps/web/src/components/AppHeader.vue`
- `apps/web/src/components/AppFooter.vue`
- `apps/web/src/components/SiteBackdrop.vue`
- `apps/web/src/components/icon-data.ts`
- `apps/web/src/views/HomeView.vue`
- `apps/web/src/views/NotFoundView.vue`
- `apps/web/src/styles/main.css`
- `apps/web/src/i18n/index.ts`
- `apps/web/src/i18n/messages/zh-CN.ts`
- `apps/web/src/i18n/messages/en.ts`
- `apps/web/src/i18n/messages/ja.ts`
- `apps/web/README.md`
- `apps/web/HANDOFF.md`

未改动：`package.json`、锁文件、`vite.config.ts`、`tsconfig.json`、`eslint.config.js`、`index.html`、`api/health.ts`、`HealthPanel.vue`、`stores/*`、`ThemeSwitcher.vue`、`MotionToggle.vue`、`BrandMark.vue`、`packages/theme`、`server/`、`apps/admin/`、根配置。

## 实际执行命令与结果

在 `A:\Personalsite` 执行（环境限制：Windows 沙箱为工作区授权写权限失败 Win32 5，以下命令以完全访问权限运行；未改权限本身）：

| 命令 | 退出码 | 结果 |
|---|---|---|
| `pnpm --filter @blog/web lint` | 0 | ESLint 0 error / 0 warning |
| `pnpm --filter @blog/web typecheck` | 0 | `vue-tsc --noEmit` 通过 |
| `pnpm --filter @blog/web build` | 0 | 89 modules；`index.html` 2.16 kB；CSS 65.41 kB（gzip 11.28 kB）；入口 JS 170.92 kB（gzip 59.63 kB）；内容页按路由拆分为 5 个 chunk；构建约 397ms |
| `node C:\Users\lenovo\AppData\Local\Temp\t05w-tools\verify.mjs` | 0 | **189/189** 项检查通过；0 未捕获页面异常；0 非预期控制台错误；0 外部请求；退出前全部用例通过 |
| 只读探测 `http://127.0.0.1:5173/api/v1/{articles,categories,tags,archives}` | — | 均 404（8080 第一阶段）；`/api/v1/health` → 200 UP |

最终构建后再次执行 lint/typecheck/build 均退出 0。验证脚本与临时工具仅位于系统临时目录，未入仓。

## 验证证据

- 证据目录：`C:\Users\lenovo\AppData\Local\Temp\t05w-evidence\`
  - 报告：`verify-report.json`（189 项断言、运行时错误、外部请求、契约桩说明）、`verify.log`
  - 截图（18 张 + 冒烟 1 张）：
    - 真实环境（8080 第一阶段）：`home-error-real-1440.png`（真实 health UP；CORE 接口 404 显示真实错误与重试）
    - 首页：`home-1440-light.png`、`home-1440-dark.png`、`home-768-light.png`、`home-390-light.png`、`home-390-dark.png`、`home-390-menu-open.png`
    - 列表：`articles-1440-filters.png`、`articles-1440-dark.png`、`articles-390-light.png`
    - 分类/标签/归档：`categories-1440.png`、`tags-1440.png`、`archives-1440.png`
    - 详情：`detail-1440-light.png`、`detail-1440-dark.png`、`detail-390-light.png`、`detail-1440-toc-contract-stub.png`（TOC 契约事件桩状态）
    - 404：`not-found-1440.png`
- 测试脚本：`C:\Users\lenovo\AppData\Local\Temp\t05w-tools\verify.mjs`（临时目录，未入仓）
- **契约桩标注**：所有 CORE 数据断言（文章、分类、标签、归档、详情、views、TOC 事件）均由 Playwright 路由拦截临时注入符合 CORE 结构的契约桩；`/api/v1/health` 从不拦截，经现有 5173 代理命中真实 8080。TOC 滚动高亮/锚点测试另通过调用 `ArticleBody` 的 `@toc` 父监听并注入临时标题节点完成，属测试桩，不代表 T05R MarkdownReader 实际输出。应用代码内无任何 fixture。
- 关键验证结果：
  - 真实环境：首页 `1440×900` 首屏实占 `1440×900`（顶部覆盖页头），签名区 198–630px，滚动提示居中可见；`--home-art` 默认 `none`、底色层生效、可被 `url(...)` 覆盖；5 项导航与 `aria-current` 正确；`/api/v1/health` 真实 8080 显示“站点运行正常”；三个 CORE 模块 404 时显示 3 个错误面板与“重试”，无假文章、无动态/收藏入口、无死链；真实 `/articles/demo-real` 404 显示“文章不存在或尚未发布”。
  - 首页（契约桩）：5 张 Bento 卡片，首篇 636×463、次篇 448×222、末行两卡各 542px，无重叠；分类/归档链接与文章 slug 正确；分类芯片跳转筛选列表、标题跳转详情；加载骨架、全部失败 + 重试恢复、空态均验证。
  - 导航：桌面 5 项路由与激活状态（详情页高亮“文章”）；移动端菜单开启/关闭、`aria-expanded`、控件在菜单内可用、Esc 关闭并回焦、外部点击关闭、点击链接导航并关闭；360/390/768/1024/1440 无横向溢出、页头不重叠、可见辅助文字最小 14px。
  - 列表：45 篇桩数据分 3 页；分页/URL/前进后退/筛选从第 2 页重置到第 1 页；中文搜索“数据”命中 9 篇；内联清空、芯片移除、全部清除；组合筛选请求参数与芯片；空结果与清除恢复；`page=99` 越界页与回到第一页；四参数深链回填；无效 `month`/`categoryId` 被忽略；`q` 截断 100；未知 `categoryId=999` 显式芯片/选项；`2026-12-16T17:30Z` 显示为上海 `12月17日`；列表失败 + 筛选项重试；空站态、加载骨架。
  - 分类/标签/归档：真实计数与链接、归档按 2026/2025 年分组与月份倒序、点击分类/月份深链筛选；空态与错误重试。
  - 详情：文档标题/h1/发布与更新日期/预计阅读/访问量（101→102）；views POST 每次进入恰好一次（含重入、pager 切换），失败 views POST 不阻断且保持原值；`ArticleBody` 临时边界提示可见，Markdown（含 `<script>` 与 `<img onerror>` 字面量）仅纯文本显示，`window.__xss` 未定义、无注入 script/img；相关 4 篇、上一篇/下一篇方向正确、版权、加载/404/错误重试；滚动进度 0→100；TOC 契约事件桩渲染 2/3/4 级目录、滚动高亮“小标题二”、锚点点击更新 hash；390 宽度移动目录可见、桌面 aside 隐藏、背景 quiet；详情 1440/390 无溢出。
  - 主题/动效：默认跟随浅色系统 + 动效开；深色持久化与 tokens 切换；跟随系统实时响应 `prefers-color-scheme`；关闭动效后时长 0ms、运行动画 0、未滚动内容全部可见、无骨架动画且持久化；`prefers-reduced-motion: reduce` 默认关闭动效且无动画；404 仅真实内部链接。
  - 键盘/对比度：首 Tab 跳转链接并聚焦 main；搜索 Enter 提交、原生 select 可用、焦点环 3px；对比度浅色正文/辅助/强调 14.23/6.58/6.66、深色 15.49/10.19/10.36、首屏标题对底色 16.34。
  - 运行卫生：0 pageerror、0 非预期 console error、0 外部请求。

## 风险与未完成项

1. **真实 T04 联调未完成（未验证）**：8080 仍为第一阶段，CORE 接口返回 404；列表/搜索/ngram/真实分页/详情关联/访问计数/草稿不可见等仅通过契约桩验证。需 Coordinator 切换 T04 后端后，用真实数据复跑首页、列表、详情、访问计数与错误/断连场景；届时 404 文案与 `ARTICLE_NOT_FOUND` 行为、`q` 搜索语义、`related` 顺序以真实接口为准。
2. **T05R MarkdownReader 未接入**：正文为明确标注的临时纯文本边界，目录真实标题、代码高亮/复制、LaTeX、Mermaid、图片放大等均未实现；TOC 真实输出待替换后复验（当前目录外壳与 `@toc` 接线用契约桩验证通过）。
3. **T05I 首页插画未接入**：`--home-art` 当前为 `none`，首屏仅显示紫暮底色渐变；截图未包含插画。Coordinator 接入 `url(...)` 后需复核构图、左侧签名区与移动端 `75% center` 取景及遮罩对比度；若插画亮部影响透明页头导航/控件可读性，请调整遮罩或控件底色。
4. **动态/收藏入口缺失（按任务约定）**：PRD 首页动态/收藏尚无接口，未放置假数据或死链；待 T08/T09 接口可用后再补入口。
5. **视觉需人工复核**：本模型无图像输入，未目视截图；布局、溢出、字号、对比度、交互已程序化验证，整体观感请 Coordinator 查看临时目录截图。
6. **真实环境 404 表现**：详情任意 404 均显示“文章不存在或尚未发布”；第一阶段 8080 对未知接口返回 404，与真实草稿/缺失 404 表现相同，接入 T04 后语义一致。
7. **语言切换**：当前界面固定 `zh-CN`，en/ja 仅同步维护文案并通过类型检查，未暴露切换入口（沿用 T02W 现状）。
8. **预计阅读时间**：前端启发式估算（CJK 字符 + 拉丁词，约 300 单位/分钟，最少 1 分钟），未与后端/其他端统一口径；若产品要求一致请 Coordinator 定口径。
9. **Windows 沙箱**：当前会话 shell 的 workspace 授权失败（Win32 5），命令以提升的完全访问权限执行；未修改工作区权限本身，未影响交付文件。

## 后续建议

1. Coordinator 先审查/暂存 `apps/web/` 上述文件，查看 `t05w-evidence` 截图完成视觉复核。
2. 接入 T05R：把 `ArticleBody.vue` 内部替换为 `@blog/markdown` `MarkdownReader`（保留 `source/locale/preview` 与 `toc`）或直接替换组件引用，删除临时边界提示及 `article.body.temp*` 文案键；随后复验目录滚动高亮、锚点与真实 Markdown 安全渲染。
3. 接入 T05I：在 `styles/main.css` `:root` 设置 `--home-art: url("/art/home-dusk.svg")`（同源），复核桌面/移动取景与对比度；无需改模板。
4. T04 后端切换后：在真实 8080 上复跑本报告的 CORE 场景（管理端建草稿→公开不可见→发布→首页/搜索/筛选/归档/详情/访问计数→撤回不可见），并把临时契约桩替换为真实联调证据。
5. 根锁与依赖由 Coordinator 统一处理；本任务未新增依赖。

---

# T02W 交付报告 · 访客端入口与站点状态（历史，已由 T05W 扩展）

- 任务 ID：`task_1048dc60b948`（dispatch `ctx_ce26c7763004`，T02W 后续调整）
- 工作区：`A:\Personalsite`，仅修改 `apps/web/`
- 可见模型设置：Orca `dsh` worker，DeepSeek harness 声明模型 `deepseek-v4-flash`；未切换模型，未使用子代理
- 约束执行：未改依赖、锁文件、Git；根工作区已安装，使用 `pnpm --filter @blog/web`；复用已运行的 5173 开发服务器；未占用或改动 8080 后端端口（T03 后端仍在运行且健康）
- 未执行：`pnpm install`、Git 提交/暂存、部署、修改 MySQL80、修改范围外文件

## 本次改动摘要

1. **首页精简为面向读者的内容**
   - 首屏只保留居左的短签名「慢慢写，认真生活。」与自然简介：「这里会慢慢收下技术文章、个人项目，也有音乐、游戏、相册和日常的细碎光景。愿意的话，常来看看。」，上方仅一个装饰性星形标记，无工程术语、无 CTA 按钮、无进度提示。
   - 删除整个开发进度区（原 `#current` 的「当前阶段 / 现在能做什么 / 已开放功能列表 / 栏目规划 / 待开放标签 / 死链说明」），并删除指向 `#current` 的锚点与相关 `current.*` 文案。
   - 删除页首「站点入口 · 搭建中」眉题、页首主按钮/次按钮/偏好提示、页头品牌副标题「站点入口」。
   - 未增加任何文章、项目、栏目入口或 T05 内容，无虚构数据。
2. **低调的站点状态**
   - `HealthPanel` 改为紧凑的玻璃状态条：状态图标 + 面向读者的状态标题/一句说明（「站点运行正常 / 页面与内容服务均可用。」）；正常时为轻量文字按钮「重新检测」，失败时显示主按钮「重试」与短提示。
   - 接口地址 `GET /api/v1/health`、HTTP 状态、服务状态、错误码、返回信息、请求编号、检测时间、响应耗时全部移入默认折叠的原生 `<details>`「技术详情」，首屏与折叠状态不出现接口/HTTP/UP 等技术词。
   - 保留真实 `GET /api/v1/health` 请求、8 秒超时、请求序号防过期、`role="status"` 实时播报、失败重试与各类失败文案（503、网络失败、异常响应体、其它 HTTP 状态、超时），并保留 `X-Request-Id` 响应头回退。
   - 技术详情使用原生 `<summary>`：键盘 Tab 可达、Enter 展开、空格收起，焦点环可见，展开时箭头旋转。
3. **简洁页脚**
   - 页脚只保留品牌标识 + 「个人博客」和版权行「© 2026 个人博客」，删除「本地开发阶段 · 仅展示真实可用的功能」与重复的偏好保存说明。
4. **清理失效文案、样式与图标**
   - 三语（`zh-CN` / `en` / `ja`）文案目录同步重写，删除所有已移除区块的键与未使用的 `meta.description`；`en` / `ja` 仍以 `Record<MessageKey, string>` 强制与中文同键。
   - `styles/main.css` 删除未使用的 `.eyebrow`、`.hero-actions`、`.hero-hint`、`.section-*`、`.card-*`、`.badge*`、`.feature-*`、`.chip`、`.upcoming-note`、`.endpoint-chip`、`.health-*` 等规则，新增 `.status-*` / `.detail-grid` / `.btn-quiet`；构建 CSS 由 28.13 kB 降至 23.98 kB。
   - `icon-data.ts` 删除未使用的 `server` / `info` / `arrow-down`，新增 `chevron-down`。
   - `index.html` meta description 改为「个人博客：记录技术、生活与所爱。」；README 与文档同步更新。
5. **保持项**
   - 主题（浅色 / 深色 / 跟随系统，`localStorage` 持久化、系统变化跟随、跨标签页同步）、动效开关（默认跟随 `prefers-reduced-motion`，显式选择覆盖并持久化、`data-motion="off"` 停止动效）、跳过主内容链接、焦点环、响应式断点 `48rem` / `64rem`、404 页面（内部链接 `/` 与 `/#status`）全部保留。

## 修改文件

- `apps/web/src/views/HomeView.vue`
- `apps/web/src/components/HealthPanel.vue`
- `apps/web/src/components/AppHeader.vue`
- `apps/web/src/components/AppFooter.vue`
- `apps/web/src/components/icon-data.ts`
- `apps/web/src/i18n/messages/zh-CN.ts`
- `apps/web/src/i18n/messages/en.ts`
- `apps/web/src/i18n/messages/ja.ts`
- `apps/web/src/styles/main.css`
- `apps/web/index.html`
- `apps/web/README.md`
- `apps/web/HANDOFF.md`

未改动：`package.json`、`pnpm-lock.yaml`、`pnpm-workspace.yaml`、`@blog/theme`、后端、后台、根配置。`git status` 中 `apps/admin` 的改动属于其他 Worker，本任务未触碰。

## 接口、契约与迁移变化

- 无接口变更、无数据库迁移、无依赖变化、无环境变量变化。
- 继续消费 `GET /api/v1/health`：`200 {status:"UP"}`、`503 {code,message,requestId}`、异常响应体、Web 代理 502、网络失败与 8 秒超时；`localStorage` 键仍为 `personalsite:theme` / `personalsite:motion`。
- 路由不变：`/` 与 `/:pathMatch(.*)*`；首页锚点仅保留 `#main-content`（跳过链接）与 `#status`（状态区块，404 页「查看站点状态」指向 `/#status`）。

## 实际执行命令与结果

在仓库根 `A:\Personalsite` 执行（使用根已安装工作区，未写锁、未安装）：

| 命令 | 退出码 | 结果 |
|---|---|---|
| `pnpm --filter @blog/web lint` | 0 | ESLint 0 error / 0 warning |
| `pnpm --filter @blog/web typecheck` | 0 | `vue-tsc --noEmit` 通过 |
| `pnpm --filter @blog/web build` | 0 | `dist/index.html` 2.16 kB，CSS 23.98 kB，JS 120.17 kB（gzip 46.05 kB），构建 248ms |
| 无头 Chrome 验证脚本（临时目录 `verify-v2.mjs`） | 0 | 95/95 项检查通过；0 未捕获页面异常；0 外部请求 |

最终构建后再次执行 lint/typecheck/build 均退出 0。验证脚本仅位于系统临时目录，未入仓。

## 验证证据

- 验证报告：`C:\Users\lenovo\AppData\Local\Temp\t02w-evidence-v2\verify-report.json`（95 项断言与详情）
- 截图目录：`C:\Users\lenovo\AppData\Local\Temp\t02w-evidence-v2\`
  - 手机 390×844：`390-light.png`、`390-dark.png`、`390-light-details-open.png`、`390-failure.png`、`390-failure-details-open.png`
  - 平板 768×1024：`768-light.png`、`768-failure.png`
  - 桌面 1440×900：`1440-light.png`、`1440-light-details-open.png`、`1440-dark.png`、`1440-dark-reduced.png`、`1440-404.png`、`keyboard-details-focus.png`
  - 中间宽度：`1024-light.png`
- 关键验证结果：
  - **真实后端联调**：经现有 5173 代理请求 T03 运行中后端，`200 {status:"UP"}`；展开技术详情后显示的「请求编号」与实际响应头 `X-Request-Id`（UUID）一致。
  - **文案与去重**：可见文本不含「搭建 / 接口 / API / 健康检查 / 探活 / 当前阶段 / 现在能做什么 / 栏目规划 / 待开放 / 已开放 / 本地开发 / 偏好 / 站点入口」等词；「慢慢写，认真生活。」「站点运行正常」「页面与内容服务均可用。」「重新检测」「技术详情」「©」各出现 1 次；页脚仅「个人博客 © 2026 个人博客」；`#current` 元素与 `a[href="#current"]` 均为 0；首页链接仅 `#main-content` 与 `/`。
  - **折叠技术详情**：默认 `details.open === false`，折叠时可见文本不含 `GET /api/v1/health`、`HTTP 状态`、`请求编号`；点击或键盘展开后显示接口、服务状态 UP、HTTP 200、检测时间、响应耗时与请求编号；再次点击/空格可收起。
  - **错误与重试**（浏览器请求拦截模拟，不占用 8080）：503 显示「站点暂时无法访问 / 服务正在恢复，请稍后再试。」+「重试」+ 短提示，详情含 503 / `SERVICE_UNAVAILABLE` / 返回信息 / 请求编号；点击重试切回 200 后恢复「站点运行正常」、详情重新默认折叠；另验证网络中断、异常 200（`INVALID_RESPONSE`）、HTTP 500（`INTERNAL_ERROR`）、8 秒超时及超时后重试恢复。
  - **响应式**：360 / 390 / 768 / 1024 / 1440 无横向溢出，页眉元素全部在视口内；各宽度站点状态均在首屏可见（390 状态区 top≈358，768 top≈379，1440 top≈415）；`scrollHeight` 在 390/768/1440 分别等于视口高度 844/1024/900（1024×768 为 772px，仅多 4px）；正文 16px，最小可见辅助文字 14px。
  - **主题与动效**：深色/浅色/跟随系统、重载持久化、系统深浅实时变化、`--paper` 切换为 `#181428`；动效关闭后 `--motion-fast: 0ms` 且无运行中动画，重载保持，重新开启恢复光斑动画；系统 `prefers-reduced-motion: reduce` 默认 `data-motion="off"` 且无动画，显式开启后恢复并持久化。
  - **键盘**：首 Tab 为可见的「跳到主要内容」，Enter 后焦点到 `main`；Tab 依次到品牌链接、主题单选组（方向键切换且焦点环 3px）、动效开关（空格切换）、「重新检测」、「技术详情」摘要（焦点环 3px，Enter 展开、空格收起）。
  - **404**：标题「页面未找到 · 个人博客」，卡片链接仅 `/` 与 `/#status`，点击「查看站点状态」回到首页并滚动到状态区，点击「返回首页」正常。

## 风险与未完成项

1. **视觉验收需 Coordinator 复核**：本模型不支持图像输入，截图已全部生成但未由本 Worker 人眼查看；布局、溢出、字号、状态首屏可见性、重复文案已程序化验证，整体观感仍需实际查看截图或浏览器确认。
2. **失败状态为请求拦截验证**：UP 走真实 5173 代理 + 运行中的 T03 后端；503/500/网络中断/异常体/超时由 Playwright 路由拦截模拟，未停止或改动真实后端。若需真实 503 联调，请在协调后另行验证。
3. **动效显式覆盖策略保持**：系统启用减少动态效果时默认关闭；访客主动开启后以显式选择为准并持久化。若验收要求系统设置绝对优先，可调整 `src/stores/preferences.ts` 的 `resolvedMotion`。
4. **默认主题为跟随系统**：全新浏览器打开时主题单选组选中「跟随系统」（浅色系统下解析为浅色），这是既定行为，非未选状态。
5. **英日仍为预留**：无语言切换入口，后续内容页需扩展对应文案键。
6. **其他 Worker 改动**：工作区存在 `apps/admin` 修改与 `server/` 暂存内容，均非本任务改动，请勿归入 T02W；`apps/web/dist` 被最终构建刷新（已被根 `.gitignore` 忽略）。

## 后续建议

1. Coordinator 仅审查/暂存 `apps/web` 上述 12 个文件，并查看 `t02w-evidence-v2` 的 390 / 768 / 1440 截图完成视觉验收。
2. T05 接入首页插画、Bento 与内容路由时沿用现有页头/页脚、玻璃面板与 `data-theme` / `data-motion` 契约；新栏目可用后再出现导航入口，避免重新引入进度说明与死链。
3. 若后续让内容页使用多语言，再在 `src/i18n` 暴露语言切换与持久化，并为新页面补充 `zh-CN` / `en` / `ja` 同键文案。
