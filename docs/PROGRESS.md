# 进度
2026-12-16 第一阶段执行中。T00 通过，T01 基线见 FOUNDATION，四个 dsh worker-start 均退出 0，ready，待交付审查。Node 24.13.0、pnpm 12.11.2、Maven 3.9.12、JDK 24.0.1。pnpm install --lockfile-only 初始两包成功。MySQL 查询确认 8.0.41、13316、blog_test。五组静态配色对比度 6.58 至 14.23。Docker 未发现，应用、迁移、认证、视觉待验。
2026-12-16 T01I 首轮回报 deepseek-v4-flash。Worker PyYAML 解析通过。Coordinator 核对回环端口、卷、健康命令和 git check-ignore .env .local/test.env 通过。示例非空占位值可绕过必填检查，README 使用 Get-Random，需修订。无 Docker，引入独立 CLI 时 GitHub API 限流、校验和下载超时、Schema 下载重置，容器链路待验。
2026-12-16 T01I ctx_6c1ecca94121。四项敏感值留空，Compose 校验两项数据库密码。Worker 实测 LF/CRLF 临时生成、重跑拒绝覆盖、PyYAML 模拟插值与备份失败路径。Coordinator 核对 application.yml 六变量，改用唯一备份临时名并检查恢复退出码，PowerShell 解析三个示例，模拟 docker 退出 7 和 0、同秒其他临时文件保留通过。无 Docker，真实 config、启动、持久化与恢复未验。
2026-12-16 根 pnpm install 与 pnpm --filter @blog/web 和 @blog/admin 分别运行 lint、typecheck、build 通过。Worker 契约桩 76+53 断言。复核 390/768 访客、360 后台截图与 Computer Use Chrome 桌面，确认访客 502 重试检测时间更新、深浅主题、恢复正常及后台跳转、空表单和真实错误密码。进度文案重复、错误间距与截图标注退回修订。T03 mvn -f server/pom.xml verify 报告 27/27、Worker verify-local.ps1 通过。打包应用真实代理 5173 health 200 UP 带请求编号，5174 login/me ADMIN、logout 204、旧令牌 401。MySQL V1 success=1。停库命令被策略拒绝，改用 node .local/probe.cjs 隔离连接验证 18080 副本 200/503/200 通过。
## 2026-12-16 第一阶段通过 · 7aed084
访客 5173、后台 5174、服务端 8080、MySQL 8.0.41 13316 实际启动。认证迁移证据见上。pnpm install --frozen-lockfile、pnpm lint、pnpm typecheck、pnpm build 退出 0。Computer Use Chrome 复核折叠详情 200 UP、请求编号及空表单提示间距。目视复核 360/390、768、1440，截图见 apps/admin/screenshots 和 docs/evidence/phase1。
T02E 首次发现代理跨域授权，关闭后复测三个端口两来源 GET 与 OPTIONS 共 12 组均无授权头。node .local/e2e-phase1/verify.cjs 退出 0，8 基线与 64 流程检查通过。真实 Chrome 登录、刷新、二次登录、退出及重放拒绝，6 个页面 API 响应零授权头和 Cookie。Docker 运行与恢复留 T11。
最终 T02E ctx_0890f9de4b4f 严格复跑新增 4 项来源检查，12 基线 + 64 浏览器流程全部通过。检查清单已更新。
## 2026-12-16 第二阶段执行中
Orca run_36b19315bc64 四项 worker-start 退出 0，均 ready。验收目标为后台发布后可在访客端中文搜索和阅读，草稿及撤回内容不可见。
2026-12-16 第二阶段基线。node --check scripts/check-core-readiness.mjs 退出 0。在仍运行 V1 的 8080、5173、5174 执行 node scripts/check-core-readiness.mjs 退出 1，6 项访客请求 404，管理端未认证返回 401。T04 切换到新服务后再运行。
2026-12-16 T04 第一次根目录 mvn -f server/pom.xml verify 联合筛选失败（62 项中 1 失败），退回 ctx_c69ef0da0f7d，修改 MATCH 部分匹配语义并新增反例。已核对 server/target/t04-verify-rerun.log，63 项通过含 repackage。在 8080 启动 .local/t04.jar，node scripts/check-core-readiness.mjs 7 项通过。
T05 共享 MarkdownReader 与插画接入。pnpm install --frozen-lockfile、pnpm lint、pnpm typecheck、pnpm --filter @blog/markdown test（59 项）、pnpm build 通过。修正桌面断行后 web lint、typecheck、build 通过。node .local/check-art.cjs 真实 Chrome 390/768/1440 截图见 docs/evidence/phase2。首屏请求 SVG 200，未请求图表与公式库。图表按需包大于 500 kB，最大 elk 约 1.50 MB。原 Worker 的文章交互 189 项基于桩，需 T06E 真实复核。当前 Chrome 正被用户使用，原生 Computer Use 操作留 T06E 复查。
2026-12-16 Computer Use 独立 Chrome 验证首页进入文章、真实空库、雾港%_ 搜索零匹配、后退清除筛选。分类标签归档连续操作时会话中断，待补。T05V 初次截图复核 390/768/1440，发现列表标记和进度条可见性问题。T06A 审查发现同路由参数切换风险。两项均已发原 Worker 复核。
2026-12-16 T05V 首轮 node .local/t05v/verify.cjs 75 项通过。核对 572、573、574 为 DRAFT，报告包含撤回后公开详情和计数 404。代码复制按 Windows 换行归一后逐字符通过。复核实图与 review-before.log，桌面 50% 进度条在页头下方被挡，平板 ul 和 ol 计算样式为 none，仍需追踪可见性修订。
2026-12-16 T06A 自报 328 + 43 检查，含边界模拟 PUT 断连和 401。Coordinator 审查工作台、编辑页、列表、请求客户端及守卫，目视复核手机编辑和桌面管理列表。T05V review-after 复核 768 无序/有序标记及 1440 阅读条位于页头上方，截图已归档。集成运行 pnpm lint、pnpm typecheck、pnpm build 和 node scripts/check-core-readiness.mjs 全部退出 0，图表大分块警告仍有。
T05V 最终复核 80/80 通过，新增实际绘制层级与填充宽度、列表样式检查，数据库复核 632–634 均为草稿。T06A 返修复现 query 导致输入重置，改为多源监听，Worker 报告 37 项守卫与 328 项回归通过。
2026-12-16 T06A 复核 query-hash-guard.cjs 35 项通过，切换 query/hash 和同 ID 前进后退未增加详情 GET。原 T06E 因 Insufficient Balance 中断，按用户要求在同一 dsh 会话重试，已恢复编写 verify.cjs。node scripts/check-core-readiness.mjs 7 项通过。原生 Computer Use 重置后缺少 @oai/cua/tinyskyAlt，改用 Orca 内置浏览器实点分类、标签、归档，均见正确空态。未登录打开 /articles/new 跳转登录并保留 redirect，空提交提示请输入密码。
2026-12-16 第二阶段通过。0f66f8a 上 Worker 执行 node .local/e2e-phase2/verify.cjs 退出 0。Coordinator 核实 170/170、19 张截图总览和数据库，见 evidence/phase2/t06e*。桌面双栏、平板折叠目录、手机锚点与版权换行、深浅主题无可见遮挡。真实发布、搜索、阅读、编辑、撤回及注销 401 通过，658–680 共 23 篇均为草稿，公开 0。仅首次 PUT 断网使用浏览器模拟，size=1 分页在 API 验证。英日运行时未验，导入导出属 T07。
2026-12-16 60b75a5 验收后，0a58e97 接入管理端 Markdown 依赖、FormData/DELETE 与媒体客户端。pnpm install --offline、pnpm --filter @blog/admin lint、typecheck、build 依次成功。新接口待 T07M 联调。run_3c897acacdab 四次新启动均 agent_unconfigured，任务数 0。原 T06E 在线会话成功接受 T07M，已释放的 T06A 无法重开。
第三阶段三项 Claude Code worker-start 均退出 0，随后 Orca 报 needs-input，尚未开始编码。
2026-12-16 Orca 默认模型名触发 HTTP 400。三个旧派发均确认 stopped。保留原 task ID，显式指定 deepseek-flash 重试，三个 worker-start 退出 0，已见实际工具读取规范。未改全局设置。
2026-12-16 4954a7b 媒体 V3。Worker 两次 mvn -f server/pom.xml verify 成功。核对 Surefire XML 为 96 项，94 通过，2 项 Windows 符号链接权限跳过，失败及错误为零。隔离库 V1–V3 success=1，media 0 行。真实 HTTP 使用随机端口。当前 8080 仍为 T04。EXIF 方向未还原，删除失败回滚与并发引用待补。
T07E Worker 报告 pnpm --filter @blog/admin lint、typecheck、build --outDir dist-editor 和 node .local/t07e/verify.cjs 成功。复核报告 123 项通过、导出 162 字节 SHA256 与报告一致、8 张截图桌面双栏与窄屏切换。媒体用桩，另派 T07U。独立 V3 端口 18083 健康 200 UP。
2026-12-16 BotCF 项目配置下 Claude Code 只读探针成功返回 ROADMAP 标题，四个原任务重启退出 0。Orca 报告全屏显示提示后各 Worker 仍有工具执行记录。18083 健康 UP。暂停前 T07U 报告 fatal，不计通过。
T07U node .local/t07-media-review/ui/verify.cjs 69/69 通过，4188 代理 V3 18083，无拦截。复核 5 张截图，伪造图片 400、真实上传 201、重开预览 200、引用冲突 409、去引用删除 204 与公开 404。409 截图处于浮层退场，最终静态呈现留 T07I。SQL 复核 1003、1004 均 DRAFT 且无媒体引用，media 和专用目录均为空。
2026-12-16 V4 运行副本 8080，GET /api/v1/settings 经 8080、5173、5174 均 200、revision=0。node scripts/check-core-readiness.mjs 7 项通过。Orca 内置浏览器实查标题、签名和无文章状态。Coordinator 重跑 mvn -f server/pom.xml verify 退出 0，129 项中 127 通过、2 项符号链接权限跳过。T07A 暂存的 localStorage 桩和旧脚本 404 需移除并复查。
2026-12-16 复核 T07W 7 张截图。35 项浏览器检查针对设置和媒体使用桩，real-probe.log 单独验证 V4 默认品牌、签名、首页与文章导航。未把默认值探针当成跨端非默认主题验收。
2975703 已修正标签可见时重读。Coordinator 修复新增归档脚本 ROOT 和输出位置，node docs/evidence/phase3/t07w/visibility-verify.cjs 7/7 通过，可见性事件与一次设置响应模拟，其余为真实 V4。
2026-12-16 T07I 首轮 128/130，脚本把 Playwright response.status 方法当数值。改为 status() 并检查非空令牌，node .local/t07i/verify.cjs 复跑退出 0，130/130，恢复配置 revision 6。两次 GET 故障通过拦截模拟。复核 12 张截图总览。node .local/t07i/images.cjs 退出 0，真实 V4 上传 201、配置引用删除 409、首页样式、Logo、详情背景与 Markdown 图片加载通过，删除 204、公开文章 404，复核 SQL 草稿 1194、媒体 296 和清理队列无残留，原配置恢复至 revision 8。
移除设置与媒体桩后 node .local/t07i/verify.cjs 130/130 通过，恢复 revision 11。新增 /taxonomy 的受保护路由、导航、三语标题。T07CA 修复 405 后本地隐藏草稿问题，自报 25 项含边界模拟。确认 apps/admin/src 已无 stub、DEMO_SEEDS。管理端 lint、typecheck、build 成功，保留大分块警告。
2026-12-16 T07 最终验收通过。旧 Vite 缓存导致 /taxonomy 404，重启管理端后 node .local/t07ca/live.cjs 69/69，无桩、零本轮残留，目视复核 14 张截图。node .local/t07i/verify.cjs 首次重试出现 401，独立执行 130/130，恢复 revision 14。node .local/t07i/images.cjs 成功，草稿 1522 已撤回，媒体 446 清除，revision 16。T07A 临时模拟脚本曾用真实请求取模拟 URL 返回 404，最终按真实媒体加载与删除验收。pnpm lint、typecheck、build、Markdown 59 测试通过，图表分块警告保留。mvn -f server/pom.xml verify 修正初始值测试后 139 通过，2 Windows 符号链接权限跳过，零失败。
2026-12-16 第四阶段启动，四个 worker-start 退出 0，Claude Code deepseek-v4.1-flash-1214 high。
T07A 最终复核 70/70 通过，已归档 14 张脱敏截图与检查名称。真实只读探针覆盖管理设置、媒体和公开设置，写入使用浏览器契约桩。真实配置保存另见 T07I，真实媒体上传与删除另见 T07U 和图片专项。
T08W/P c0e04be：dist-player 清理后 Coordinator 重跑 pnpm --filter @blog/web lint 退出 0。确认 App 常驻 GlobalPlayer、/music 路由。T08W 测试 112/112，实际归档 32 张截图，复核总览；T08P 32/32，复核手机播放器。均使用接口及媒体边界桩。真实联调和外部音源待验。
V5 已确认迁移 1–5 各成功，Surefire 155 项中 153 通过，2 符号链接权限跳过。本地 V5 的 moments/music/games/albums/photos/projects/profile 直接及 5173 代理 GET 均 200，5174 未认证管理 GET 均 401。仅为空数据和鉴权检查。
T08A 核对真实 V5 27 项、模拟 87 项通过，见 evidence/phase4/t08a.txt。抽查移动和平板布局、桌面相册与音乐截图，主题控件文字受挤，照片实测与布局返修中。原截图含账号显示，未归档。
T08B 离线 verify 160 项，158 通过，2 项 Windows 符号链接跳过。简介写入与删除检查统一解析本地媒体。T08W 多页筛选、深链与重试使用边界数据。Coordinator 修复取消请求清除新请求状态和页内去重，pnpm --filter @blog/web lint、typecheck、build 和 node .local/t08w/verify-pagination.cjs 均退出 0（29/29）。抽查 360px 项目加载更多截图，按钮与页脚分离。
2026-12-18 已恢复隔离 MySQL 13316，启动 t08-profile.jar。Invoke-RestMethod 直连 8080 及 5173、5174 代理 /api/v1/health 均 UP。上轮 review-run.log 104/104，照片 52、相册 66、媒体 804 清理均 204，待核对截图与源码。
T08A 已核对 320 × 180 保存与重开记录、清理响应和三张截图。1024 英文保留分组换行，详见 evidence/phase4/t08a-review。
2026-12-18 14:47 T08I 断线后在原 dispatch 续写。四个本地端口停止监听时预检 7/40，恢复后 Coordinator 执行 node .local/t08i/verify.cjs --preflight 退出 0，40/40，含隔离库身份及 Flyway V5。完整浏览器流程待验。
2026-12-18 20:29 恢复四个服务，在 .local/t08i/coordinator.cjs 副本移除直接文件删除，提前记录创建 ID。首轮修正 originalName，第二轮执行到音乐时 89 项已通过，但等待校验提示超时。脚本保留了有效外链，已改为两项均空再检查。两轮分别删除 7、10 条自建记录，残留检查通过。完整验收待续。
2026-12-19 第四阶段通过。T08I 176/176，重启轮 176/177，后台动态列表等待条件修正后专项通过。详见 evidence/phase4/t08i/README.md。
2026-12-19 V03。Orca Claude Code 项目 BotCF deepseek-v4.1-flash-1214 返回共享演示数据与校验。pnpm lint、pnpm typecheck、pnpm build 通过，仍有大分块提示。pnpm --filter @blog/markdown test 59 通过。单独 pnpm --dir apps/web exec vue-tsc -p studio/tsconfig.json 修正模式索引后通过。node .local/look.cjs 实测 Chrome 360/390/768/1024/1440、深浅、减弱动效、长标题、触摸导航和键盘阅读返回。B 768 返回偏移 31px，预留图宽和推迟一帧定位后 15 组未再报告。A 移除重复列车封面。前后见 .local/a-before.jpg 和 .local/visual/a1440lightlist.jpg。node .local/states.cjs 真实列表 200 空，模拟错误重试、加载空态、图表公式正常。Computer Use 实点 A 重试、浅色、阅读，返回时会话超时。B/C 与返回依 Chrome 自动化。未验证低端真机及非空真实文章。
V04 pnpm --dir apps/web exec eslint studio、pnpm --dir apps/web exec vue-tsc -p studio/tsconfig.json、node .local/d.cjs 通过。Chrome 五宽度触摸、日历筛选、三栏切换、模拟曲播放暂停、弹层阅读不中断。Computer Use 浏览器宿主不可用，未重复原生窗口验证。
V05 pnpm --dir apps/web exec eslint studio、pnpm --dir apps/web exec vue-tsc -p studio/tsconfig.json、pnpm --filter @blog/web build、node .local/home-check.cjs 通过。五档 Chrome 预览检验首页不请求栏目资源、海景开关、栏目独立导航、笔记刷新及阅读、历史返回。Computer Use 宿主不可用且原生 Chrome 最小化，未完成手动复核。

