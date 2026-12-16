# T05R 交付报告 · @blog/markdown 共享 Markdown 阅读包

## 任务与执行环境

- 任务 ID：`task_8f31826855f2`（dispatch `ctx_e2be1e8de23a`，T05R，依赖 T01、T02）
- Orca session：`orca_session_id:388c79d4-5744-41bd-ab69-60240283238e`；Coordinator：`orca_session_id:9c2fb689-b1d9-4ae6-83b1-333c1f2a66f2`
- 模型：`deepseek-v4-flash`（Orca dsh worker / DeepSeek harness；未切换模型，未使用子代理或辅助 Worker）
- 工作区：`A:\Personalsite`，仅新增/修改 `packages/markdown/`；未修改 `apps/web`、`apps/admin`、`server`、`infra`、根 `package.json`、根锁、`.git`、现有服务进程；未运行根安装、未执行 Git 命令、未公开部署、未打印密钥、未写入假内容
- 依赖安装方式：复制 `packages/markdown/` 到独立系统临时目录后在临时目录运行 `pnpm install --ignore-workspace`、typecheck、test、build；包目录内不保留 `node_modules`、`pnpm-lock.yaml`、`dist`

## 实现摘要

仅实现可复用 `@blog/markdown` Vue 3 + TypeScript 包，公开入口严格按 `docs/CORE.md`：具名导出 `MarkdownReader`，props 为 `source: string`、`locale?: 'zh-CN' | 'en' | 'ja'`、`preview?: boolean`，事件 `toc` 传 `{ id, text, level }[]`。

- 安全 Markdown：`markdown-it` 15.1.0，`html: false` 且禁用 HTML 规则；链接白名单仅 `http/https/mailto/tel/相对`；图片白名单仅 `http(s)/相对/base64 光栅 data URL`；危险协议、实体混淆、属性注入与原始 HTML 全部拦截或以文本呈现。
- 稳定标题与 `toc`：Unicode slug（NFKC、保留中英日字母数字），重复与冲突按 `-2`、`-3` 稳定去重；`toc` 挂载与标题变化派发，语言 / 预览切换不重复派发。
- 代码高亮与原文复制：`highlight.js` 11.12.0 core 与语法按围栏语言动态导入；未知语言 / 纯文本保持转义原文；超过 100000 字符跳过高亮；复制从解析记录取原文，`navigator.clipboard` 失败回退 `execCommand`，本地化成功 / 失败反馈与 `aria-live`，2 秒复位。
- LaTeX：行内 `$...$` 与块级 `$$`，避免货币 / 行内代码误判；`katex` 0.18.11 动态导入 JS 与样式字体；`trust: false`、`maxExpand: 1000`、`maxSize: 20`，预拒绝 `\href/\url/\includegraphics/\htmlClass/\htmlId/\htmlStyle/\htmlData`；超长或异常降级可读源码与本地化提示。
- Mermaid：`mermaid` 12.4.1 懒加载；清理 YAML frontmatter 与 `%%{...}%%` 指令；每次渲染重置 `securityLevel: 'strict'`、`htmlLabels: false`、`suppressErrorRendering: true`、`maxTextSize: 12000`、`maxEdges: 160`、`secure` 锁定安全键；应用层限制 12000 字符 / 300 行 / 160 边 / 6 秒超时；XML 解析净化 SVG（移除 script、foreignObject、iframe、image、动画、非 SVG 命名空间、事件属性、外部 href/src、危险 CSS）；净化结果写入 `sandbox=""` 且带 deny-all CSP 的 `srcdoc` iframe；异常 / 超限展开源码面板并显示本地化状态。
- 图片预览：图片 `role="button"` + `tabindex="0"`，点击或 Enter / 空格打开 `role="dialog"`、`aria-modal` 灯箱；焦点移入关闭按钮并锁定滚动；`Escape` / 关闭按钮 / 遮罩关闭并还原焦点；Tab 焦点陷阱。
- 预览隔离：链接渲染为无 `href` 惰性节点，点击取消且不改变 URL / 历史；外部与协议相对图片不生成 `<img>` 请求；本地图片 / 代码 / 公式 / Mermaid 仍可用。
- 深浅主题与中英日文案：跟随 `html[data-theme]`（MutationObserver）或 `prefers-color-scheme`；消费 `@blog/theme` tokens 并自带明暗回退配色；代码配色通过 WCAG AA 对比度测试；三语文案类型完整一致。

## 修改 / 新增文件

全部位于 `packages/markdown/`：

