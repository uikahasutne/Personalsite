# T02W 交付报告 · 访客应用骨架

## 任务与执行环境

- 任务 ID：T02W（`task_defcdffd955b`，dispatch `ctx_6ef1fff79892`）
- 工作区：`A:\Personalsite`（Orca folder 共享工作区，仅写 `apps/web/`）
- 可见模型设置：Orca `dsh` worker，DeepSeek harness 声明模型 `deepseek-v4-flash`；未切换模型，未使用子代理
- 依赖/工具链：Node 24.13.0、pnpm 12.11.2、Chrome（本机，用于临时无头验证）、playwright-core 1.66.0（仅安装在系统临时目录，未入仓）
- 未执行：Git 提交、部署、修改 MySQL80、修改范围外文件、连接 `.local/test.env`

## 实现摘要

1. **访客应用骨架**：Vue 3 + TypeScript + Vite + Tailwind CSS 4 + Pinia + Vue Router；仅 `/` 首页入口与 `/:pathMatch(.*)*` 404 页面。导航链接仅有品牌回首页、`#status`、`#current`、跳过主内容锚点与 404 返回链接，全部实际可达；未开放栏目只做静态标签与「待开放」说明，无虚构文章、无空链接或外链。
2. **站点入口视觉**：梦幻紫玻璃拟态、衬线标题 + 系统无衬线正文、轻量点阵与柔和光斑背景；克制排版与留白，不含 T05 负责的首页插画/Bento/业务内容。图标为手写一致线性 SVG，不使用 Emoji 或外部字体/图片/CDN（浏览器验证确认 0 个外部请求）。
3. **主题与动效控制**：页首原生单选组（浅色 / 深色 / 跟随系统）与 `role="switch"` 动效开关；`index.html` 同步内联脚本在首屏前写入 `data-theme` / `data-motion`，避免闪烁；`localStorage` 持久化并监听系统 `color-scheme` / `prefers-reduced-motion` 实时变化与跨标签页 `storage` 事件；`data-motion="off"` 时应用动效时长归零并停止所有关键帧动画。
4. **真实健康状态**：`GET /api/v1/health`（同源相对路径，经 Vite `/api` 代理到 `http://127.0.0.1:8080`），8 秒超时；区分 200 UP、503 不可用、异常 200、其它 HTTP 状态、网络/代理失败与超时；展示 HTTP 状态、错误码、返回信息、请求编号、检测时间与耗时；失败时提供「重试」，请求带序号避免过期响应覆盖；`role="status"` 实时播报。
5. **公共组件与基础设施**：`AppHeader`、`AppFooter`、`SiteBackdrop`、`BrandMark`、`AppIcon`（统一图标数据）、`ThemeSwitcher`、`MotionToggle`、`HealthPanel`；`preferences` / `health` 两个 Pinia store；集中式 API 客户端。
6. **国际化与可访问性**：`zh-CN` 为类型来源，`en` / `ja` 以 `Record<MessageKey, string>` 强制同键完整预留；跳过链接、地标、单一 `h1`、键盘方向键切换主题、空格切换动效、可见焦点环、状态不只用颜色表达、辅助文字 ≥ `0.875rem`。
7. **响应式**：断点 `48rem` / `64rem`；360 / 390 / 768 / 1024 / 1440 均无横向溢出，页眉控件与品牌均在视口内，移动端主题/动效文字标签视觉隐藏但保留可访问名称。

## 修改/新增文件

全部位于 `apps/web/`：

- 配置：`package.json`、`tsconfig.json`、`vite.config.ts`、`eslint.config.js`、`index.html`、`README.md`、`HANDOFF.md`
- 源码：`src/main.ts`、`src/App.vue`、`src/env.d.ts`
- API / Store：`src/api/health.ts`、`src/stores/preferences.ts`、`src/stores/health.ts`
- 路由：`src/router/index.ts`
- 视图：`src/views/HomeView.vue`、`src/views/NotFoundView.vue`
- 公共组件：`src/components/AppHeader.vue`、`AppFooter.vue`、`SiteBackdrop.vue`、`BrandMark.vue`、`AppIcon.vue`、`icon-data.ts`、`ThemeSwitcher.vue`、`MotionToggle.vue`、`HealthPanel.vue`
- 文案：`src/i18n/index.ts`、`src/i18n/messages/zh-CN.ts`、`en.ts`、`ja.ts`
- 样式：`src/styles/main.css`
- 临时生成并已清理：本目录 `pnpm-lock.yaml`、`pnpm-workspace.yaml`（pnpm 12 `--ignore-workspace` 自动生成）
- 保留的忽略产物：`apps/web/node_modules/`、`apps/web/dist/`（均被根 `.gitignore` 忽略）
- 未修改：根 `package.json`、根 `pnpm-lock.yaml`、`pnpm-workspace.yaml`、`packages/theme/**`、其他 Worker 文件