## D 原型 · 文章与海风动效
V06 文章分栏和 V07 海风动效已在 D 实现。pnpm --dir apps/web exec eslint studio、pnpm --dir apps/web exec vue-tsc -p studio/tsconfig.json、node .local/breeze.cjs、node .local/v6.cjs 和 pnpm --filter @blog/web build 通过，构建提示大分块。自动化覆盖 360、390、768、1024、1440 像素。按用户要求停止 Computer Use，动效未做该项复核。

## M1 · 海湾与窗边
2026-12-20，6.2 Sol 辅助访谈初稿、双栏菜单和自动化，主负责人核对修订、实现首页并复核截图。pnpm --dir apps/web exec eslint studio、pnpm --dir apps/web exec vue-tsc -p studio/tsconfig.json、pnpm --filter @blog/web build 通过，构建有大于 500kB 的分块提示。本地 node .local/scene.cjs 验证两稿五档宽度、双主题、导航、简介、动效偏好。node .local/m1flow.cjs 覆盖 1080/390 键盘、触摸、空态、模拟错误重试、长标题、文章分类往返、壁纸和模拟空闲。修复重试失焦后通过。node .local/v6.cjs 旧 D 回归通过。按用户要求未用 Computer Use。未验非空真实 API、低端真机、逐点文字对比度。

