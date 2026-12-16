# 第四阶段功能契约草案

仅 T07 通过后解锁。沿用 FOUNDATION 的分页、UTC、十进制字符串 ID、鉴权和错误约定，BACKOFFICE 设置及媒体规范。内容范围依 PRD，访客路由按 DESIGN，管理操作均需 ADMIN。暂不部署。

## 数据

下表路径均相对 /api/v1。集合公开 GET 支持 page、size，按 sortOrder 升序、createdAt 和 id 倒序。资源均含 id、createdAt、updatedAt、sortOrder（非负整数）与 published（布尔，默认 false）。除个人简介外管理路径加 /admin，分页含未公开，支持 GET /{id}、POST（201）、PUT /{id}（200）、DELETE /{id}（204）。公开接口不泄露未发布对象、关联和计数。写入仅接收业务字段和 sortOrder、published。错误 400 VALIDATION_ERROR、404 RESOURCE_NOT_FOUND、409 RESOURCE_IN_USE。

| 资源 | 业务字段 |
|---|---|
| moments | text 纯文本 ≤5000，images 本地图片 URL 数组至多 12 项，二者至少一项非空。publishedAt 服务端维护，时间线按首次公开时间倒序 |
| music | title、artist、album、cover、audioUrl、externalUrl，合法音源和外链至少一个 |
| games | title、cover、description、playStatus（WISHLIST/PLAYING/COMPLETED/PAUSED/DROPPED）、rating（0–10 一位小数或 null）、hours（非负一位小数）、review、steamAppId（可空数字字符串，预留） |
| albums | title、description、cover；相册作为照片分类 |
| photos | albumId、image、caption、width、height，尺寸从媒体读取，按 albumId 筛选。所属相册未发布时不公开，非空相册不可删除 |
| projects | title、cover、description、techStack、repoUrl、demoUrl、status（PLANNED/ACTIVE/COMPLETED/ARCHIVED） |

GET /profile、GET 和 PUT /admin/profile 维护单例 {intro,avatar,socials,techStack}。intro 为 Markdown，复用共享阅读器，默认空值。头像和社交为空时继承站点设置。前台路径 /about。其余路由与集合一致，照片集成在 /albums。模块未配置内容时展示真实空态。

文本标题及艺人必填 ≤150，专辑 ≤150，描述、评价、简介 ≤5000，说明 ≤500。techStack 为至多 30 个去重短文本（每个 1–40）。图片用本地媒体 URL，封面可空；关联媒体加入引用保护，删除与写入遵循 T07 锁顺序。外链及音源只接受绝对 HTTPS、无内嵌凭据，≤500；不由后端抓取。无合法音源时仅显示外链，禁止自动加载外部资源或放置虚构曲目。评论、点赞和审核由 T09 落地。

## 调度及验收

T08B 独占 server 和后续 Flyway 迁移，测试真实持久化、引用一致性和权限。T08A 独占 apps/admin。访客端按目录拆分，T08P 负责音乐页、播放器和 Pinia 播放状态，T08W 负责其余五个模块、路由、首页模块与导航。共享入口统一接线，协调者维护依赖锁。不得覆盖用户已有设置或静默新增已隐藏的入口。

唯一音频元素常驻路由视图之外。播放器尊重 enabled 和初始 volume，禁用时停止，不自动播放。点击才加载，切换路由不重建、不重置时间，失败可重试。验收以合法本地测试音频在浏览器请求边界提供可重复播放证据，另记录真实外部音源可用性，区分两类结果。动态独立氛围背景，相册懒加载、键盘预览和返回焦点，首页动态与收藏入口按配置排序显隐。

T08I 在以上合入后执行管理端创建、访客可见、刷新与服务重启持久化、编辑、隐藏及清理闭环。按 360、768、1440 深浅色及减弱动效审查，保留截图和真实请求证据。
