# apps/web · 访客端

个人博客访客应用骨架（T02W）。当前只实现真实可用的功能：站点入口、低调的站点状态（真实健康检查、失败重试与可折叠技术详情）、主题与动效偏好，以及 404 页面。首页插画、Bento 与内容栏目留给 T05；页面不包含虚构文章、开发进度区或未开放栏目入口，也不放失效链接。

## 技术栈

- Vue 3.5.47、Vue Router 4.6.5、Pinia 3.0.4
- Vite 8.4.4、TypeScript 6.0.3、vue-tsc 3.4.2
- Tailwind CSS 4.3.5（`@tailwindcss/vite`）
- 主题 tokens：`@blog/theme`（`workspace:*`），入口 `@blog/theme/tokens.css`
- ESLint 10 + `eslint-plugin-vue` 10 + `typescript-eslint` 8

依赖版本均为精确版本，根锁由 Coordinator 统一维护。

## 目录

```text
apps/web/
  index.html                 首屏前同步解析并写入 data-theme / data-motion，避免主题闪烁
  vite.config.ts             监听 127.0.0.1:5173，代理 /api -> http://127.0.0.1:8080
  src/
    main.ts                  导入 tokens.css 与样式，初始化 Pinia 偏好后挂载
    App.vue                  站点外壳、跳转主内容链接、页头页脚
    api/health.ts            /api/v1/health 客户端（8 秒超时、响应校验）
    components/              公共组件：页头、页脚、背景、图标、主题/动效控件、站点状态面板
    i18n/                    中文文案与预留的 en / ja 文案目录
    router/                  首页 / 与 404 兜底路由
    stores/                  preferences（主题/动效）、health（探活状态）
    styles/main.css          Tailwind 入口、tokens 语义映射、玻璃拟态与响应式样式
    views/                   HomeView、NotFoundView
```

## 运行

在仓库根安装依赖后（Coordinator 统一生成根锁）：

```sh
pnpm --filter @blog/web dev       # http://127.0.0.1:5173
pnpm --filter @blog/web lint
pnpm --filter @blog/web typecheck
pnpm --filter @blog/web build
```

在 Coordinator 尚未生成根锁时，可在本目录临时单独安装（仅用于本地验证，不要提交生成的局部锁或局部 workspace 文件）：

```sh
# 临时把 package.json 中的 @blog/theme 改为 file:../../packages/theme
pnpm install --ignore-workspace
pnpm --ignore-workspace run lint
pnpm --ignore-workspace run typecheck
pnpm --ignore-workspace run build
# 完成后恢复 "@blog/theme": "workspace:*"，删除本目录 pnpm-lock.yaml 与 pnpm-workspace.yaml
```

## 页面内容

- 首屏为面向读者的短签名「慢慢写，认真生活。」与自然简介；不出现搭建进度、接口、探活、偏好设置等工程表述。
- 站内仅有真实可达的目标：品牌回首页、`#status` 站点状态锚点、跳转主内容；404 页面只提供回首页与查看站点状态的内部链接。
- 没有「当前阶段 / 栏目规划」区块、待开放标签或重复的页脚说明；尚未开放的内容不出现入口。
- 页脚只保留品牌标识与版权年份。

## 代理与健康检查

开发服务器监听 `127.0.0.1:5173`，将 `/api` 代理到 `http://127.0.0.1:8080`。前端始终请求同源相对路径 `/api/v1/health`，不读取环境变量，不跨域。

- `200 {status:"UP"}`：低调显示「站点运行正常」与一句说明，「重新检测」为轻量次按钮；接口、HTTP 状态、服务状态、检测时间、响应耗时、请求编号与 `X-Request-Id` 回退值都放在默认折叠的「技术详情」中。
- `503`：显示「站点暂时无法访问」、短说明与主按钮「重试」，错误码、返回信息、请求编号放在可折叠「技术详情」中。
- 其它 HTTP 状态、异常响应体、代理 502、网络失败、8 秒超时：显示「暂时无法确认站点状态」及面向读者的原因说明与「重试」按钮；技术信息同样折叠。
- 「技术详情」使用原生 `<details>` / `<summary>`，默认收起，键盘 Enter / 空格可展开或收起，箭头随展开旋转。
- 「重试 / 重新检测」重新发起真实请求，不复用旧结果；请求带序号，过期响应不会覆盖新状态；`role="status"` 实时区域只播报状态标题与说明。
- 后端不可用时页面会真实展示失败状态并支持重试，不伪造 UP。

## 主题与动效

- `localStorage` 键：`personalsite:theme`（`light` / `dark` / `system`，默认 `system`）、`personalsite:motion`（`on` / `off`，未设置时跟随系统）。
- 解析后的主题写入 `<html data-theme="light|dark">`，`color-scheme` 随 tokens 切换；主题选择支持跨标签页 `storage` 同步。
- 动效默认跟随 `prefers-reduced-motion`：系统要求减少动态效果时 `data-motion="off"`，不运行动画；访客仍可手动开启动效并持久化，这是显式选择。`data-motion="off"` 时应用级动效时长全部归零，装饰光斑、入场渐显与加载旋转都会停止。
- `index.html` 内联脚本在样式加载前解析偏好，重载时不会先闪浅色再切深色。
- 断点与 FOUNDATION 对齐：`48rem`（`md`）、`64rem`（`lg`）；正文 `1rem`，辅助文字最小 `0.875rem`。已核验 360 / 390 / 768 / 1024 / 1440 无横向溢出。
- 主题色、状态色均验证 WCAG 对比度：浅色成功 `5.60+`、危险 `6.35+`、正文 `14.23`、辅助 `6.58+`；深色成功 `11.60+`、危险 `10.69+`、正文 `15.49`、辅助 `10.19+`。

## 国际化

`src/i18n/messages/zh-CN.ts` 是文案键的类型来源；`en.ts` 与 `ja.ts` 通过 `Record<MessageKey, string>` 强制与中文键一致，已为当前界面文案提供英日预留翻译。当前界面固定中文（`<html lang="zh-CN">`），未暴露语言切换入口；后续接入多语言内容时可直接扩展 `src/i18n/index.ts` 的 `locale`。

## 可访问性

- 语义化地标：`header` / `main` / `footer`，单一 `h1`；站点状态区块有视觉隐藏的 `h2` 供读屏定位。
- 首个 Tab 是「跳到主要内容」跳转链接，激活后焦点移动到 `main`。
- 主题为原生单选组（方向键切换），动效为 `role="switch"`（空格/回车切换）；技术详情为原生 `<details>`，焦点环可见；图标均 `aria-hidden`，不替代文字。
- `:focus-visible` 焦点环来自 `@blog/theme/tokens.css` 与应用样式；主按钮高度 44px，轻量按钮 40px。
- 状态不只靠颜色区分：图标、标题与说明同时表达；健康状态使用 `aria-live="polite"`。
- 装饰背景 `aria-hidden`，不拦截指针事件。

## 范围边界

- 不包含文章、碎碎念、音乐、游戏、相册、项目、友链、留言等页面或虚构内容；导航中不出现指向未实现页面的链接。
- 不修改依赖、锁文件、Git 历史、根配置、`packages/theme`、后端或后台目录。
- 真实健康检查联调使用现有 5173 代理与运行中的后端；失败/503/超时状态在浏览器验证中通过临时请求拦截验证，未占用后端端口。
