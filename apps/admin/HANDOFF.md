# apps/admin 交付报告

## T06A · 最小发布后台（2026-12-16）

### 任务与模型
- 任务 ID：T06A / `task_f3a0844d40c6`，dispatch `ctx_551dd1df7f9d`；Orca 会话 `orca_session_id:4144146e-2b94-4c5e-8232-a18d087d8fb6`；Coordinator `orca_session_id:9c2fb689-b1d9-4ae6-83b1-333c1f2a66f2`。
- 可见模型设置：`deepseek-v4-flash`（DeepSeek Harness，root agent `lead`）；`DSH_PROFILE=acp`、`ORCA_APP_VERSION=1.4.310`；未使用子代理/辅助 Worker。
- 环境：Node 24.13.0、pnpm 12.11.2；使用运行中的 8080（`.local/t04.jar`）、Vite 5174（管理端代理）、Vite 5173（访客端代理）与隔离 MySQL 127.0.0.1:13316/blog_test；未启动、停止或重启任何服务进程。
- 授权范围：仅改动 `apps/admin/src`、`apps/admin/screenshots`、`apps/admin/HANDOFF.md`；未改依赖、根锁、Git、后端、数据库结构、`apps/web` 或配置文件（改动全部在 `apps/admin`，见 Git 状态）。
- 约束执行：所有请求 `credentials: 'omit'` 且无 Cookie；JWT 仅存内存，未写入 localStorage/sessionStorage；未打印、记录或截图任何凭据、令牌、账号（截图 `user-chip` 已遮挡）；未改动既有文章（含并发 T05V 数据，见下）。

### 实现摘要
- **工作台入口与导航**：`AdminLayout` 增加“工作台 / 文章管理”主导航（`aria-current`、当前文章路由高亮、窄屏独立一行、≥44px 目标）；`DashboardView` 增加“文章管理 / 新建草稿”卡片入口。
- **路由与认证**：`/articles`（列表）、`/articles/new`（新建）、`/articles/:id/edit`（编辑）全部挂在 `requiresAuth` 布局下，继续使用已验证会话与 401 全局过期跳转；无效 id 在编辑页内显示“文章不存在”，不绕过登录守卫。
- **接口层**：`src/api/http.ts` 补 `PUT` 方法与 `cache: 'no-store'`，保留 15s 超时、无 Cookie、Bearer、401 全局处理；新增 `src/api/articles.ts` 完整实现 CORE 管理接口：`GET /admin/articles`（page/size/q/status 分页）、`GET /admin/articles/{id}`、`POST /admin/articles`（201）、`PUT /admin/articles/{id}`（200），严格校验并映射 `Summary`/`AdminSummary`/`AdminDetail`/分页/错误体（无效响应映射 `INVALID_RESPONSE`）；`utils/errors.ts` 增加 `SLUG_CONFLICT`、`ARTICLE_NOT_FOUND` 映射。
- **文章列表 `/articles`**：状态/关键词筛选（Enter 与按钮提交、清空重置）、URL 查询同步（`q/status/page`，可刷新/后退恢复）、每页 10 条分页（上一页/页码/下一页、当前页 `aria-current`、页码越界空态与回到第一页）、真实总数、加载/刷新/错误重试/无匹配空态/无文章空态、行内展示状态/摘要/slug/分类/标签/更新时间/发布时间/访问量/编辑按钮/已发布页面链接；请求序号防止旧响应覆盖新筛选。
- **编辑页 `/articles/new`、`/articles/:id/edit`**：最小 Markdown 普通文本编辑（不引入完整编辑器，归 T07）；完整覆盖 CORE 编辑输入字段 `title/slug/markdown/excerpt/categoryName/tagNames/status`，并严格实现标题 1–150、slug 1–120 且匹配 `^[a-z0-9]+(-[a-z0-9]+)*$`、Markdown ≤500000 且发布时非空、摘要 ≤300（留空由服务端自动生成并在保存后展示自动摘要提示且保持输入为空）、分类 ≤40、标签逗号/中文逗号/换行/顿号分隔去重后 ≤12 个且每个 1–40、状态仅 DRAFT/PUBLISHED；标签实时识别预览。
- **草稿/发布/撤回/编辑生命周期**：新建保存草稿（201 后 `router.replace` 到编辑地址并保留成功提示）、草稿继续编辑、发布、已发布直接保存修改（保持 `publishedAt`）、撤回为草稿（带确认对话框，取消不发请求）、再发布重新计时；成功后更新状态标签、时间、访问量、公共链接与成功提示；`isDirty` 基线对比驱动未保存提示。
- **失败与安全交互**：slug 冲突 409 展示 `SLUG_CONFLICT` 错误提示 + 字段错误、保留全部输入并把焦点移到 slug 输入框，修正后可继续保存；校验失败不发送写请求；服务端 400/409 保留输入；网络/超时/5xx 显示带“重试保存”的 `ErrorNotice`，重试使用当前输入重发上一动作并在成功后清除错误；提交期间表单禁用且 `submitLocked` 同步锁定，DOM 连续双击只产生一次 POST/PUT；未保存离开使用 `onBeforeRouteLeave` + Element Plus 确认框（Esc/取消保留输入、确认放弃回列表）并注册 `beforeunload`；401 时清理内存会话并跳转 `/login?reason=expired&redirect=<当前完整路径>`，重新登录后回到原编辑页。
- **查看已发布页面**：列表行与编辑页操作区为 PUBLISHED 文章生成“查看已发布页面”链接（`target="_blank"` + `rel="noopener noreferrer"`），按 FOUNDATION 本地端口约定由 5174→5173、4174→4173（同源部署保持当前来源）生成 `/articles/:slug`。
- **文案与主题**：中文为主，`en-US`、`ja-JP` 全量同步新增键并由 `Messages` 类型约束；沿用既有玻璃拟态 token、Element Plus 组件与深浅主题；补充 textarea/select/字数统计/MessageBox 的主题样式，错误文案沿用正常文档流。
- **可访问性与响应式**：语义标题/导航/表单标签、状态文本不只靠颜色、`role=alert`/`role=status`、成功与错误 `aria-live`、重复按钮带文章标题的 `aria-label`、外部链接新窗口说明、弹窗 `autofocus: false` 避免 Enter 误触放弃、跳过链接可见、键盘 Tab 顺序与 `:focus-visible` 焦点环、触摸目标 ≥40/44px、辅助文字 ≥14px；360/390/768/1024/1440 无横向溢出；深浅主题对比度实测均 ≥5.39。
- **模拟范围**：仅两处浏览器边界模拟——一次 PUT 网络中断（`route.abort`）验证失败保留输入与重试；一次 PUT 返回 401（`route.fulfill`）验证过期重定向，避免真实登出递增共享管理员 `token_version` 干扰并发 T05V 测试；其余全部走真实 8080/5174/5173 与 MySQL 13316/blog_test。

