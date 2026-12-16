# @blog/markdown

`packages/markdown/` 下的可复用 Vue 3 + TypeScript Markdown 阅读组件，实现 `docs/CORE.md` 的共享渲染契约：安全 Markdown、稳定去重标题锚点与 `toc`、代码高亮与原文复制、LaTeX、隔离的 Mermaid、图片键盘放大关闭、深浅主题和中 / 英 / 日文案。本包不修改 `apps/web`、根锁、Git 或服务进程。

## 公开入口（CORE 契约）

```ts
import { MarkdownReader } from '@blog/markdown';
import type { MarkdownLocale, TocEntry, MarkdownReaderProps } from '@blog/markdown';
```

| 名称 | 说明 |
| --- | --- |
| `MarkdownReader` | 具名导出的 Vue 组件 |
| props `source: string` | 原始 Markdown；始终按安全文本解析，不执行原始 HTML |
| props `locale?: 'zh-CN' \| 'en' \| 'ja'` | 界面文案，默认 `zh-CN`；未知值回退 `zh-CN` |
| props `preview?: boolean` | 编辑器实时预览模式，默认 `false` |
| 事件 `toc` | 传入 `{ id: string; text: string; level: number }[]`；首屏挂载与标题变化时触发，仅语言 / 预览切换时不重复触发 |

其他导出仅为上述类型；内部实现位于 `src/core/*`，不承诺稳定 API。CSS 通过组件 SFC 自动注入，包也导出 `@blog/markdown/style.css`（`src/styles/markdown.css`）供独立构建使用。

## 接入示例

`examples/ArticleBody.example.vue` 是与 T05W `ArticleBody.vue` 契约一致的包装（同名 props 与 `toc` 转发）：

```vue
<script setup lang="ts">
import { MarkdownReader, type MarkdownLocale, type TocEntry } from '@blog/markdown';

const props = withDefaults(
  defineProps<{ source: string; locale?: MarkdownLocale; preview?: boolean }>(),
  { locale: 'zh-CN', preview: false },
);
const emit = defineEmits<{ (event: 'toc', toc: TocEntry[]): void }>();
</script>

<template>
  <MarkdownReader
    :source="props.source"
    :locale="props.locale"
    :preview="props.preview"
    @toc="emit('toc', $event)"
  />
</template>
```

接入步骤（由 Coordinator 统一执行）：

1. 在 `apps/web/package.json` 添加 `"@blog/markdown": "workspace:*"`（与 `@blog/theme` 一致），由 Coordinator 更新根锁；不要在包内提交 `pnpm-lock.yaml` 或 `node_modules`。
2. T05W 的 `ArticleBody.vue` 导入 `MarkdownReader`（或示例包装），用 `toc` 渲染目录并用 `id` 做锚点跳转。
3. 主题：`apps/web` 已把解析后的 `light` / `dark` 写到 `html[data-theme]`，组件通过 `MutationObserver` 跟随并设置 `data-md-theme`；独立使用时若无 `data-theme` 则回退 `prefers-color-scheme`。
4. 语言：页面 `locale` 直接传入 `zh-CN` / `en` / `ja`。
5. 管理端实时预览：传 `preview`，先开启 preview 再更新 `source`，避免编辑过程中短暂渲染外部资源。

消费方式为 Vite 源码入口（`exports["."]` 指向 `src/index.ts`），`apps/web` 的 `@vitejs/plugin-vue` 会编译 SFC 并注入样式；`pnpm --filter @blog/markdown build` 也可生成 `dist/index.js` + `dist/style.css` + `.d.ts`（构建产物不入库，使用 dist 时需同时引入 `@blog/markdown/style.css`）。

## 独立示例与验证

```sh
# 在 packages/markdown 目录、已安装依赖的前提下（见“测试”）
pnpm demo            # http://127.0.0.1:4178，支持 ?mode=full|plain|code|math|mermaid
pnpm test:browser    # 构建 examples/demo 到系统临时目录，用本机 Chrome/Edge 验证并截图
```

`examples/demo` 包含可编辑源文、目录、主题 / 语言 / 预览开关；`?mode=` 用于验证按需加载。

