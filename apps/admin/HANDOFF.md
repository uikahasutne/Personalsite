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