## M1 V3–4 · 文章与阅读
2026-12-20。6.2 Sol 协助 ArticleRail、series 与 ReadingTools，主负责人集成并修正分组及窄屏顺序。pnpm --dir apps/web exec eslint studio --fix、pnpm --dir apps/web exec vue-tsc -p studio/tsconfig.json、pnpm --filter @blog/web build 通过，构建有分块超过 500 kB 提示。node .local/writeflow.cjs 双方案 360/390/768/1024/1440 测试版式、查询、系列、正文排版、目录、续读、列表位置恢复与异常状态。node .local/m1writing.cjs 验证桌面及手机菜单分类往返。node .local/article-extra.cjs 验证真实 /api/v1/articles?page=1&size=20 空列表 200、演示月份、Markdown 内容下载、打印 PDF 生成、下一篇和代码显示。均通过。按要求停用 Computer Use，未验非空真实内容、实体手机或纸质打印效果。

## M1 V5 · 笔记书架与知识库
2026-12-20。6.2 Sol 协助关联图与自动化。主负责人实现书架和阅读，修复减少动态下的图谱偏移及目录当前项，复核截图。pnpm --dir apps/web exec eslint studio --fix --max-warnings=0、pnpm --dir apps/web exec vue-tsc -p studio/tsconfig.json、pnpm --filter @blog/web build 通过，存在大于 500kB 分块。node .local/notecheck.cjs 双场景五宽度明暗共 20 组通过，覆盖搜索、状态重载、异常重试和长标题。node .local/note-extra.cjs 通过，覆盖图谱、跳转、专注、筛选、复习题、真实模式空态。按用户要求未使用 Computer Use，非空真实笔记及实体手机未验。

