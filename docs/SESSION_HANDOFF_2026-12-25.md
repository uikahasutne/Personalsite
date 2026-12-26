# 本轮会话交接（2026-12-25）

## 接续入口

先读本文件、AGENTS.md 和 docs/FOCUS.md，再按用户新任务读取相关代码。旧 HANDOFF 包含大量历史阶段状态，按实时 Git 状态与本文件判断，不要重新开发三个首页原型。

用户最新要求为“部署到公网，并总结此次对话，交给下一个 session 使用”。功能现已部署，本轮结束后等待新任务，不存在已获授权的下一项开发。

## 仓库和部署

- 工作区 A:\Personalsite，PowerShell，分支 main。
- 远端 https://github.com/uikahasutne/Personalsite.git。
- 公网 https://metalpoison.loc.cc，Cloudflare Pages 项目 metalpoison，生产分支 main。
- 本轮部署代码 fc819dd，部署地址 https://a120e590.metalpoison.pages.dev。
- 本交接将以随后独立的文档提交保存并推送，哈希查 git log。文档不改变已上线功能，无需再次部署。
- 用户已有未跟踪文件 VISUAL_REDESIGN_MASTER_PROMPT.md 保留，未加入提交。
- GitHub 提示 5 项依赖告警，1 项 high、4 项 moderate，本轮没有修复。

## 本次对话完成的功能

### 阅读导航自动隐藏

提交 d3d244f 已推送、部署。文章与笔记详情向下滚动时顶部导航滑出淡出，向上或回到顶部恢复。章节目录保留，单独滚动目录不触发隐藏。列表页不变。

新增 readingHeader.ts，修改 Studio.vue、panorama.css。区分桌面 reading-surface 独立滚动和移动端 document 滚动。阈值减少抖动，隐藏后正文占用释放空间，底部布局钳制期间抑制反向误触。尊重关闭动效与减少动态效果，处理 inert、aria-hidden、键盘焦点、菜单和弹窗。

桌面和手机、章节目录、顶部恢复、底部稳定、窗口变化、键盘和减少动效完成回归。Computer Use 验证了本地及公网向下隐藏、向上恢复。

### 学习专注初版

提交 515317a，现已推送并部署。用户要求类似番茄 TODO，侧边提醒、记录学习内容与时间，不锁应用。

- 全站右侧“学习专注”入口，输入学习内容，提供 25、45、60 分钟及 1–180 整数分钟。
- 开始、暂停、继续、提前结束、到时自动保存。完成后可手动开始 5 分钟休息。
- 收起后显示状态与倒计时，到时网页文字提醒，无声音、应用锁定或系统通知。
- 记录内容、起止时间、有效计时间段和完成状态。暂停与休息不计入学习，跨午夜按本地日期分配。
- 历史日期查询与 JSON 导出，没有记录编辑、删除、导入或账号同步。
- 切换栏目、刷新、重新进入恢复计时。关闭网页时没有提醒，返回时按时间戳结算，最多计入设定时长。

### 动态时长调整与扇形统计

提交 fc819dd，现已推送并部署。用户认可初版后要求开始后可加减时间，并为记录增加扇形统计。

- 运行中、暂停时均能增减，默认每次 5 分钟，自定义步长为 1–180 整数分钟。
- 总时长上限为 180 分钟，达到上限后加时禁用。
- 减少超过剩余时间会立即完成，实际学习时间保留。
- 特别注意，缩短至完成时模型会将 minutes 设为实际已用分钟数，因此历史完成记录的 minutes 可为小数。不要假设所有历史数据均为整数。
- 环形扇区统计按所选日期的已保存记录计算，同名学习内容合并，按时间排序。
- 图例显示内容、用时和百分比，点击突出对应扇区，再次点击恢复整体。空日期不绘图。
- 正在进行的本轮完成或提前结束后才纳入图表。使用 SVG，无新依赖。

## 文件和数据

- apps/web/studio/FocusDesk.vue 为全局侧边面板、操作、记录列表、日期查询、导出及多标签同步。
- focusModel.ts 包含 elapsed、startFocus、pauseFocus、resumeFocus、finishFocus、settleFocus、adjustFocus、timeOnDay、studyDistribution。
- focusDatabase.ts 使用真实 IndexedDB 读写事务。
- FocusChart.vue 为扇区统计与图例。
- focusMessages.ts 集中文案，完整中文，英日仅预留入口和部分基础翻译。
- Studio.vue 挂载全局组件，欣赏壁纸时仅隐藏，保持任务存活。
- scripts/focus-model.test.mjs 为 Node 原生逻辑测试。
- docs/FOCUS.md 为使用说明和验证记录。

IndexedDB 数据库 blog-study，仓库 focus，键 state，包含 current、records、notice。单个读写事务内先结算，再修改并保存任务和记录。通过 BroadcastChannel 与定时读取同步多标签页，捕获任务 ID 避免陈旧页面修改另一个页面新建的任务。

没有新增服务端接口、Flyway 迁移或服务端学习数据表。个人记录不发往后端，不进入发布文件。本地预览、公网域名、pages.dev、不同设备及浏览器的数据相互独立。此实现选择已告知用户。清理浏览器存储会丢失记录，JSON 可导出，目前无导入入口。