- 包配置与入口：`package.json`、`tsconfig.json`、`tsconfig.build.json`、`vite.config.ts`、`vitest.config.ts`、`README.md`、`HANDOFF.md`
- 源码：`src/index.ts`、`src/types.ts`、`src/env.d.ts`、`src/components/MarkdownReader.vue`、`src/core/markdown.ts`、`src/core/anchors.ts`、`src/core/escape.ts`、`src/core/url.ts`、`src/core/theme.ts`、`src/core/highlight.ts`、`src/core/math.ts`、`src/core/mermaid.ts`、`src/i18n/messages.ts`、`src/styles/markdown.css`
- 接入示例与演示：`examples/ArticleBody.example.vue`、`examples/demo/vite.config.ts`、`examples/demo/index.html`、`examples/demo/src/main.ts`、`examples/demo/src/DemoApp.vue`、`examples/demo/src/samples.ts`、`examples/demo/src/demo.css`、`examples/demo/public/demo-landscape.svg`
- 测试：`tests/setup.ts`、`tests/helpers.ts`、`tests/render.spec.ts`、`tests/security.spec.ts`、`tests/headings-toc.spec.ts`、`tests/code-copy.spec.ts`、`tests/math.spec.ts`、`tests/mermaid.spec.ts`、`tests/image-preview.spec.ts`、`tests/preview-i18n-theme.spec.ts`、`tests/browser/verify.mjs`

未改动：根 `package.json`、根 `pnpm-lock.yaml`、`pnpm-workspace.yaml`、`packages/theme`、其它 Worker 文件。包内无 `node_modules`、锁文件或构建产物。

## 契约变化

- 对 `docs/CORE.md` **无契约变更**；实现其共享包契约（入口、props、`toc` 事件、锚点、安全渲染、预览模式）。
- 新增包 `@blog/markdown@0.1.0`（private，`exports["."]` → `src/index.ts`，`exports["./style.css"]` → `src/styles/markdown.css`，另提供 `dist` 构建脚本）。
- 直接依赖精确锁定：`markdown-it@15.1.0`、`highlight.js@11.12.0`、`katex@0.18.11`、`mermaid@12.4.1`；`peerDependencies.vue = "3.5.47"`（devDependency 同版本）。
  - `katex` 选 0.18.11 以与 Mermaid 12.4.1 的 `^0.18.0` 共享同一版本，避免两套 KaTeX JS/CSS/字体；`highlight.js` 选 11.12.0 而非 11.13.0，避免在根锁更新时触发 `minimumReleaseAge` 24 小时策略新例外（vite / vue-tsc / @vue/language-core 已由根配置豁免）。
- 无 API、数据库迁移、环境变量、路由或服务变更。

## 实际执行命令与结果

均在系统临时目录的隔离副本执行（非仓库根、非包内安装）：

| 命令 | 退出码 | 结果 |
| --- | --- | --- |
| `pnpm install --ignore-workspace --no-frozen-lockfile`（临时目录 `%TEMP%\t05r-final\packages\markdown`，新复制的包） | 0 | 依赖按精确版本安装；临时目录 pnpm 自动生成 `pnpm-workspace.yaml` 仅含与根一致的三条 `minimumReleaseAgeExclude`（不属于交付物） |
| `pnpm run typecheck`（`vue-tsc --noEmit -p tsconfig.json`） | 0 | 0 error；覆盖 src、tests、examples |
| `pnpm run test`（`vitest run`） | 0 | 8 个测试文件、59 项测试全部通过（4.64s） |
| `pnpm run build`（`vite build && vue-tsc -p tsconfig.build.json --emitDeclarationOnly`） | 0 | `dist/index.js` 40.15 kB（gzip 12.95 kB）、`dist/style.css` 15.14 kB、`dist/*.d.ts` 13 个 |
| `node tests/browser/verify.mjs`（临时镜像 `%TEMP%\t05r-verify`，系统 Chrome + playwright-core 1.66.0，Vite 构建 demo） | 0 | 73/73 项检查通过；0 页面异常、0 控制台错误、0 外部请求尝试；10 张截图 |
| 临时 pnpm workspace 消费端验证：`apps/consumer` 依赖 `@blog/markdown: workspace:*`，`pnpm run build`（`vue-tsc --noEmit && vite build`） | 0 | 包名导入成功，SFC 编译通过，产物 CSS 含 `.md-reader` / `.md-code` 规则，类型检查通过 |