## 功能与安全模型

- **Markdown**：`markdown-it` 15.1.0，`html: false` 且禁用 `html_block` / `html_inline`；表格、删除线、围栏代码、引用、列表、自动链接（`linkify: true`，按 markdown-it 15 默认不模糊链接裸域名）。原始 HTML 与脚本只作为转义文本显示。
- **链接**：只允许 `http:`、`https:`、`mailto:`、`tel:` 与相对地址；`javascript:`、`vbscript:`、`data:`、`file:`、`blob:` 等（含 HTML 实体、大小写、控制字符混淆）被拒绝且不生成锚点。外部链接 `target="_blank" rel="noopener noreferrer nofollow"`；相对链接同页打开。
- **图片**：只允许 `http(s)`、相对地址与 `data:image/(png|jpeg|gif|webp|avif);base64,...`；SVG / HTML data URL 与危险协议被替换为可读占位文案。正常模式加 `loading="lazy"`、`decoding="async"`、`referrerpolicy="no-referrer"`。
- **预览模式**：链接渲染为无 `href` 的惰性节点（`aria-disabled`、`data-md-inert-link`），点击被取消，不改变 URL / 历史；外部与协议相对图片替换为占位文案且不产生请求；相对 / data 图片、代码高亮、公式与 Mermaid（隔离渲染）仍可用；`preview` 切换即重新渲染且不重复派发 `toc`。
- **标题与目录**：Unicode 感知 slug（NFKC、小写、保留字母 / 数字 / 组合标记、空白 / `-` / `_` 归一为 `-`、去标点），空标题回退 `section`，重复与冲突按 `-2`、`-3` 稳定递增；`toc` 文本取自行内 token 纯文本（含代码、强调、图片 alt、实体）。锚点 id 为文档内作用域，同一页面只渲染一个 `MarkdownReader` 可避免跨实例重复 id。
- **代码**：围栏代码按语言懒加载 `highlight.js` core 与对应语法（`ts/js/html/c++` 等别名映射；未知语言或纯文本保持转义原文）；大于 100000 字符的代码块跳过高亮以防卡顿；复制按钮从解析记录读取**原文**（仅去掉围栏语法附加的末尾换行），优先 `navigator.clipboard.writeText`，失败回退 `textarea + execCommand`，成功 / 失败有本地化文案与 `aria-live` 播报，2 秒后复位；复制的换行在 Windows 剪贴板读取时可能被系统规范为 CRLF。
- **LaTeX**：`$...$` 行内与 `$$` 块级；货币写法（如 `$5 and $10`）与行内代码不误判；KaTeX 0.18.11（与 Mermaid 共享同一版本，避免重复打包）按需加载 JS 与样式 / 字体；`trust: false`、`maxExpand: 1000`、`maxSize: 20`，并预拒绝 `\href`、`\url`、`\includegraphics`、`\htmlClass`、`\htmlId`、`\htmlStyle`、`\htmlData`（转义反斜杠不误判）；公式超过 4000 字符或渲染异常时显示可读源码与本地化提示。
- **Mermaid**：懒加载 `mermaid` 12.4.1；四层隔离：
  1. **源码清理**：移除顶部 YAML frontmatter 与所有 `%%{...}%%` 指令（含跨行 / 畸形行），不让指令改写 `securityLevel`、`htmlLabels`、`themeVariables` 等；
  2. **不可放宽配置**：每次渲染前重新 `initialize`，`securityLevel: 'strict'`、`htmlLabels: false`、`startOnLoad: false`、`suppressErrorRendering: true`、`maxTextSize: 12000`、`maxEdges: 160`、`logLevel: 'fatal'`，并把安全相关键列入 `secure`；另在应用层限制源码 ≤ 12000 字符、≤ 300 行、箭头数 ≤ 160，以及 6 秒超时；
  3. **SVG 净化**：`DOMParser` XML 解析后移除 `script`、`foreignObject`、`iframe`、`object`、`embed`、`image`、动画 / `set`、非 SVG 命名空间元素，解包 `<a>`，删除 `on*` 事件属性、外部 `href`/`xlink:href`（仅保留 `#fragment`）、`src` 等加载属性；CSS 去除 `@import`、`@font-face`、`expression()`、`javascript:`、`behavior`、`-moz-binding` 与非 `#` 的 `url()`；解析失败或根不是 `<svg>` 时降级；
  4. **沙箱 iframe**：净化后的 SVG 写入 `<iframe sandbox="">`（无脚本、无同源权限）的 `srcdoc`，文档带 CSP `default-src 'none'; style-src 'unsafe-inline'; img-src data:; font-src 'none'; ...` 与 `referrerpolicy="no-referrer"`；iframe 按 SVG 宽高比响应式布局，极端比例在 iframe 内滚动。
  任意步骤失败 / 超限时显示本地化错误状态，自动展开 `<details>` 展示原始源码（原文仍转义），不注入 Mermaid 错误 SVG。由于主动移除 `<image>`，依赖图标图片的图表类型（如部分 architecture 图标）只显示其余图形。