### 修改文件（全部位于 apps/admin）
- 修改：`src/api/http.ts`、`src/utils/errors.ts`、`src/router/index.ts`、`src/main.ts`、`src/layouts/AdminLayout.vue`、`src/views/DashboardView.vue`、`src/styles/main.css`、`src/i18n/locales/{zh-CN,en-US,ja-JP}.ts`、`HANDOFF.md`。
- 新增：`src/api/articles.ts`、`src/utils/public-site.ts`、`src/components/articles/ArticleStatusTag.vue`、`src/views/ArticleListView.vue`、`src/views/ArticleEditView.vue`。
- 新增截图（15 张，均位于 `apps/admin/screenshots/`，`user-chip` 已遮挡）：
  - `articles-list-{light,dark}-{360,768,1440}.png`（视口截图）
  - `articles-editor-{light,dark}-{360,768,1440}.png`（整页截图）
  - `articles-slug-conflict-light-1440.png`、`articles-unsaved-dialog-light-1440.png`、`articles-withdraw-confirm-light-1440.png`
- 未修改：依赖、根锁、`pnpm-workspace.yaml`、`apps/admin/package.json`、`vite.config.ts`、`tsconfig.json`、`eslint.config.js`、根/后端/数据库/`apps/web` 文件、Git 提交；未新增自动化测试到仓库（临时自测脚本仅在 `%TEMP%\t06a-selftest\`，不入库）。

### 接口或迁移变化
- 无后端、数据库、Flyway 或 CORE 契约变更；管理端只消费现有 CORE 管理接口。
- 前端内部新增：`apiRequest` 支持 `PUT`；`src/api/articles.ts` 导出列表/详情/创建/更新函数与 CORE 类型；`utils/public-site.ts` 生成访客端文章地址；路由名 `articles`、`article-new`、`article-edit`。

### 实际执行命令与结果
1. `pnpm --filter @blog/admin lint`（根目录）：退出码 0，`eslint . --max-warnings=0` 0 错误 0 警告。
2. `pnpm --filter @blog/admin typecheck`：退出码 0。
3. `pnpm --filter @blog/admin build`（受限沙箱内 `apps/admin` 子目录缺低完整性写入标签导致 Vite 临时文件 EPERM，按环境说明提升权限执行）：退出码 0，1651 个模块；`dist/index.html` 1.83 kB；主 CSS 389.43 kB（gzip 53.39 kB）、主 JS 392.61 kB（gzip 139.17 kB）；路由分包正常。
4. `node C:\Users\lenovo\AppData\Local\Temp\t06a-selftest\verify.cjs`：退出码 0，`SELFTEST_OK passed=328 run=mxpn7x2r682d`；真实 8080/5174/5173 代理与隔离 MySQL 13316；覆盖未登录三路由跳转、登录/工作台入口/导航、400 客户端校验不发写请求、防重复提交（DOM 双击仅 1 次 POST）、创建草稿与完整 payload/响应、自动摘要、AdminSummary/AdminDetail 形状、分页 10/2 页与 URL 状态/后退、状态与关键词交集筛选、草稿公开 404/搜索不可见、重新打开字段一致、保存草稿、发布、公开详情/搜索/真实访客页面渲染、编辑已发布保持 `publishedAt`、409 slug 冲突保留输入与焦点、网络失败保留输入与重试、未保存离开弹窗 Esc/取消/放弃、beforeunload、键盘 Tab 与焦点环、en-US/ja-JP/zh-CN 文案切换、401 过期重定向与登录后回跳、无 Cookie/无本地令牌/登录无 Set-Cookie、console/page error 断言（仅允许预期网络/409/401 错误）。
5. `node C:\Users\lenovo\AppData\Local\Temp\t06a-selftest\withdraw-and-audit.cjs`：退出码 0，`WITHDRAW_AUDIT_OK passed=43 run=mxpn9a0o4l4g`；真实 UI 创建草稿→发布→撤回确认（取消不发 PUT、仍公开）→确认撤回（PUT DRAFT、publishedAt=null、成功提示、公共链接移除、元信息尚未发布、公开详情 404 `ARTICLE_NOT_FOUND`、公共搜索 0）→再发布（新 `publishedAt` ≥ 旧值、公开恢复 200）→再次撤回为草稿；并完成 390/1024 响应式审计（无溢出、字号/目标尺寸通过）、状态下拉可访问名称、主题菜单真实点击切深/浅色、键盘筛选与列表中草稿可见。
6. 截图遮挡核验（System.Drawing 像素抽样，`articles-*.png`）：每张均在 `user-chip` 位置检出遮挡色 `#5b4a7a`（1440 宽 820 个采样点、360 宽 280 个；bbox 约为 1440 的 1106–1186×14–52、360 的 198–224×14–52）；未拍摄登录表单或凭据输入，未在截图中显示账号。
7. 数据清理与基线核验（隔离库 `127.0.0.1:13316/blog_test`）：`t06a-%` 文章、`T06A分类%` 分类、`T06A标签%` 标签清理后残留均为 0；既有 T05V 验收数据（自测期间由并发 Worker 从 6 篇增长到 17 篇）未被本轮 SQL 触碰；`flyway_schema_history` 仅 V1/V2 且 success=1，管理员仍 1 行；本测试未执行真实登出，未改变管理员 `token_version`。
8. 颜色对比度（WCAG 相对亮度，脚本计算）：浅色主题列表/编辑页新增元素最低 5.39（已发布状态标签；其余 6.19–14.23）；深色最低 7.72（已发布状态标签；其余 8.89–15.49），均 ≥4.5；主按钮浅 7.72/深 9.52。