## M1 V6 · 生活与收藏空间
2026-12-20。6.2 Sol 协助相册、收藏及音乐。主负责人完成时间线、足迹、路由和整体验收。pnpm --dir apps/web exec eslint studio --fix --max-warnings=0、pnpm --dir apps/web exec vue-tsc -p studio/tsconfig.json、pnpm --filter @blog/web build 通过，构建提示部分块超过 500 kB。node .local/life.cjs、life-dark.cjs、life-extra.cjs 验证双版五宽度、明暗、长标题、筛选、图库、日记、模拟重试及同一音频跨路由播放。moments、albums、games、settings、music 实测 200，列表为空。node .local/writeflow.cjs、m1writing.cjs、scene.cjs、v6.cjs 回归通过。按用户要求未用 Computer Use，非空真实媒体与真机手势未验。

## M1 V6 · 栏目切换
2026-12-20。pnpm --dir apps/web exec eslint studio --max-warnings=0、pnpm --dir apps/web exec vue-tsc -p studio/tsconfig.json、pnpm --filter @blog/web build 通过，构建有大分块提示。node .local/scene.cjs、node .local/life-extra.cjs 通过，验证五宽度、明暗、跨页音乐及生活接口。node .local/fadeframe.cjs 检查过渡中间帧后改用渐变遮罩。node .local/transition.cjs 覆盖海湾、窗边、旧 D 三栏往返、连续导航和关闭动效。按用户要求未使用 Computer Use，真机及其他浏览器未验。