## 接口、契约与迁移变化

- 无后端接口变更、无数据库迁移、无新增共享包。
- 消费契约：`GET /api/v1/health`；成功 `200 {status:"UP"}`；失败按 `{code,message,requestId}` 读取 `code` / `message` / `requestId`，并兼容响应头 `X-Request-Id`；`503` 按 `SERVICE_UNAVAILABLE` 状态处理。
- 开发代理：`vite.config.ts` 将 `/api` 代理至 `http://127.0.0.1:8080`，`changeOrigin: false`，dev/preview 均仅监听 `127.0.0.1`。
- 本地存储键：`personalsite:theme`（`light|dark|system`）、`personalsite:motion`（`on|off`，缺省跟随系统）；`<html>` 属性 `data-theme`（解析后的 `light|dark`）、`data-motion`（`on|off`）。
- 依赖精确版本：`vue 3.5.47`、`vue-router 4.6.5`、`pinia 3.0.4`、`vite 8.4.4`、`typescript 6.0.3`、`tailwindcss 4.3.5`、`@tailwindcss/vite 4.3.5`、`@vitejs/plugin-vue 6.1.1`、`vue-tsc 3.4.2`、`eslint 10.17.0`、`@eslint/js 10.0.1`、`eslint-plugin-vue 10.13.0`、`typescript-eslint 8.76.0`、`globals 17.15.0`、`vue-eslint-parser 10.5.1`、`@types/node 24.13.0`、`@blog/theme workspace:*`。

## 实际执行命令与结果

在 `A:\Personalsite\apps\web`、使用 `--ignore-workspace`，临时将 `@blog/theme` 换为 `file:../../packages/theme`：

| 命令 | 退出码 | 结果 |
|---|---|---|
| `pnpm install --ignore-workspace` | 0 | 安装 182 个包；`@blog/theme` 链接到根 `packages/theme`；未写根锁；pnpm 并在本目录生成局部 `pnpm-lock.yaml` 与 `pnpm-workspace.yaml`（已恢复/删除） |
| `pnpm --ignore-workspace run lint`（首次） | 1 | 0 error、114 warning，均为 `vue/max-attributes-per-line` 等纯格式规则；关闭格式类规则后重跑 |
| `pnpm --ignore-workspace run typecheck`（首次） | 2 | `TS5101`：TypeScript 6 弃用 `baseUrl`；移除 `baseUrl` 仅保留 `paths` 后重跑 |
| `pnpm --ignore-workspace run build`（首次） | 2 | 同 `TS5101` 阻断，未产出 |
| `pnpm --ignore-workspace run lint`（最终） | 0 | 0 error / 0 warning |
| `pnpm --ignore-workspace run typecheck`（最终） | 0 | 无错误 |
| `pnpm --ignore-workspace run build`（最终） | 0 | `dist/index.html` 2.20 kB，CSS 28.13 kB，JS 131.76 kB（gzip 49.77 kB），构建 331ms |
| `pnpm --ignore-workspace run dev` | 运行中 | Vite 8.4.4 监听 `http://127.0.0.1:5173/` |
| 无头 Chrome 验证脚本（临时目录，未入仓） | 0 | 76/76 项检查通过；0 个未捕获页面异常；0 个外部请求；22 次经代理命中 `/api/v1/health` |

恢复动作：`package.json` 的 `@blog/theme` 已恢复 `workspace:*`；本目录 `pnpm-lock.yaml` 与 pnpm 12 生成的 `pnpm-workspace.yaml` 已删除；根锁/根配置未改动。

## 验证证据

- 临时验证报告：`C:\Users\lenovo\AppData\Local\Temp\t02w-evidence\verify-report.json`（含全部 76 项断言与详情）
- 截图（同目录，模型无图像输入能力，未由本 Worker 人眼审阅，需 Coordinator 做视觉验收）：
  - `1440-light-up.png`、`1440-dark-up.png`、`1440-light-motion-off.png`、`1440-dark-reduced.png`
  - `360-light.png`、`390-dark.png`、`768-light.png`、`1024-dark.png`、`1440-light-responsive.png`
  - `1440-light-503.png`、`1440-light-backend-down.png`、`1440-light-404.png`
  - `keyboard-skip-focus.png`、`keyboard-radio-focus.png`