不得擅自将学习数据上传或公开，不覆盖用户学习记录。公网验收新增一条“上线验收：专注计时”约 18 秒记录，仅在测试浏览器该域名的本地数据库中，不在发布文件里。

## 验证与结果

- node --test scripts/focus-model.test.mjs，9 项通过。覆盖暂停扣除、恢复结算、幂等完成、提前结束、休息排除、非法输入、重复启动、跨午夜、零时长、动态增减、上限和图表汇总。
- pnpm --dir apps/web exec vue-tsc --noEmit -p studio/tsconfig.json，通过。
- pnpm --dir apps/web lint，通过。
- pwsh -NoProfile -File scripts/publish-pages.ps1，本地发布构建通过。既有部分 chunk 超 500 kB 提示保留。
- git diff --check 通过，仅 Windows LF/CRLF 提示。
- 本地真实浏览器一分钟计时，中途暂停约 30 秒，刷新、第二标签页恢复，最终有效 60 秒且仅一条记录。
- JSON 下载后核对两个有效计时间段。休息不增加学习记录，提前结束、跨栏目持续、日期空态、Escape 收起与焦点恢复正常。
- 初版在 360、390、768、1024、1440 宽度检查过。新增图表在 360、390、768、1440 下无横向溢出。
- 实测增加 5 分钟、暂停后减少 2 分钟、刷新恢复 27:48 暂停状态、减少至完成并保留约 12 秒实际用时。
- 统计图同名合并、图例选择取消、空日期切换检查通过。
- 本轮公开发布命令 pwsh -NoProfile -File scripts/publish-pages.ps1 -Publish，成功。脚本备份本地内容，核对首页及 12 个启动资源通过。
- 公网真实浏览器从空记录开始，启动、加时、暂停、减至完成、记录保存、生成 100% 扇区、刷新恢复和图例点击通过，控制台无错误。

## 已知缺口

1. 新统计图这一轮点深色切换后，观察到主题仍为 light，未计为深色视觉通过。初版曾验证深浅色。未定位这次切换未生效原因，不要写为已修复。需要时查 Studio.vue 的 document.startViewTransition、chooseTheme 与实时主题状态。
2. 存储权限拒绝、配额耗尽未人为触发。已有错误提示及重试，仍需专项验证。
3. 没有导入、记录编辑删除、周月统计或跨设备同步。这些不是本轮要求，不主动扩展开发范围。
4. 依赖安全告警和大资源包提示尚未处理。

## 启动与发布

先查进程和端口，下一 session 不假设旧工具会话仍存活。

- 本轮 Vite 在 127.0.0.1:5173，工具会话 57944。启动用 pnpm --dir apps/web dev。
- 既有后端 8080，本地内容 MySQL 13306。需要启动时先查端口，再使用 pwsh -NoProfile -File scripts/local-content.ps1 Start。凭据来自 .env，不打印或提交。
- 构建发布依赖后端真实公开稿件，本轮读到 5 篇，不以假数据代替。
- 仅构建用 pwsh -NoProfile -File scripts/publish-pages.ps1。
- 用户明确授权公开部署后用 pwsh -NoProfile -File scripts/publish-pages.ps1 -Publish，包含备份、构建、Wrangler 发布和公网检查。
- scripts/verify-pages.mjs 等待 20 秒传播，核对首页入口、依赖类型及内容。不要仅凭上传成功声称发布完成。
- 日志 .local/focus-public-deploy.log、.local/focus-adjust-build.log、.local/focus-build.log、.local/reading-header-deploy.log。

## 历史方向与授权

用户偏好中文，直接实现，真实浏览器验收。首页采用海边构图，内页窗边排版，背景可自定义。文章、笔记、生活独立组织。旧三套首页原型已淘汰，不重做。用户不喜欢重液态玻璃和模板感，采用可读的透明面板、克制动画和无交互声音。

保留技术栈及既有业务。未经授权不推送、公开部署、删除数据。本次明确授权部署上述功能和交接文档，不推定为未来永久部署授权。本轮没有使用子代理。

## 2026-12-26 接续记录

已处理上轮深色切换遮挡及存储失败提示，详见 [学习专注验证](FOCUS.md#2026-12-26-本地修复与验收)。新增 scripts/focus-browser.test.mjs，需要先构建本地 Pages 文件。未推送或部署，公网版本仍以部署记录为准。开发模式 Pinia 对完全禁用本地存储的兼容性、依赖告警及大分块提示仍待处理。

## 2026-12-26 阅读记忆

文章和笔记详情打开后自动恢复阅读位置，返回顶部后下次从头读。有效正文锚点优先。ReadingTools.vue 按内容类型和 slug 分开保存，键为 studio:reading:v2:<kind>:<slug>，兼容旧版正文偏移。滚动时每 200 毫秒最多写一次，切到后台、关闭或离开详情时补存。仅当前站点和浏览器有效。

本地 Pages 构建后运行 node --test scripts/reading-browser.test.mjs scripts/focus-browser.test.mjs。测试使用已发布长笔记 network，可用 READING_TEST_SLUG 指定其他长笔记。当前本地公开稿均为笔记，文章详情用同一正文验证。Chrome 1280 和 390 宽度验证关页重开、刷新、更新进度、回到顶部、两类内容独立保存，另测旧进度与明确章节链接。Computer Use 手动验收计算机网络笔记关页重开回到物理层，文章刷新后保持阅读位置。未发布。