- **图片放大**：图片带 `role="button"`、`tabindex="0"`、`aria-haspopup="dialog"` 与本地化标签；点击或聚焦后按 Enter / 空格打开 Teleport 到 `body` 的模态对话框（`role="dialog"`、`aria-modal="true"`）；打开时焦点移到关闭按钮并锁定页面滚动；`Escape`、关闭按钮或点击遮罩关闭并把焦点还给触发图片；`Tab` 焦点被限制在对话框内。关闭按钮使用内联 SVG 图标，无 Emoji。
- **主题与文案**：`.md-reader` 优先消费 `@blog/theme` tokens（`--ink/--muted/--accent/--on-accent/--edge/--paper/--glass/--title/--body/--mono/--radius/--duration`），缺省时使用独立明暗配色；代码 token 配色在 `tests/preview-i18n-theme.spec.ts` 中校验 WCAG AA ≥ 4.5:1；尊重 `data-motion="off"` 与 `prefers-reduced-motion`。三语文案见 `src/i18n/messages.ts`（类型确保键一致）。

## 懒加载与依赖

直接依赖全部锁定精确版本，`vue` 仅作为精确 peer（devDependency 同版本用于本地测试）：

| 包 | 版本 | 加载时机 |
| --- | --- | --- |
| `markdown-it` | 15.1.0 | 随组件入口同步加载（核心解析器） |
| `highlight.js` | 11.12.0 | 首个支持语言的围栏代码块出现时；每种语言单独动态导入；超过 100000 字符不加载 |
| `katex` | 0.18.11 | 首个公式出现时动态导入 JS 与 `katex.min.css`（字体同源懒加载） |
| `mermaid` | 12.4.1 | 首个 `mermaid` 围栏出现时动态导入 |
| `vue`（peer） | 3.5.47 | 宿主提供 |

版本取舍：`katex` 选择 0.18.11 以同时满足 Mermaid 12.4.1 的 `^0.18.0` 依赖，避免两套 KaTeX JS / CSS / 字体重复；`highlight.js` 选择 11.12.0 而非 11.13.0，因为 11.13.0 在本次执行时仍在仓库 pnpm `minimumReleaseAge` 24 小时策略窗口内，避免 Coordinator 更新根锁时新增例外。Vite 构建实测：代码高亮、KaTeX、Mermaid 均形成独立动态 chunk；`tests/browser/verify.mjs` 按 mode 验证了按需加载。

## 测试与证据

TypeScript 6.0.3、`vue-tsc` 3.4.2、Vite 8.4.4、Vitest 5.1.2、jsdom 31.3.0、playwright-core 1.66.0（驱动本机 Chrome，不下载浏览器）。

在隔离临时目录执行（不在根运行安装、不在包内保留 `node_modules` / 局部锁）：

```sh
# 将 packages/markdown 复制到独立临时目录后：
pnpm install --ignore-workspace --no-frozen-lockfile
pnpm run typecheck    # vue-tsc --noEmit -p tsconfig.json
pnpm run test         # vitest run
pnpm run build        # vite build + vue-tsc 生成 dist 与 .d.ts
pnpm test:browser     # 真实 Chrome：examples/demo 构建 + 73 项检查 + 截图
```