## M1 V6 · 共享壁纸
2026-12-20。pnpm --dir apps/web exec eslint studio --max-warnings=0、pnpm --dir apps/web exec vue-tsc -p studio/tsconfig.json、pnpm --filter @blog/web build 通过，构建有大分块提示。node .local/scene.cjs、writeflow.cjs、notecheck.cjs、life-extra.cjs 回归通过。node .local/scrollbars.cjs 复现传统滚动条导致 15px 宽度变化，修正后通过。node .local/geometry.cjs 在 360、390、1024、1152、1440 宽度采样 3392 帧，壁纸节点、几何位置、图源和站标文档位置稳定。按用户要求未使用 Computer Use，未测真机或其他浏览器。

## M1 V6 · 栏目动效
2026-12-20。文章、笔记和生活按导航顺序左右淡入，桌面金色下划线跟随移动。首页保留原有淡入淡出。pnpm --dir apps/web exec eslint studio --max-warnings=0、pnpm --dir apps/web exec vue-tsc -p studio/tsconfig.json 和 pnpm --filter @blog/web build 通过，存在大分块提示。node .local/sections.cjs 按导航激活及动画完成状态验证前进、后退、连点、关闭动效和系统减少动态。node .local/geometry.cjs 验证五宽度壁纸稳定，node .local/life-extra.cjs 验证音乐连续播放和生活接口。未使用 Computer Use，未测真机。