### 真实与模拟范围、已知限制
- 真实：后端、数据库、代理、路由守卫、登录/会话、全部文章 CRUD/分页/筛选/发布/撤回/再发布/409/公开页面与搜索均使用运行中的真实服务；无测试桩替代主流程。
- 模拟（浏览器边界，已标注）：一次 PUT 网络中断（失败重试）；一次 PUT 401 响应（过期跳转，避免真实登出影响并发 T05V 会话）；`beforeunload` 通过派发可取消事件验证 handler，未人工观察浏览器原生离开弹窗；en-US/ja-JP 运行时切换通过加载 Vite 实际提供的 i18n 模块完成（开发期验证，生产资源完整性由类型约束与构建保证）。
- 未验证/风险：
  1. 本轮模型无图像输入，未对 15 张截图做人工目视审查；已做 DOM 几何、计算样式、对比度与遮挡像素抽样，建议 Coordinator / T06E 复核截图与真实 Chrome 视觉。
  2. 401 真实令牌过期/撤销路径由浏览器边界 401 覆盖客户端行为；服务端 401 由 T04 后端测试覆盖，建议 T06E 在并发 Worker 稳定后用真实登出/过期令牌复测“编辑页 401 跳转再登录回跳”。
  3. 无数据全局空态（“还没有文章”）分支因隔离库存在并发 T05V 数据未在真实库触发；已有筛选无结果空态真实触发并通过；页面代码包含无数据空态。
  4. 公共文章链接按 FOUNDATION 本地端口约定映射（5174→5173、4174→4173，同源则保持当前来源）；若后续部署为不同域名/子路径/端口，需要在统一配置或部署层对齐（本轮按要求未改配置）。
  5. 标签输入为逗号/中文逗号/换行/顿号分隔的普通输入；标签名不能包含这些分隔符；完整 Markdown 双栏预览、自动保存、导入导出归 T07。
  6. 退出登录按钮在编辑页存在未保存更改时不会先弹未保存提示（路由离开与 beforeunload 会提示）；T07 可在布局层统一拦截。
  7. 列表页大小固定 10（CORE 支持 1–100），未提供每页数量选择器。
  8. 自测脚本位于系统临时目录，未纳入仓库测试；核心 E2E 由 T06E 交付。
  9. 并发 T05V 验收数据与数据库内容在自测期间持续变化属其他 Worker 行为，本轮未改动；如需严格基线对比建议在所有 Worker 停止后复测。

### 后续建议
- T06E 在 5174/5173/8080 全部运行且其他 Worker 停止后，按 PHASE2-CHECKS 执行真实发布/阅读/撤回闭环，并用真实登出或过期令牌复测 401 回跳。
- T07 在现有编辑页字段与接口层之上替换普通 Markdown textarea 为双栏预览/自动保存/导入导出，保留现有校验、错误保留输入、防重复与未保存保护。
- Coordinator 审查 diff 后按需在根目录运行 `pnpm lint/typecheck/build` 并决定是否纳入 screenshots。

### 返修记录 · 同路由切换与查询参数保护（2026-12-16）
- 任务 ID：`task_621fba35b239`，dispatch `ctx_bb14215d6e15`；Orca 会话与协调者同上；可见模型 `deepseek-v4-flash`（`DSH_PROFILE=acp`、`ORCA_APP_VERSION=1.4.310`），未使用子代理。
- 审查问题：`ArticleEditView` 仅在 `onBeforeRouteLeave` 处理未保存离开，同名 `article-edit` 的不同 id 之间会复用组件；缺少 `onBeforeRouteUpdate` 时浏览器前进/后退或直接切换 id 会由 `initialize()` 重置表单丢失编辑。自测同时发现原 `watch(() => [route.name, route.params.id])` 每次返回新数组，仅查询参数变化也会触发 `initialize()`，导致已修改输入被重置。
- 修复内容（仅 `apps/admin/src/views/ArticleEditView.vue`、三语 locale、`HANDOFF.md`）：
  1. 新增 `onBeforeRouteUpdate`：仅当 `to.name === 'article-edit' && from.name === 'article-edit'` 且 `String(to.params.id) !== String(from.params.id)` 时处理；仅查询/哈希变化立即放行，不提示不重置；`isSubmitting()`（`submitLocked || submitting !== null`）时用 `ElMessage.warning(t('articles.editor.busyNavigation'))` 提示并取消切换；否则沿用 `isDirty` → 会话失效放行 → `confirmDiscardChanges()`；取消时 URL 与输入保持，确认后由 route watcher 加载新 id。
  2. `watch` 改为对比基本值数组 `watch([() => route.name, () => route.params.id], ...)`，查询参数变化不再触发初始化，查询变化时保留未保存输入。
  3. `onBeforeRouteLeave` 在提交期间取消普通离开并给出相同提示；但 `skipNextRouteInit && to.name === 'article-edit'`（创建后 `router.replace`）直接放行，`to.name === 'login' || !auth.hasSession || auth.isExpired()`（过期/退出回登录）放行，不改变既有未保存确认与 `beforeunload` 逻辑。
  4. 三语新增 `articles.editor.busyNavigation`，类型约束通过。