- 覆盖的真实交互：
  - 主题：浅色/深色/跟随系统、持久化重载保持、系统深浅实时切换、`--paper` 切换为 `#181428`、系统色 `color-scheme` 同步。
  - 动效：默认开启；关闭后 `--motion-fast: 0ms`、无运行动画、重载保持；重新开启恢复光斑动画；系统 `prefers-reduced-motion: reduce` 下默认 `data-motion="off"` 且无动画。
  - 健康：200 UP（含 `X-Request-Id` 头回退）、503 `SERVICE_UNAVAILABLE` + 返回信息 + 请求编号、200 异常响应体 `INVALID_RESPONSE`、500 `INTERNAL_ERROR`、后端停止时代理 502、8 秒超时；每种失败均有重试按钮，切回正常后重试恢复 UP。
  - 键盘：首 Tab 显示并聚焦跳过链接（焦点环可见、`transform` 到位），Enter 后焦点至 `main`；Tab 到品牌链接、主题单选组、动效开关；方向键切换主题且焦点环 `outline: solid 3px`；空格切换动效。
  - 404：`/this/page/does-not-exist` 与 `/missing` 标题、链接、返回首页、跳转 `/#status` 均正常；页面标题按路由更新。
  - 响应式：5 个视口无横向滚动，页眉元素均在视口内，页眉高度 73px；正文 16px，最小可见辅助文字 14px。
- 对比度（脚本计算 WCAG）：浅色 `ink/paper 14.23`、`muted/paper 6.58`、`accent/paper 6.66`、`on-accent/accent 7.72`、`success/paper 5.60`、`danger/paper 6.35`；深色 `ink/paper 15.49`、`muted/paper 10.19`、`accent/paper 10.36`、`on-accent/accent 9.52`、`success/paper 11.60`、`danger/paper 10.69`。

## 风险与未完成项

1. **真实后端联调未验证**：T03 后端尚未就绪，浏览器验证使用临时目录中的契约桩（未入仓、已关闭），仅验证前端对 FOUNDATION 健康契约的解析、代理转发与重试；真实 MySQL 探活、响应头 `X-Request-Id` 与错误文案需在 T03 就绪后集成复验。
2. **视觉验收未由本 Worker 完成**：当前模型不支持图像输入，截图已生成但未逐张人工审阅；布局/溢出/字号/焦点已程序化验证，色彩与整体观感需 Coordinator 实际查看截图或浏览器验收。
3. **动效显式覆盖策略**：系统启用「减少动态效果」时默认关闭动效；若访客主动点击开启动效，则以访客显式选择为准并持久化。若验收要求系统减少动效绝对优先，可调整 `src/stores/preferences.ts` 的 `resolvedMotion`（单点改动）。
4. **英日仅预留当前骨架文案**：无语言切换入口（当前规格中文界面）；后续内容页需要补充各自文案键。
5. **未做自动化单测/E2E 入仓**：本次按任务只交付 lint/typecheck/build 与临时浏览器验证；E2E 框架由后续测试任务统一选型。
6. **本地忽略产物**：`apps/web/node_modules` 与 `apps/web/dist` 仍在磁盘（被忽略），`apps/web/HANDOFF.md` / `README.md` 为本目录文档；根安装前 Coordinator 可按需清理。

## 后续建议

1. Coordinator 合并依赖时在根执行 workspace 安装生成根锁，确认 `@blog/theme` 以 `workspace:*` 解析，并清理本目录遗留忽略产物后重新执行 lint/typecheck/build。
2. T03 启动后，用真实 `/api/v1/health` 复验 200/503/超时/重试与 `X-Request-Id`，并复核代理 502 场景的文案与日志。
3. 实际浏览器视觉验收桌面/平板/移动端浅深主题与键盘路径；T05 接入首页插画、Bento 与内容路由时沿用 `AppHeader` / `GlassPanel` 风格与 `data-motion` / `data-theme` 契约，避免新增死链。
4. 后续需要多语言内容时在 `src/i18n` 暴露语言切换并持久化；需要更强可访问性门禁时引入 axe/E2E 并保留本次键盘与响应式断言。