## M1 V6 · 动效偏好
Computer Use 在窗边版生活页确认开关原为关闭，开启后切到笔记。Studio.vue 同步同源标签页的动效偏好，调整关闭图标及提示。pnpm --dir apps/web exec eslint studio --max-warnings=0、pnpm --dir apps/web exec vue-tsc -p studio/tsconfig.json、node .local/motion-sync.cjs、node .local/sections.cjs 通过。改后原 Chrome 窗口不可用，双标签页与栏目动画用自动化验证。

## M1 · 统一原型
文章默认画廊、笔记主题索引、生活月份手账，日历可展开。pnpm --dir apps/web exec eslint studio --max-warnings=0、pnpm --dir apps/web exec vue-tsc -p studio/tsconfig.json、node .local/unified.cjs、node .local/sections.cjs 通过。Chrome Computer Use 实测首页进入画廊并返回，动效开启。移动端为模拟宽度。

## M1 V7 · 项目与交流页面
StudioDirectory 接入项目分页、个人资料与站点设置。CommunityDesk 仅演示友链分类、申请预览和临时留言回复。Chrome Computer Use 依次检查项目、关于、更多和留言板。pnpm --dir apps/web exec eslint studio --max-warnings=0、pnpm --dir apps/web exec vue-tsc -p studio/tsconfig.json、pnpm --filter @blog/web build 通过，部分分块超过 500 kB。node .local/v7.cjs 六宽度验证详情、分类、申请校验、留言回复、错误恢复与真实空态。node .local/sections.cjs 与构建并行时未采到一次退出动画，单独复测通过。通过 5196 代理访问本地测试服务 projects、profile、settings 均返回 200，项目列表和个人资料为空。未验证非空真实项目分页和移动真机。

## M1 V8 · 本地工作台
/workbench 复用 5196 原型入口，独立加载工作台样式。6.2 Sol 协助 OverviewDesk 和 DraftDesk。主题使用受限图片和 JSON 配置，通过同源 iframe 预览并向当前浏览器的访客原型同步。Chrome Computer Use 进入工作台，切换窗边和手机预览，取消后恢复桌面，未写用户配置。pnpm --dir apps/web exec eslint studio --max-warnings=0、pnpm --dir apps/web exec vue-tsc -p studio/tsconfig.json、pnpm --filter @blog/web build 通过，部分块超过 500 kB。node .local/v8.cjs 通过，覆盖四宽度、主题冲突、回滚、无效配置、自选图片、Markdown 保存恢复与导入导出。文章、动态、项目、归档经测试 API 均返回 200。node .local/v8extra.cjs 发现切回主题时 iframe 加载时序问题，增加就绪通知后通过，覆盖手机焦点、暗色、粒子、头像、配置导出再导入及折叠侧栏。

