# T02W 交付报告 · 访客端入口与站点状态（视觉精简迭代）

## 任务与执行环境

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