- 实际执行命令与结果：
  1. `node C:\Users\lenovo\AppData\Local\Temp\t06a-selftest\route-guard.cjs`：退出码 0，`ROUTE_GUARD_OK passed=37 run=mxpnewib5nwd`。通过真实 5174/8080 创建两篇自有测试草稿 A/B，经真实列表 UI 打开 A，并用开发期加载的应用 router 模块地址（`/src/router/index.ts?t=...`，可控外部边界）与浏览器 history 验证：A 有未保存修改时切换到 B 弹出确认、取消保持 A URL/输入、确认后加载 B 全部字段；浏览器后退/前进各有未保存确认，取消保持当前文章与输入，确认后加载目标文章；仅追加 `?probe=1` 查询参数不弹窗且保留脏输入；PUT 延迟 700ms 提交中尝试切到 A 与离开到 `/articles` 均被拦截并显示“正在提交当前文章”，URL/输入不变且 PUT 仍成功保存 B；随后从干净编辑页新建 C，POST 延迟 350ms 后创建成功 `router.replace` 到 `/articles/{C}/edit` 未被拦截、无忙碌警告、仅 1 次 POST 且保留成功提示；干净状态可正常切换到 B。
  2. `node C:\Users\lenovo\AppData\Local\Temp\t06a-selftest\verify.cjs`：退出码 0，`SELFTEST_OK passed=328 run=mxpnf70ou3ht`（完整回归，确认创建后 replace、401 过期回登录与回跳、发布/编辑、slug 冲突、失败重试、未保存离开、i18n、深浅主题、360/768/1440 响应式与对比度均未受守卫改动影响）。
  3. `pnpm --filter @blog/admin lint`：退出码 0；`pnpm --filter @blog/admin typecheck`：退出码 0；`pnpm --filter @blog/admin build`（按环境说明提升权限执行）：退出码 0，1651 模块，`ArticleEditView` 分包 37.25 kB（gzip 11.97 kB）、主 JS 393.48 kB（gzip 139.49 kB）、主 CSS 389.43 kB（gzip 53.39 kB）。
  4. 数据清理：两轮自测创建的 `t06a-%` 文章、`T06A分类%`、`T06A标签%` 清理后残留均为 0；并发 T05V 既有数据（当前 26 篇）未被本轮触碰；未执行真实登出，未改管理员 `token_version`；已提交的 15 张脱敏截图保持仓库原有版本未改动（本轮全量回归重拍后已恢复为已提交版本，原遮挡核验仍适用）。
- 风险与未验证项：
  1. 同名路由切换通过开发期应用 router 模块与浏览器 history 驱动验证，生产构建同样经过 Vue Router `beforeRouteUpdate`/`beforeRouteLeave` 守卫，建议 T06E 在多草稿页面用真实 UI/浏览器前进后退复核。
  2. 提交中切换/离开采用提示并取消导航，未修改退出按钮与原生离开弹窗行为；确认框 `autofocus: false` 保持原样。
  3. 仅查询参数变化在现有 UI 无入口，使用可控 router.push 边界验证；如后续从页面链接附加查询参数，行为已覆盖。
  4. 本轮模型无图像输入，重新生成的截图未人工目视；建议按 HANDOFF 上轮说明复核。

### 复核记录 · 查询参数与哈希变化（2026-12-16）
- 任务 ID：`task_7c3b4ff1b709`，dispatch `ctx_ad095eb9484e`；协调消息要求确认 query/hash 变化保留未保存输入且不重新 GET；未执行真实登出（不撤销任何会话）。
- 当前工作区 `ArticleEditView.vue` 的 route watcher 已是多源基本值监听 `watch([() => route.name, () => route.params.id], ...)`（上一轮返修已改，未改回 getter 返回新数组写法）；本轮无需新增代码改动。
- 实际执行：`node C:\Users\lenovo\AppData\Local\Temp\t06a-selftest\query-hash-guard.cjs`，退出码 0，`QUERY_HASH_OK passed=35 run=mxpnhft36qbu totalGets=3`。经真实 5174 代理与 8080 后端、使用一篇自有测试草稿并打开编辑页后：
  1. 修改标题为脏值，依次触发仅查询参数 `?probe=1`、查询+哈希 `?probe=1#sec-1`、仅哈希 `#hash-only` 以及同 id 历史条目之间的浏览器后退/前进；每一步 URL 的 search/hash 按预期更新，标题输入始终保持未保存脏值，未出现未保存确认弹窗，未触发 `initialize()` 重置表单。
  2. 拦截 `GET /api/v1/admin/articles*` 请求计数：初始进入编辑页仅 1 次详情 GET（基线总 GET 3 次，含进入列表的列表 GET）；此后所有 query/hash 变化及同 id 后退/前进期间 GET 总数保持不变，详情 GET 始终为 1 次，确认未重新请求。
  3. 浏览器 console/page error 为空；未执行登出，未改变管理员 `token_version`。