## M1 V9 · 搜索、阅读和手机导航
按 Q50、Q53–58 实装。6.2 Sol 协助 MobileNav 和阅读组件。Chrome Computer Use 实测首页打开搜索、输入海风吹过、回车进入文章、打开阅读设置。pnpm --dir apps/web exec eslint studio --max-warnings=0、pnpm --dir apps/web exec vue-tsc -p studio/tsconfig.json、pnpm --filter @blog/web build 通过，仍有大分块提示。node .local/v9.cjs 覆盖 360、390、701、980、1366 宽度，验证四类结果、筛选、键盘与历史、移动底栏收展、目录、字号、桌面全屏。node .local/v9extra.cjs 验证首次动效、主题、长标题、搜索重试、真实文章查询及动态项目 200 空态。node .local/v8extra.cjs 验证主题兼容。node .local/v9note.cjs 用模拟响应验证首屏之外的笔记直达及失败重试，真实库无匹配记录。未测实体手机。

## M1 V9 · 四项交互修正
ArticleRail 以当前文章列表按日计数，支持悬停、轻触和方向键。ReadingTools 将回顶入口移到右下，并共用正文进度。WelcomePage 与 panorama.css 调整落水涟漪和首页防误选。pnpm --dir apps/web exec eslint studio/WelcomePage.vue studio/ReadingTools.vue studio/ArticleRail.vue --fix --max-warnings=0、pnpm --dir apps/web exec vue-tsc -p studio/tsconfig.json、node .local/polish.cjs 通过。独立 Chrome 1280/390 宽度验证日期与发布数、热力图键盘和触控、进度环、回顶、双击防误选、正文可选及关闭动效。检查落水动画中间帧。用户当前 Chrome 窗口另有用途，未切换窗口操作；未测实体手机。

## M1 V10 · 首页署名和手机构图
Q51、64、67、68。主题工作台增加署名字体、间距、边框、简介强调、点击星尘开关和手机垂直焦点。旧配置继承原垂直焦点。仅本机预览。pnpm --dir apps/web exec vue-tsc -p studio/tsconfig.json、变更文件 ESLint、node .local/signature.cjs、node .local/v8extra.cjs 通过。Chrome 验证预览、保存、导入导出和 360px 长文本。Computer Use 浏览器连接不可用，未占用用户窗口，未测实体手机。

## M1 V10 · 唱片、社交入口和栏目顺序
Q37、67、69、71。LifeMusic 播放时默认转动，暂停、缓冲及关闭动效时停止。主题工作台支持五个社交入口、图标、排序、链接目标和五个栏目的顺序。手机同步排序。首页头像停留触发星点。仅本机原型。
pnpm --dir apps/web exec vue-tsc -p studio/tsconfig.json 和 pnpm --dir apps/web exec eslint studio --max-warnings=0 通过。node .local/disctest.cjs 验证 390/1280 演示音频播放、暂停、恢复、开关和减弱动效。node .local/links.cjs、node .local/v8extra.cjs、node .local/signature.cjs 验证预览、配置兼容、链接校验、头像、菜单位置和手机跳转。Computer Use 浏览器连接不可用，使用独立 Chrome 自动化。未测实体手机或在线曲库。

## M1 V10.1 · 首页壁纸、一言和季节
Q1、5、7、40、65。scenery.ts 统一处理主图加勾选预设、每次打开随机、首页轮播、当地时段、深色专用图优先及强调色。Studio 与 panorama.css 在解码后淡入，其他栏目暂停轮播。ThemeDesk、theme、edition 支持本机设置与旧数据，WelcomePage 和 SeaBreeze 支持自填一言、春樱、夏萤、秋叶和冬雪。默认设置不变。未接入视频、远程句源、服务端保存、逐页取色或自动对比度校正。
pnpm --dir apps/web exec vue-tsc -p studio/tsconfig.json、pnpm --dir apps/web exec eslint studio --max-warnings=0、NODE_ENV=development 下 pnpm --dir apps/web exec vite build studio --config vite.config.ts --outDir ../../../.local/scene-dev-101 通过，有大分块提示。独立 Chrome 运行 node .local/scene101.cjs、clock101.cjs、random101.cjs、v8extra.cjs、signature.cjs 通过。覆盖轮播与阅读冻结、颜色变化、换句不移位、指定时钟、冬季、减弱动效、选图范围、深色覆盖及配置兼容。未做实体手机与 Computer Use 人工复核。

## M1 V10.2–10.6 · 2026-12-20

当前交付在 5196 端口的 D 原型及工作台。以下记录更新 [访谈核对基线](VISUAL_AUDIT.md) 对应条目。原正式站点和管理入口保留，工作台不向生产站点发布。