测试覆盖要点：真实 DOM 渲染（CommonMark/GFM 结构、源文响应式更新、空源）、恶意输入（原始 HTML / 事件属性 / `javascript:` / `vbscript:` / `file:` / `data:` / 实体与十六进制混淆 / 属性注入 / 含脚本代码围栏）、重复与冲突标题、`toc` 任意初始与更新、代码高亮与剪贴板 / `execCommand` / 失败三条复制路径、原文含 Unicode 与脚本字样、LaTeX 正常与信任命令 / 非法 / 超长降级、Mermaid 指令与 frontmatter 清理、复杂度限制、SVG 净化与 CSP iframe、jsdom 中真实 Mermaid 渲染（SVG 测量 polyfill）与错误降级、图片点击 / Enter / 空格打开、Escape / 按钮 / 遮罩关闭、焦点归还与陷阱、预览链接与远程图片隔离、三语标签、主题属性 / `prefers-color-scheme` / 对比度。浏览器测试额外验证：Mermaid 真实 SVG 布局尺寸与文字、沙箱 iframe 属性与 CSP、剪贴板原文（Windows 系统 CRLF 规范化后比对）、深浅主题计算样式与 Mermaid 重渲染、中英日切换、`?mode=plain/code/math/mermaid` 按需 chunk 加载、恶意 Mermaid 指令 / 外链 / 图片标签零外部请求、原始 HTML 与危险协议、KaTeX 信任命令降级、390px 无横向溢出。

## 证据路径（系统临时目录，未入仓）

- 浏览器验证报告：`C:\Users\lenovo\AppData\Local\Temp\t05r-markdown-evidence\verify-report.json`（73 项断言、按 mode 的懒加载 chunk 清单、外部请求尝试 0）
- 日志：`...\t05r-markdown-evidence\typecheck.log`、`unit-tests.log`、`build.log`、`browser-verify.log`
- 截图（1440×900 与 390×844）：
  - `desktop-1440-light-viewport.png`、`desktop-1440-light-full.png`、`desktop-1440-light-box.png`
  - `desktop-1440-dark-viewport.png`、`desktop-1440-dark-full.png`、`desktop-1440-dark-en-top.png`
  - `desktop-1440-preview-full.png`、`desktop-1440-preview-sample.png`
  - `mobile-390-light-viewport.png`、`mobile-390-light-full.png`
- 临时隔离环境：`%TEMP%\t05r-final`（干净安装 / typecheck / test / build）、`%TEMP%\t05r-verify`（浏览器验证镜像）、`%TEMP%\t05r-integration`（消费端构建）
- 包内文档：`packages/markdown/README.md`（契约、接入示例、安全模型、懒加载、限制）

## 风险与未完成项

1. **未人工查看截图**：当前模型不支持图片输入，未对 10 张截图做视觉审查；功能 / 计算样式 / 布局尺寸 / 横向溢出 / 焦点已由真实 Chrome 断言，但视觉观感（对比、留白、玻璃效果、移动端构图）请 Coordinator 实际打开上述截图或 demo 验收。
2. **未与真实 `apps/web` 页面联调**：T05W 并行修改中；本次仅验证独立 demo 与临时 consumer workspace 构建，未替换 `ArticleBody.vue`、未修改依赖与根锁。
3. **Mermaid 安全依赖版本**：已做指令清理、`secure` 锁定、SVG 净化、CSP + `sandbox=""` 四层隔离并限制复杂度；Mermaid 解析器仍在主线程执行，后续需持续升级 `mermaid` 响应上游漏洞。依赖图标的图表类型中 `<image>` 被有意移除。
4. **标题 id 文档作用域**：同一页面并列多个 `MarkdownReader` 实例可能重复 id；站点一页一个正文实例不受影响。
5. **仅客户端实现**：未实现 SSR 水合；当前 SPA 架构无影响。
6. **浏览器验证范围**：1440×900 与 390×844，未单独跑 768 / 1024 与真实低性能设备；验证基于本机 Chrome，未在 Firefox / Safari 实测。
7. **剪贴板**：依赖安全上下文或 `execCommand`；Chrome 在 Windows 读取剪贴板会将换行规范为 CRLF（复制写入的原文为原样 `\n`）。
8. **依赖策略**：根锁更新时需将 `@blog/markdown` 加入 workspace 依赖并安装；确认根 `minimumReleaseAge` 不拦截 `highlight.js@11.12.0` / `katex@0.18.11`（均早于 24 小时窗口；vite/vue-tsc/@vue/language-core 已有豁免）。

## 后续建议

1. Coordinator 审查 `packages/markdown/` 差异、`README.md` 安全声明与验证报告截图。
2. 在 `apps/web/package.json` 添加 `"@blog/markdown": "workspace:*"` 并更新根锁；T05W 的 `ArticleBody.vue` 直接包一层转发 `source/locale/preview/toc`（可参考 `examples/ArticleBody.example.vue`）。
3. 管理端编辑器实时预览使用 `preview`，先开启 preview 再更新源文；目录使用 `toc` 的 `id/text/level`，正文标题已带稳定去重 `id`。
4. 若后续需要外部图片预览或 SSR，再单独评审代理方案与服务端渲染策略。