- 数据清理：本轮 `t06a-%` 测试文章、`T06A分类%`、`T06A标签%` 清理后残留均为 0；既有并发 T05V 数据（26 篇）未改动；已提交的 15 张截图未改动。

---

# T02A 交付报告 · apps/admin

## 任务与模型
- 任务 ID：T02A / `task_bf755d8af70b`，dispatch `ctx_d88f811a7dcc`，仅修改 `apps/admin`。
- 可见模型设置：`deepseek-v4-flash`（当前会话系统提示声明的模型）；`DSH_PROFILE=acp`、`ORCA_APP_VERSION=1.4.310`；未自行切换模型、未配置代理。
- 依赖契约：T00、FOUNDATION；Node 24.13.0、pnpm 12.11.2。

## 实现摘要
- Element Plus 管理员登录页：用户名/密码必填校验、密码显隐按钮、键盘提交、加载与防重复提交、错误提示含错误码/requestId、可重试错误（网络/超时/5xx）重试按钮、登录原因提示（请先登录/会话失效/已退出）。
- 认证与保护路由：仅内存保存 JWT（不写入 localStorage/sessionStorage）；登录后立即调用 `GET /api/v1/admin/auth/me` 校验；受保护路由守卫校验会话与过期时间；`GET /api/v1/admin/auth/me` 返回 401 时清理内存会话并跳转 `/login?reason=expired&redirect=...`；到期定时器自动清理并回登录；严格校验回跳地址防开放重定向。
- 受保护工作台：展示真实 `me` 响应（用户名、角色 ADMIN）、服务端返回的凭证过期时间、本页登录时间、内存存储说明；提供“重新校验身份”，失败显示带重试的错误面板/横幅并保留上一次已校验信息；无任何伪统计或模拟文章数据。
- 退出：调用 `POST /api/v1/admin/auth/logout`；成功或 401 清理会话回登录并提示；网络/5xx 失败保留会话、显示可重试错误横幅，重试成功后退出。
- 主题与动效：`ThemeMenu` 支持跟随系统/浅色/深色，持久化到 `localStorage['blog-admin-theme']`，跟随 `prefers-color-scheme` 实时变化，写入 `html[data-theme]`、`html.dark`；监听 `prefers-reduced-motion` 设置 `data-motion=off/on`；`index.html` 首屏脚本避免主题闪烁。
- 国际化：中文为主资源，完整预留 `en-US`、`ja-JP` 全部键（类型约束键一致）；`setLocale`、语言持久化、`html lang`、日期时间本地化已提供，当前界面默认 `zh-CN`，未暴露语言切换 UI。
- 公共组件与样式：`BrandMark`、`ThemeMenu`、`ErrorNotice`；Tailwind 4 + `@blog/theme/tokens.css` + Element Plus 2；公共玻璃卡片/跳过链接/焦点与按钮输入样式；Vite 开发端口 5174 仅回环，`/api` 代理至 `http://127.0.0.1:8080`。
- 键盘与可访问性：跳过链接、语义化标题/表单标签、`aria-required`、错误 `role=alert`、状态 `aria-live`、Element Plus 菜单 `menu/menuitem` 及方向键/回车选择、原生按钮密码显隐、可见焦点环、`aria-expanded`。
- 错误与空态：登录失败内联错误；工作台校验失败错误面板；404 页面按登录状态提供返回工作台/前往登录；无死链。
- 响应式：使用 48rem/64rem 断点与流式 clamp 布局；头部/列表在窄屏折叠或纵向堆叠。

## 修改文件（全部位于 apps/admin）
- 配置：`package.json`（精确版本锁定，`@blog/theme: workspace:*`）、`tsconfig.json`、`vite.config.ts`、`eslint.config.js`、`index.html`、`public/favicon.svg`、`HANDOFF.md`。
- 源码：`src/main.ts`、`src/App.vue`、`src/env.d.ts`、`src/api/http.ts`、`src/api/auth.ts`、`src/stores/auth.ts`、`src/stores/theme.ts`、`src/router/index.ts`、`src/router/session.ts`、`src/i18n/index.ts`、`src/i18n/schema.ts`、`src/i18n/locales/{zh-CN,en-US,ja-JP}.ts`、`src/utils/errors.ts`、`src/styles/main.css`、`src/components/common/{BrandMark,ThemeMenu,ErrorNotice}.vue`、`src/layouts/AdminLayout.vue`、`src/views/{LoginView,DashboardView,NotFoundView}.vue`。

## 接口与迁移变化
- 无后端、数据库、Flyway 迁移或契约变更；未修改 MySQL80、未部署、未提交 Git、未展示密钥。
- 前端按 FOUNDATION 消费 `POST /api/v1/admin/auth/login`、`GET /api/v1/admin/auth/me`、`POST /api/v1/admin/auth/logout`；401/403/429/5xx 与网络/超时错误统一映射；保留错误体中的 `code`、`requestId`，响应头 `X-Request-Id` 作为回退。
- 未编写根锁；根 `pnpm-lock.yaml`、`pnpm-workspace.yaml`、`package.json`、`packages/theme` 无改动（`git diff --stat` 为空）。
- 本地安装生成的 `apps/admin/pnpm-lock.yaml`、`apps/admin/pnpm-workspace.yaml`、`node_modules`、`dist` 已清理；`package.json` 已恢复 `workspace:*`。