本次交付的实测结果：

- 隔离安装退出 0（全部使用精确版本；临时目录内 pnpm 自动生成的 `pnpm-workspace.yaml` 仅含 `minimumReleaseAgeExclude` 三条（与根配置一致），不属于交付物）。
- `typecheck` 退出 0。
- `test` 退出 0：8 个测试文件、59 项测试全部通过（真实 DOM 渲染、恶意输入 / 危险协议、重复标题与 toc、代码高亮与三种复制路径、LaTeX / 信任命令降级、Mermaid 源码清理 / SVG 净化 / iframe 沙箱 / 失败降级、图片键盘与焦点、预览隔离、三语与主题对比度）。
- `build` 退出 0：`dist/index.js` 40.15 kB（gzip 12.95 kB）+ `dist/style.css` 15.14 kB + 声明文件。
- `test:browser` 退出 0：73/73 项通过，0 页面异常、0 控制台错误、0 外部请求尝试；截图 10 张（1440×900 浅色 / 深色 / 图片放大 / 预览 / 示例，390×844 移动端）。证据位于系统临时目录 `C:\Users\lenovo\AppData\Local\Temp\t05r-markdown-evidence\`（`verify-report.json`、`*.png`、日志），不提交进仓库。
- 另在临时 pnpm workspace 建立 `apps/consumer`（`@blog/markdown: workspace:*`），`vue-tsc --noEmit && vite build` 退出 0，确认按包名导入时 SFC 与样式自动进入消费端构建。

> 视觉限制：本 Worker 模型不支持读取图片，未对截图做人工视觉审查；布局与交互仅通过浏览器 DOM / 计算样式 / 溢出与焦点断言验证。请 Coordinator 查看上述截图完成视觉验收。

## 文件地图

- `src/index.ts`、`src/types.ts`、`src/env.d.ts`：公开入口与类型。
- `src/components/MarkdownReader.vue`：组件、主题跟随、水合、复制、图片放大对话框与事件委托。
- `src/core/markdown.ts`：markdown-it 配置、标题 / 数学规则、自定义渲染器与渲染状态。
- `src/core/anchors.ts`、`escape.ts`、`url.ts`、`theme.ts`：锚点、转义、URL 白名单、主题探测。
- `src/core/highlight.ts`、`math.ts`、`mermaid.ts`：三个懒加载子系统与 Mermaid 隔离实现。
- `src/i18n/messages.ts`：zh-CN / en / ja 文案。
- `src/styles/markdown.css`：组件与灯箱样式、明暗代码配色。
- `examples/ArticleBody.example.vue`、`examples/demo/`：接入示例与可运行演示。
- `tests/*.spec.ts`、`tests/browser/verify.mjs`：单元 / 组件测试与真实浏览器验证脚本。

## 已知限制与风险

- 组件为客户端设计（依赖 `document` / `Teleport` / 动态导入）；未实现 SSR 水合，当前站点为 SPA 不受影响。
- 标题 id 以文档为作用域，同一页面并列渲染多个实例可能产生重复 id。
- Mermaid 解析器本身仍在主线程执行；隔离层消除了指令覆写、脚本 / 事件 / 外部请求与 UI 注入，但 Mermaid 新漏洞仍应通过升级依赖响应；`<image>` 图标被有意移除。
- 预览模式阻止外部图片与所有链接导航；若管理端希望预览外部图片，需要另行提供受控代理，当前按 CORE 不做外部请求。
- 剪贴板依赖安全上下文或旧式 `execCommand`；两者均不可用时显示本地化“复制失败”，原文仍可选择复制。
- 纯文本裸域名不会自动链接（markdown-it 15 默认行为）；显式 `<https://...>` 与 `https://...` 会自动链接。
- 未在真实 `apps/web` 页面联调（T05W 并行修改中）；浏览器验证覆盖 1440×900 与 390×844，未单独验证 768 / 1024 宽度与真实低性能设备。