| 版本 | 本轮可用功能与关键文件 | 数据边界和未完成项 |
| --- | --- | --- |
| V10.2 · 5a40e8f | ArticleShelf、EssayPage、art、StudioMarkdown、edition 和共享 Markdown 解析器。默认左文右图，列表与网格可切换。单篇与分类设置、三种页头、相关阅读、四种纸张、字体与透明度。代码窗口支持文件名、折叠、放大和全屏，连续命名代码块形成标签页，提示框识别 TIP、NOTE 和 WARNING。 | API 列表按页获取后去重，热力图和月份基于已取得的所有文章。大库性能及真实非空分页未验证。系列仍用演示数据，缺正式评论、收藏和版本历史。 |
| V10.3 · a1d9a96 | NoteLibrary、NotePage、NoteGraph、notebooks。学习、纸张、动漫、图书馆主题，复习队列、揭晓、自评和双向关联。 | 学习状态和关联仅在本机。缺私人权限、跨设备同步、完整 Obsidian 导入、AI 和全库关系分析。 |
| V10.4 · 5240e58 | LifeAlbum、LifeCollection、LifeHub、LifeJournal、LifeMusic。照片瀑布流和日期整理，日记、随想、足迹、影视与游戏记录，年度筛选、评分、照片、本地播放队列和 LRC 歌词定位。 | 记录存本机，音频和歌词限当前页面会话。无网易云、Bangumi、Steam 同步、全国地图和线上发布。 |
| V10.5 · 271d050 | StudioDirectory、CommunityDesk、directoryContent、localBoard。项目当前页筛选、演示项目历程和关联文章、关于页设备与图册、友链审核预演及留言墙。 | 申请与留言只保存在本机。GitHub 导入、健康检测、正式审核、反垃圾、邮件和 OAuth 待接入。 |
| V10.6 · 5047bab | Workbench、OverviewDesk、ThemeDesk、DraftDesk、ArtDesk。拖动概览模块、栏目与社交入口，保留按钮排序。草稿有分栏、源码、预览、专注、大纲、模板和统计。素材库有缩略图、文件夹、标签、许可、引用保护和封面焦点预览。 | 拖动针对指定列表和模块，尚无任意画布排版。图片存 IndexedDB，封面规则、草稿和布局在当前浏览器。尚未接入正式后台版本发布、跨设备素材管理、Word 导入、CDN 或定时任务。 |

### 体验与验证

- 在 /workbench?tab=covers 选择演示文章，导入图片并保存，再选全宽横幅、调整焦点、应用到本机文章，点击查看文章。/workbench?tab=media 可查看图片引用。代码示例见 /d/articles?post=markdown-render-pipeline，在代码围栏的语言后添加 `title="language.ts"` 可显示文件名。
- [文章纸张](evidence/visual/v106/reading102.jpg) · [代码窗口](evidence/visual/v106/code102.jpg) · [笔记桌面](evidence/visual/v106/note103-1366.jpg) · [笔记手机](evidence/visual/v106/note103-360.jpg) · [歌词](evidence/visual/v106/music1041280.jpg) · [项目](evidence/visual/v106/v105360project.jpg) · [封面工作台](evidence/visual/v106/covers106.jpg)
- pnpm --dir apps/web exec vue-tsc -p studio/tsconfig.json、pnpm --dir apps/web exec eslint studio --max-warnings=0、pnpm --filter @blog/markdown typecheck、pnpm --filter @blog/markdown test（8 个文件、60 项）、pnpm --filter @blog/web build、NODE_ENV=development 下 pnpm --dir apps/web exec vite build studio --config vite.config.ts --outDir ../../../.local/studio-106-final 通过。构建仍有大于 500 kB 的分块提示。
- 使用现有 .local/v7-api.ps1 启动隔离 MySQL 13316/blog_test 和本机 API 8080。node .local/api106.cjs 通过，/api/v1 下 articles、moments、archives、projects、profile、settings、albums、games、music 均返回 200。文章、项目等为空，未写入业务数据。
- 独立 Chrome 的本机脚本逐一执行通过。命令为 node .local/文件名.cjs，文件名为 art106、write106、notes103、life104、community105、extra105、api106、v9、audit-polish、links、v8extra、width106。最后一项覆盖 360、390、768、1024、1440 宽度的五个工作台入口和代码阅读，确认无页面横向溢出及桌面代码全屏进出。脚本不随仓库提交。Computer Use 浏览器连接不可用，未验收实体手机。