## 实际执行命令与结果
1. `pnpm install --ignore-workspace`（临时将 `@blog/theme` 设为 `file:../../packages/theme`，在 `apps/admin` 执行）：退出码 0，安装 203 个包；生成仅位于 `apps/admin` 的局部锁与临时 workspace 配置，已移除；根锁未变。
2. `pnpm --ignore-workspace run lint`：退出码 0（`eslint . --max-warnings=0`，最终代码 0 错误 0 警告）。
3. `pnpm --ignore-workspace run typecheck`：退出码 0（`vue-tsc --noEmit -p tsconfig.json`；已移除 TypeScript 6 弃用的 `baseUrl`）。
4. `pnpm --ignore-workspace run build`：退出码 0，1640 个模块；产物 `dist/index.html` 1.83 kB、主 CSS 386.46 kB（gzip 53.05 kB）、主 JS 330.94 kB（gzip 119.68 kB），登录/工作台/布局等路由分包正常。
5. 临时无头浏览器冒烟（Node 24.13.0 + Chrome headless CDP + 临时契约桩，仅测试用、未入库）：53 项断言全部通过，无未捕获异常与 console error；随后已删除临时脚本，并清理临时桩进程。
6. 对比度计算（WCAG 相对亮度）：浅色正文/纸面 14.23、弱化文字/纸面 6.58、强调色/纸面 6.66、主按钮白字/强调色 7.72、浅色危险色/纸面 6.19；深色正文/纸面 15.49、弱化文字/纸面 10.19、强调色/纸面 10.36、主按钮深字/强调色 9.52、深色危险色/纸面 9.15（均 ≥ 4.5）。

## 验证证据（临时冒烟覆盖）
- 未登录访问 `/dashboard` → `/login?reason=required&redirect=/dashboard` 并显示原因；登录页空表单显示字段错误且不发请求。
- 错误凭据显示“用户名或密码不正确”与 `requestId=req-login-401`；正确登录调用 `me` 后进入工作台，展示 `admin`、`管理员（ADMIN）`、`已校验`，`localStorage/sessionStorage` 无令牌。
- 重新校验 `me` 返回 500 时展示错误及 `requestId=req-me-500`，保留上次已校验信息；重试成功清除错误并显示校验时间反馈。
- 服务端撤销令牌后点击重新校验，`me` 返回 401 → 清理会话回 `/login?reason=expired&redirect=/dashboard`，显示会话失效提示。
- 退出接口首次 500 时保留会话并显示“退出登录失败”与 `requestId=req-logout-500`；重试成功（204）回 `/login?reason=loggedOut`，显示退出成功提示，本地无令牌。
- 主题：系统深色解析为 `data-theme=dark`；菜单点击/方向键 + 回车可选浅色/深色并写入 `localStorage`；刷新后浅色保持；`prefers-reduced-motion: reduce` 时 `data-motion=off`，恢复后 `on`。
- 键盘：登录页自动聚焦用户名 → Tab 到密码 → Tab 到密码显隐 → Tab 到登录按钮 → 循环回跳过链接 → Tab 到外观按钮；回车展开菜单，焦点进入首项 `跟随系统`，方向键到 `深色` 并回车生效；Tab 关闭后进入用户名。
- 响应式与可访问性：360px 登录页/工作台 `scrollWidth === innerWidth`（360/360），无小于 14px 的可见文字，可见交互目标高度 ≥ 40px；1440px 无横向溢出；404 页面显示“页面不存在”与“前往登录”。
- 截图（临时目录，未入库）：`C:\Users\lenovo\AppData\Local\Temp\admin-smoke-shots` 含登录深色桌面、登录浅色 360、工作台深色桌面/360、工作台浅色桌面；本轮模型无图像输入能力，未进行截图人工目视审查。

## 风险与未完成项
- 真实后端集成未验证：任务期间 `127.0.0.1:8080` 无 T03 服务，冒烟使用临时契约桩（已删除）；需在 T03 合并后用真实后端验证登录、`me`、退出、代理、403/429/400/500 及错误体字段。
- 未进行人工目视/像素级视觉审查与真实读屏器测试；仅完成 DOM/计算样式/布局与 CDP 键盘自动化检查。需按 ACCEPTANCE 复核 360/390/768/1024/1440 与深浅主题截图。
- 未提交仓库内的自动化测试（本任务仅要求 lint/typecheck/build）；核心 E2E 留待集成阶段。
- 英文/日文资源已完整预留并通过类型约束，但暂无语言切换 UI；若需要可后续启用 `setLocale`。
- Element Plus 采用按需组件注册但完整引入官方 CSS，主 CSS gzip 约 53 kB；如后续关注后台首包体积可再优化。
- 未执行 Git 提交、部署或数据库变更（按任务禁止项）。

## 后续建议
- Coordinator 在根目录执行 `pnpm install` 生成根锁并统一检查精确版本；随后运行根 `lint/typecheck/build`。
- T03 就绪后重点联调真实 `POST /login`、`GET /me`、`POST /logout`、401 撤销语义、429 限流与错误 `requestId`，并在 5174 端口通过 `/api` 代理验证。
- 进入 T06/T07 前，在现有 `AdminLayout`、`ErrorNotice`、`auth` 会话处理与 i18n 资源上增量扩展模块页面，不引入伪数据。

## 返修记录（任务 ID `task_94e435b99156`，dispatch `ctx_2c59eba9a925`）
- 可见模型设置：`deepseek-v4-flash`（`DSH_PROFILE=acp`、`ORCA_APP_VERSION=1.4.310`）；未改依赖、锁或 Git，未占用后端 8080 端口，未输入真实凭据。
- 修改文件：`apps/admin/src/styles/main.css`、`apps/admin/src/views/LoginView.vue`、`apps/admin/HANDOFF.md`、`apps/admin/screenshots/*.png`（新增 13 张，均位于 apps/admin）。

