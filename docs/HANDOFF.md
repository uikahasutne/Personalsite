# 交接与恢复
最新会话交接见 [SESSION_HANDOFF_2026-12-25.md](SESSION_HANDOFF_2026-12-25.md)，涵盖阅读导航自动隐藏、学习专注、动态时长、统计图和最新公网部署。请优先阅读，再核对以下历史状态。
新会话先读 AGENTS、角色规范、TASKS、PROGRESS、DECISIONS，再按当前任务读取相关 PRD、设计、架构和验收条目。核对 Git 状态，不假设旧会话仍可用。
交接模板：当前阶段 / 任务 ID / 所有者 / 分支或工作区 / 已修改文件 / 接口契约 / 已执行命令及结果 / 未解决问题 / 下一步 / 需用户确认事项。
初始状态：尚未启动实现，无代码或测试结果。
2026-12-16 第一阶段 main，Orca run_5d6cfa6c8da0。先查 orchestration worker-list --environment local --run run_5d6cfa6c8da0 和 git status，避免重复派发。见 TASKS、jobs、FOUNDATION、PROGRESS。Coordinator 负责根文件、packages/theme、docs。隔离库已启动，凭据仅在忽略目录 .local，重启使用 mysqld --no-defaults --datadir=A:\Personalsite\.local\mysql --bind-address=127.0.0.1 --port=13316 --mysqlx=OFF，勿再次初始化。收件后逐包审查、锁定依赖并集成，阶段二未开放。
Orca structured dsh 回执 ready，T02W ctx_6ef1fff79892、T02A ctx_d88f811a7dcc、T03 ctx_17f5dfc8c1c7、T01I ctx_221009a29fe3。详见 .local/dispatch。
T01I 首轮交付未提交。沿用 ctx_221009a29fe3 返修，复核安全初始化与备份失败路径后再合入。
T01I 返修 ctx_6c1ecca94121 已审查合入。后续按 infra/README.md 在 Docker 环境验证，勿将 13316 隔离库结果计为 Compose 验收。
2026-12-16 2eee35d 为前后台初版，0fd55f2 为后端。服务端 8080 PID 37204，Vite 5173、5174，重启前核对端口。T02W/A 修订中，待收 T02E，补根 README、审查新差异及最终浏览器检查。
T02E ctx_8a97c432295e 已派发。根 README 已补启动说明，Compose 路径待实测。
2026-12-16 第一阶段验收通过。见 PROGRESS 和 docs/evidence/phase1。第二阶段按 CORE 和 jobs 各包审查 V2 不改 V1，接入 MarkdownReader、--home-art，统一根锁后启动 T06。8080 仍是 V1，后端交付后需切换。
当前运行 run_36b19315bc64。T04 ctx_00cb70655b72，T05W ctx_3175366ab15a，T05R ctx_e2be1e8de23a，T05I ctx_41c3536b2c16。回执 .local/phase2-dispatch，恢复先查 worker-list --environment local --run run_36b19315bc64 和 Git 差异，避免重复派发。
最新用户目标为完成第二阶段并在验收通过后直接开始第三阶段，不需再次确认。Orca 汇报时继续按 T04、T05 的各包审查、接线、T06A、T06E 顺序执行，详见 PHASE2-CHECKS。第三阶段 T07 在发布搜索阅读闭环通过后按 ROADMAP 和 PRD 拆分编辑器、媒体、配置和管理，保留导入导出与真实持久化。
当前 T06A ctx_551dd1df7f9d（run_36b19315bc64）开发中。8080 为新版 PID 10488，运行 .local/t04.jar，原 PID 37204 已停。前后台 5173/5174。待审查后派发 docs/jobs/T06E.md，保留真实发布、阅读、撤回与 Computer Use 证据。第二阶段通过后直接开始第三阶段。
当前 Orca run_36b19315bc64。T06A ctx_551dd1df7f9d 需审查未保存切换保护；T05V ctx_9c4bca9197d3 需核对 .local/t05v/verify.log 的代码复制、进度、锚点与列表样式。两者交付后运行最新检查并合入，派发 T06E。
T05V 原 ctx_9c4bca9197d3 已结束，续修 ctx_cf5768f81508。初版检查名见 docs/evidence/phase2/reader-75.txt。T06A 注意查看同路由修订的后继 dispatch，两个任务均完成后再集成。
T06E 已派发 ctx_701cc989b91b，勿重复启动。T06A 同路由 query/hash 改动需核实 watch 未重置表单。待所有关联 Worker 稳定后复核 T06E、原生界面和令牌撤销，不可提前宣布阶段通过。
T05V 80 项已核对，T06A ctx_bb14215d6e15 已完成，若续报 ctx_ad095eb9484e 有改动再审。接续 T06E ctx_701cc989b91b，验收成功后直接启动 T07。
2026-12-16 同一 T06E ctx_701cc989b91b 已重试，消息 msg_a61ce3c006d4。其他账号测试已结束，允许末尾真实撤销。需检查 .local/e2e-phase2/ 结果、失败记录、脱敏截图及本轮草稿状态。阶段通过后更新五份记录，按 BACKOFFICE 先接入管理端共享依赖和媒体客户端，再并发 T07M/E/A/W，最后串行 T07S 与 T07C。
2026-12-16 T06E 通过。报告 .local/e2e-phase2/verify-report.json，保留测试草稿。第三阶段基于 BACKOFFICE，服务仍运行 .local/t04.jar，后续切换需先确认进程和隔离库。
2026-12-16 最新 T07M 在 run_36b19315bc64，dispatch ctx_32aa42c85b66，task_ece4ab567db1。新 run_3c897acacdab 为空。dsh 新启动不可用时，利用 Worker 完成后仍在线的会话依次派发，不更换模型。若恢复启动器，先核实无同名活动任务再按 docs/jobs/T07E.md、T07A.md、T07W.md 并行。
2026-12-16 最新 run_3c897acacdab 已有 Claude Code T07E ctx_5065c8a20987、T07A ctx_7d24487319c5、T07W ctx_9eeb34394ed6。禁止重复派发。Orca 实际启动参数为 deepseek-v4.1-flash-1214[1m]，各终端需本人处理 Bypass Permissions 提示，模型响应未核实。若选择退出，改普通权限模式后按原任务恢复。T07M 仍在原 run，避免重复写 V3。
最新有效派发 run_3c897acacdab 下 T07E ctx_c7987468097b、T07A ctx_eb2f367c47c8、T07W ctx_14e1e94d756b。后续沿用 --agent claude --model deepseek-flash --effort high。T07M 仍为 ctx_32aa42c85b66。
T07M 已结束。server 由 T07S 独占，run_3c897acacdab 下 ctx_fdfdf236d1b9，Claude Code deepseek-flash。检查 V4、配置导入保存、删除补偿、并发和迁移。T07I 前需切换服务副本并验证前后台代理，勿操作 3306。
T07U 仅测试，见 jobs/T07U.md。V3 独立副本 .local/t07-media-review/service.jar，PID 24068，127.0.0.1:18083，Flyway 关闭以避开 V4 迁移，独立 media 目录。T07U 完成核对清理后确认进程身份并关闭该副本，保留原 8080。
2026-12-16 19:00 用户恢复开发。原 run_3c897acacdab 同任务续派 T07S ctx_29e57c546ee8、T07U ctx_00eee4966422、T07A ctx_a47aa9608a94、T07W ctx_0b41f4e935aa。仅使用 BotCF deepseek，Claude Code --model deepseek-v4.1-flash-1214 --effort high。项目本地设置已在 Git 本地排除，勿打印或提交凭据。
T07U 已复核并关闭专用 18083 PID 24068，原 8080 健康 UP。V4 已在隔离库应用，T07I 须用新服务复测。
2026-12-16 20:23 旧 T04 已关闭，.local/t07-v4.jar PID 20344 服务 8080，媒体 .local/media，隔离 13316。新验收在 T07CB、T07CA、T07A、T07W 合入后换新 jar，检查 T07I 脚本后执行并核实配置恢复。T07CB 与 T07I 分别 ctx_5dfbbdce8501、ctx_32fff44f3b77。T07A 已要求去除业务桩。用户要求第三阶段验收通过即启动第四阶段，契约草案 FEATURES.md。
T07W 续修 ctx_b4e0e475cf58。T07I 还需补非默认图片、文章详情的真实展示。T07A 仍需确认设置及媒体桩清除后再合入。
T07CA 与 T07A 文件范围已拆分。两者交付后 Coordinator 必须接线 /taxonomy 到 TaxonomyView.vue、管理导航与三语 meta，补真实内容管理 UI 验收。
T07I 使用 Coordinator 修订后的 .local/t07i/verify.cjs；勿用未修正的 response.status。合入最终管理界面后再跑，必要时更新选择器，不降断言。T07I 图片专项脚本 .local/t07i/images.cjs。
T07CA 真实验收脚本派发 ctx_85a1032d69e1，worker-show 已确认 input_accepted，避免重复派发。T07CB 交付后切换 8080 并在隔离库执行 .local/t07ca/live.cjs，仍需真实删除、分类标签 CRUD、权限和视觉复核。
第三阶段已验收。8080 PID 47560 .local/t07cb-review.jar 与 server/src/main 一致；5174 PID 26052；13316/blog_test V4。旧 20344 与 36444 已停。T08 仅用 BotCF deepseek-v4.1-flash-1214，见 FEATURES 与 jobs/T08*.md。
T08 run_3d6a1ef307c8，T08A ctx_5e4a2f677c63、T08B ctx_7673a04ac60d、T08P ctx_1e61bd1b0358、T08W ctx_dfafb582b2d3。T07A 仅收尾临时证据，勿重复启动。
T08W 原分支已合入，GamesView/ProjectsView/AlbumsView 分页续修 ctx_38a3dc5c903f。T08I 验证真实后端、播放器跨路由和后台数据持久化。
V5 8080 PID 8868 使用 .local/t08-v5.jar，已关闭 47560。T08B 修复后需重新切换。T08I ctx_a48ce9766da6 仅预检，待各模块交接后执行真实集成。
T08A 续修 ctx_fa57b4dea386，待复核宽度与真实照片保存。T08I 完整模式避免与其他写入测试并发。
已复制最新后端至 .local/t08-profile.jar，待 T08A 停止写入后再替换 8080 的旧 V5 进程，保持隔离库和 .local/media。T08I 需在新进程健康后独占执行并复核清理及截图。
2026-12-18 运行进程更新为 MySQL 13684、后端 3956、管理端 29552、访客端 1912。重启前先核对实际端口和命令。已完成新版 jar 切换，待 T08A 复核后独占执行 T08I。
T08A 已结束写入，T08I ctx_cdea030eddea 交付后可独占联调。
2026-12-18 14:47 管理端 24400，访客端 41136，隔离库 40004，后端 19324。若四端口均空闲可用 .local/restart-v5.ps1 恢复，再执行 T08I --preflight。完整模式待 Worker 补全并审查后运行。
续跑只用 .local/t08i/coordinator.cjs，勿并行运行 verify.cjs。T08I-live 独占写入，最多三轮，核查 live.json 的 fatal、failed、restore 和 cleanup。20:26 重新启动后管理端 33192、访客端 15828、MySQL 18104、后端 1912。
2026-12-19 第四阶段通过，见 evidence/phase4/t08i。管理端 37864、访客端 13828、隔离库 37288、后端 34436，恢复前复核端口。历史重启脚本绑定旧 PID，勿直接复用。下一阶段 T09/T10，继续 Claude Code + BotCF deepseek-v4.1-flash-1214。
2026-12-19 design/visual-redesign，仓库根运行 pnpm --dir apps/web exec vite studio --config vite.config.ts --port 5196，http://127.0.0.1:5196/ 对比，/a /b /c 直达。先查端口。等待选稿，勿提前替换。素材及裁切见 VISUAL_REDESIGN。
V04 同一开发服务 http://127.0.0.1:5196/d，截图 docs/evidence/visual/d*.jpg。等首页反馈。
V05 预览 http://127.0.0.1:5196/d，栏目 /d/articles /d/notes /d/life。正式前端未替换。

