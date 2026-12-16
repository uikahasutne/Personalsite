# 决策记录
- ADR-001：前后端分离、模块化单体、Monorepo。
- ADR-002：梦幻紫二次元玻璃拟态，丰富但可关闭的动效。
- ADR-003：独立管理后台、Markdown 可迁移、本地存储抽象。
- ADR-004：Astra Coordinator、DeepSeek Worker；实际 Orca 调度能力待核实。
新增记录格式：日期、状态、背景、备选方案、决策、理由、影响、是否需用户确认。
2026-12-16 ADR-005 已采用。Orca repo kind=folder，当前使用同一工作区独占目录，根锁与 Git 由 Coordinator 管理，后续若切换 Git 项目则优先子工作树。agent installed 有 dsh，ACP 配置出现 deepseek-v4.1-flash，chat show 未提供 Coordinator 具体模型。无需技术栈调整。
2026-12-16 ADR-006 已采用。避免触碰 MySQL80，独立本地实例替代共享开发库，Compose 单独验收。JWT 采用账号版本撤销，退出影响所有会话，避免另加缓存。接口与版本见 FOUNDATION。均为本地可逆决策。
2026-12-16 ADR-007 本地采用 pnpm 根锁及安装时自动生成的三个精确版本年龄例外，见 pnpm-workspace.yaml。真实断连测试只中断独立副本的数据库连接，保留主实例运行。
2026-12-16 ADR-008 已采用。前后台 server 和 preview 关闭 Vite 默认本地跨域授权，仅走同源代理。
2026-12-16 ADR-009 已采用。按 CORE 分离接口、阅读外壳、渲染与插画。MySQL ngram ACTIVE，分词长度 2，验证单字回退，不增加外部服务。
2026-12-16 ADR-010 已采用。先确认公开列表与参数校验真实可用，再以 ARTICLE_NOT_FOUND 核对草稿隐藏。现有后台客户端只有 GET/POST，T06A 统一补 PUT 以复用过期处理。
2026-12-16 ADR-011 已采用。ngram 任一双字重叠会误命中，增加连续字面条件并保留回退。服务运行使用打包副本，避免 Windows 锁定 Maven target。
2026-12-16 ADR-012 按 BACKOFFICE 执行 T07。共享媒体客户端统一使用原认证和错误处理，媒体 V3 与配置 V4 串行，前端按文件隔离。
2026-12-16 ADR-013 默认媒体目录排除 Git。数据库提交前不得不可逆地删除图片，引用写入和删除要避免并发悬空。验证要求见 jobs/T07S.md。
ADR-014 初始设置断言通过 MySQL 会话临时表与原 V4 种子验证，避免重置共享库。第四阶段按 FEATURES 分工，音频元素位于路由视图外，媒体统一复用引用保护。