### 修复内容
- 表单校验错误由 Element Plus 默认的绝对定位（`position: absolute; top: 100%`）改为正常文档流：`.el-form-item__content` 允许换行并顶部对齐；`.el-form-item__error` 设为 `position: static; flex: 0 0 100%; width: 100%; min-width: 0; padding-top: 0.375rem; font-size: 0.875rem; line-height: 1.5; white-space: normal; overflow-wrap: anywhere; word-break: break-word;`，并覆盖 large/default/small 的 padding 规则。
- 登录表单字段间距由 `1.125rem` 增至 `1.25rem`，错误文案与输入框间距 6.95px，错误文案至下一字段标签间距 20.19px、至登录按钮间距 24.19px（360/768/1440 及深浅主题一致）；错误出现时在文档流内撑开高度，长文案自动换行，不再紧贴下一标签/按钮或相互遮挡。
- 无横向溢出（360/768/1440 的 `scrollWidth` 均等于 `innerWidth`）；错误文案内部无横向溢出；卡片随内容增长且错误未被裁切。

### 主题核实与截图更正
- 原因：上一轮临时冒烟脚本在键盘测试中用方向键+回车把主题切到“深色”后才截 `login-light-mobile-360.png`，导致文件名与真实主题不符。
- 本轮用无头 Chrome 通过 UI 验证：系统浅色 → `data-theme=light`、`--paper=#f1ecfa`、页面背景 `rgb(241, 236, 250)`；系统深色实时切换为 `data-theme=dark`、`--paper=#181428`、`html.dark`、页面背景 `rgb(24, 20, 40)`；菜单显式选“深色”后刷新在系统浅色下仍保持深色（持久化）；切回“跟随系统”后按当前系统偏好解析；菜单选“浅色”立即生效并持久化。
- 截图按真实主题重新记录在 `apps/admin/screenshots/`：`login-light-360.png`、`login-light-360-errors.png`、`login-light-360-long-error.png`、`login-light-768.png`、`login-light-768-errors.png`、`login-light-768-long-error.png`、`login-light-1440.png`、`login-light-1440-errors.png`、`login-dark-360.png`、`login-dark-360-errors.png`、`login-dark-768.png`、`login-dark-768-errors.png`、`login-dark-1440.png`。其中 360=360×800、768=768×1024、1440=1440×900；浅色含浅色空表单错误与长文案换行，深色含空表单错误。
- 截图像素抽样复核（System.Drawing 平均亮度）：浅色文件 224.5–231.3，深色文件 32.4–46.9，逐一确认文件名与真实主题一致；旧临时目录 `C:\Users\lenovo\AppData\Local\Temp\admin-smoke-shots` 中的旧截图已被本轮仓库内截图取代。

### 实际执行命令与结果
1. `pnpm --filter @blog/admin lint`（根目录执行）：退出码 0，0 错误 0 警告。
2. `pnpm --filter @blog/admin typecheck`（根目录执行）：退出码 0。
3. `pnpm --filter @blog/admin build`（根目录执行）：退出码 0，1640 个模块，主 CSS 386.81 kB（gzip 53.15 kB）、主 JS 330.94 kB（gzip 119.68 kB）。
4. 临时无头 Chrome CDP 验证脚本（测试后已删除，未入库）：全部断言通过，无未捕获异常、无 console error；在 360/768/1440 与深浅主题下测量错误间距、遮挡、换行与横向溢出均通过；长错误文案（约 48 个中文字符）在 360px 换行高度 69px（3 行）、768/1440 换行高度 48px（2 行），均不与密码标签或登录按钮重叠。

### 风险与未完成项（返修）
- 本轮模型无图像输入能力，未对截图做人工目视像素审查；已通过 DOM 几何测量、计算样式和截图像素抽样验证，建议 Coordinator 目视复核 `apps/admin/screenshots/` 并决定是否纳入 Git。
- 本轮未重新验证真实后端登录/me/退出流程（按要求未使用真实凭据、未占用 8080），此前临时契约桩验证结论仍有效。
- 390px/1024px 未单独截图；本轮验证覆盖 360/768/1440。

## T08A · 特色模块管理端（2026-12-16）

### 任务与范围
- 任务 ID `task_47a4c8959575`，dispatch `ctx_5e4a2f677c63`。仅改动 `apps/admin`（未改根锁、Git、后端、apps/web 或运行进程）；`.local/t08a/` 为临时验证脚本与脱敏证据，不入库。
- 模型设置：`deepseek-v4.1-flash-1214` effort=high；未使用子代理。