## D 原型 · 文章与海风动效
预览 /d 和 /d/articles。SeaBreeze.vue 负责首页粒子与静态装饰，Studio.vue 管理偏好。仅改原型。真实文章缺图时仍需补封面。

## M1 · 海湾与窗边
design/visual-redesign。pnpm --dir apps/web exec vite studio --config vite.config.ts --port 5196。http://127.0.0.1:5196/ 对比入口，/d?scene=bay 和 /d?scene=window。下一步 V3 两套列表。新首页复用旧 D 在本浏览器保存的链接，编辑仍在 /d。用户要求停用 Computer Use。

## M1 V3–4 · 文章与阅读
design/visual-redesign。pnpm --dir apps/web exec vite studio --config vite.config.ts --port 5196。/d/articles?scene=bay 或 scene=window，追加 &post=seaside-desk 或 &post=markdown-render-pipeline。保留 /d 旧版。下一步 M1 V5。

## M1 V5 · 笔记书架与知识库
design/visual-redesign，pnpm --dir apps/web exec vite studio --config vite.config.ts --port 5196。/d/notes?scene=bay 或 scene=window，追加 &note=cache-hit-rate 可直达正文。截图见 docs/evidence/visual/m1。后续 V6 保持预览隔离。

## M1 V6 · 生活与收藏空间
design/visual-redesign，pnpm --dir apps/web exec vite studio --config vite.config.ts --port 5196。/d/life?scene=bay 或 scene=window，tab 可选 timeline、album、screen、games、music、trips。mode=api 时不填充演示内容。V7 继续隔离在 studio。