### 实现摘要
- **集中 API 客户端** `src/api/features.ts`：`listFeatureItems/getFeatureItem/createFeatureItem/updateFeatureItem/deleteFeatureItem` 覆盖 moments/music/games/albums/photos/projects，`getAdminProfile/updateAdminProfile`；严格解析响应（分页、十进制字符串 ID、sortOrder、published、时间戳），非法响应映射 `INVALID_RESPONSE`；沿用 `apiRequest`（credentials omit、Bearer、15s 超时、401 全局处理）。
- **校验与表单模型** `components/features/featureForm.ts`：FEATURES 全字段校验——标题/艺人/专辑 ≤150，长文本 ≤5000，说明 ≤500，snake/camel 以契约为准；动态 text 与图片至少一项且图片 ≤12 张本地媒体 URL；音乐音源/外链至少一项，`audioUrl` 与 `externalUrl` 仅绝对 HTTPS、无内嵌凭据、≤500（对齐 V5：音源不支持本地媒体）；游戏 playStatus/0–10 一位小数或 null/非负一位小数 hours/数字 steamAppId；照片 albumId+image 及尺寸来自媒体；项目 techStack 去重 ≤30 项每项 1–40、repo/demo HTTPS、状态枚举；简介 intro ≤5000、头像/社交继承说明、社交 ≤10 项。
- **列表页** `views/features/FeatureListView.vue`：按模块路由复用；分页（每页 10、页码、数量）、照片按 albumId 筛选并与 URL 查询同步、创建/编辑/删除（确认弹窗失败可重试，409 `RESOURCE_IN_USE`/非空相册/媒体引用给出本地化提示）、上下移交换 sortOrder 并 PUT 持久化、已发布模块可打开前台、加载/刷新/错误重试/空态/越界页/无筛选结果。
- **编辑页** `views/features/FeatureEditView.vue`：六模块新建/编辑；发布开关与 sortOrder；MediaPicker 复用（封面、动态多图、照片选择读取 width/height）；项目技术栈芯片输入；游戏/项目下拉；未保存保护（路由离开、同路由切换参数、beforeunload、保存中阻止切页）；保存失败保留输入可重试；404 显示已删除弹窗；409 冲突弹窗（显示服务端更新时间，可继续编辑/载入最新/覆盖保存），覆盖成功与 404 处理。
- **个人简介页** `views/features/ProfileView.vue`：intro 共享 `MarkdownPreview` 预览弹窗、头像 MediaPicker、社交/技术栈编辑、相同未保存与冲突保护。
- **导航** `AdminLayout.vue` 按“概览 / 内容（文章、分类标签、动态、音乐、游戏、相册、照片、项目、个人简介）/ 系统（媒体库、站点设置）”分组，桌面横向分组、<1024px 折叠为菜单按钮（aria-expanded/controls、Esc 关闭并还焦、路由变化自动收起、≥44px 目标、内联 SVG 图标）；`DashboardView.vue` 增加模块快捷入口卡片。
- **路由**：`/moments|music|games|albums|photos|projects`、`/{kind}/new`、`/{kind}/:id/edit` 及 `/profile` 均在 `requiresAuth` 下，titleKey 与 `featureKind` 元信息驱动复用。
- **i18n**：新增 `i18n/features/{zh-CN,en-US,ja-JP,index}.ts` 三语全量键并接入主字典（nav/meta/dashboard）。复用 MediaPicker（新增 `select` 元数据事件）、ActionConfirmDialog、ErrorNotice、FeatureTextarea、MarkdownPreview；深浅色沿用 tokens 与 scoped 样式，支持减弱动效。

### 接口/迁移变化
- 无后端或迁移改动。管理端按 FEATURES 调用 `/api/v1/admin/{moments,music,games,albums,photos,projects}[/{id}]` 与 `/api/v1/admin/profile`（GET/PUT），列表查询 `page,size,albumId`。

### 实际执行命令与结果
1. `pnpm --filter @blog/admin lint`：退出码 0（0 error 0 warning）。
2. `pnpm --filter @blog/admin typecheck`：退出码 0。
3. `pnpm --filter @blog/admin build`：退出码 0（仅既有 chunk size 提示）。
4. 浏览器验证（`.local/t08a/verify.cjs`，静态构建产物 + Chrome 159 headless + 真实后端仅用于登录；功能接口在浏览器边界按 FEATURES 模拟）：**87/87 通过**，含 CRUD、校验（空标题、动态至少一项、音乐 HTTPS/凭据、评分一位小数、技术栈去重、社交 URL）、未保存弹窗取消/放弃、409 冲突继续编辑与载入最新、发布/撤回、图片选择读取尺寸、引用冲突删除错误、非空相册删除拒绝、排序交换持久化、分页、深/浅色与 360/768/1440 无横向溢出、移动端导航折叠/分组/44px/Esc、en-US/ja-JP 导航文案、无控制台/页面错误。报告：`.local/t08a/report-mock.json`；脱敏截图 `.local/t08a/screenshots/`（albums-list、moment-edit、profile、game-edit、music-list、mobile-nav × 6 组视口/主题）。
5. 真实后端 V5 冒烟（`.local/t08a/live.cjs`，真实 8080/13316，自建数据 `t08a-live-*` 并已清理）：**27/27 通过**，含真实登录、相册创建/编辑/发布/排序/列表/删除、动态 UI 创建→发布（公开 `/moments` 可见）→撤回（不可见）、音乐 HTTPS 创建、游戏小数评分/时长、项目技术栈、个人简介保存与恢复、各模块列表无错误、删除清理 204。报告 `.local/t08a/live-report.json`。

### 风险与未验证项
- 照片的真实后端 UI 流程未做 live 浏览器验证（测试库媒体总数为 0，未向共享库上传新图片）；模拟边界已覆盖照片创建/尺寸读取/相册筛选/媒体引用冲突/非空相册删除。真实媒体上传后的照片与封面保存依赖 T08B/T08I 闭环。
- 模拟边界覆盖的 409 冲突为前端行为验证；真实 V5 当前无并发版本字段，冲突仅在服务端返回 409 时触发弹窗。
- 未在 390/1024 单独截图（360/768/1440 已覆盖）；模型无图像输入，未人工目视像素审查截图，建议 Coordinator 复核。
- 导航中同时保留“相册”和“照片”两个入口（均指向 FEATURES 的 albums/photos 集合），如产品要求照片并入相册页内管理可由协调者决定是否只保留一个入口。
- 模拟边界与 live 脚本均在 `.local/t08a/`，未入库、未部署。