## M1 V6 · 栏目切换
本地 5196 端口下从 /d?scene=bay 或 /d?scene=window 点击文章、笔记、生活，再返回首页。关注导航重影和背景闪白。正式前端未替换。

## M1 V6 · 共享壁纸
检查 /d?scene=bay、/d?scene=window 和 /d。切换文章、笔记、生活及返回时关注同一壁纸的边缘参照物，尤其注意短页面进入长页面。旧遮罩动画测试已由背景连续性检查取代。

## M1 V8
pnpm --dir apps/web exec vite studio --config vite.config.ts --port 5196。/workbench?tab=theme 预览与应用，/workbench?tab=write 写作，/d 查看本机效果。使用同一浏览器同源地址。主题图片最大 1 MB，导出 JSON 包含自选图片。草稿和主题仅在浏览器中，清空站点数据前请导出。不要将原型当作已认证的管理后台。

## M1 V9
/d 右上角放大镜或 Ctrl / Cmd + K 搜索，方向键选中、回车打开。手机底栏仅在栏目页显示。阅读工具位于文章和笔记左下，控件可固定。栏目页页脚选择外观，定时模式按浏览器本地时间 19 点至次日 7 点使用深色。/workbench?tab=theme 可配置深色预设及首次进入动画。使用原型地址，不会修改正式站点。
