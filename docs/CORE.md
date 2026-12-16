# 第二阶段 · 文章发布与阅读契约

沿用 FOUNDATION 的 JSON、错误、认证、时间和分页约定。以下路径相对 /api/v1，成功体不再包 data。所有 id 和外键均为十进制字符串，计数为数字。中文为默认界面，英日文案资源同步维护。

## 资源

- Term = {id,name}。CountedTerm = Term 增加 articleCount。
- Summary = {id,slug,title,excerpt,category,tags,publishedAt,updatedAt,viewCount}。category 为 Term 或 null，tags 为 Term[]，excerpt 为纯文本，publishedAt 在草稿为 null。
- Detail = Summary 增加 {markdown,previous,next,related}。previous 是较旧一篇，next 是较新一篇，均为 {slug,title} 或 null，related 为至多四项 Summary，优先同标签再同分类，不含自己。
- 编辑输入 {title,slug,markdown,excerpt,categoryName,tagNames,status}。title 必填≤150，slug 必填≤120，匹配 ^[a-z0-9]+(-[a-z0-9]+)*$，冲突返回 409 SLUG_CONFLICT。markdown 原样存储，上限 500000 字符，发布时非空。excerpt 为空时生成纯文本摘要，手填≤300。categoryName 可空，tagNames 字符串数组去重后至多 12 个，名称去首尾空格后 1–40 字符。status 仅 DRAFT 或 PUBLISHED。AdminDetail = Summary 加 markdown 与 status。
- UTC 保存时间，归档统一按 Asia/Shanghai。已发布编辑保持发布时间，撤回清空发布时间，再发布重新计时。

## 访客接口

| GET 路径 | 返回 |
|---|---|
| /articles?page=1&size=20&q=&categoryId=&tagId=&month= | Summary 分页。非空筛选取交集，month 为 YYYY-MM，发布时间和 id 倒序 |
| /articles/{slug} | Detail，缺失或草稿同为 404 ARTICLE_NOT_FOUND |
| /categories 和 /tags | 各自返回 CountedTerm[]，仅统计已发布，排除零篇 |
| /archives | [{month,articleCount}]，月份降序 |

POST /articles/{slug}/views 原子递增已发布文章计数，返回 {viewCount}，只在详情加载成功后每次进入调用一次，失败不阻断阅读。详情 GET 不计数。所有公开查询、关联、计数和搜索都限定已发布。q 去首尾空格后最多 100 字符，覆盖标题、摘要和正文，参数化查询。实测 MySQL 8 ngram，记录短词、停用词和符号处理，单字及无法覆盖的字符串用转义的字面匹配补足；不得让 % 或 _ 意外扩大匹配。

## 管理接口

均需 ADMIN。GET /admin/articles 支持 page、size、q、status，按 updatedAt 和 id 倒序返回 Summary 加 status 的分页。GET /admin/articles/{id} 返回 AdminDetail。POST /admin/articles 返回 201 AdminDetail，PUT /admin/articles/{id} 完整替换返回 200 AdminDetail。均接受编辑输入。草稿、发布、撤回使用同一接口。分类标签按名称查找或创建，在文章写入事务内维护全部关系。管理端列表与编辑页由 T06 接入。更完整的管理功能按 T07 执行。

## 工程边界

T04 独占 server 及 Flyway V2。遵循 FOUNDATION 的表、索引及事务约束，V1 不变。迁移先在隔离库验证，更新 MigrationRestartIntegrationTest 中阶段一限定 V2 不存在的临时断言，验证 V1 和 V2 各成功一次。
T05W 独占 apps/web，页面 /、/articles、/articles/:slug、/categories、/tags、/archives。列表查询与 URL 同步，月份、分类、标签可深链。T05I 交付独立资源，T05R 交付共享包，二者不写 apps/web。Coordinator 统一接线及更新根锁，T06 依赖 T04、T05 集成审查。
共享包 @blog/markdown 导出具名 Vue 组件 MarkdownReader，props 为 source:string、locale?:'zh-CN'|'en'|'ja'、preview?:boolean，事件 toc 传 {id:string,text:string,level:number}[]。由组件生成稳定去重锚点，管理代码、数学、图表、图片预览与渲染安全。文章外壳负责目录、进度、预计阅读时间、导航、推荐、访问统计、版权。preview 模式不改变页面导航、不允许主动外部资源请求。

## 阶段验收

在隔离库中用管理端建立带中文正文、分类、标签与代码块的草稿，验证公开列表、链接、归档、搜索均不可见。发布后检查首页、正文关键词搜索、筛选、目录、阅读、安全渲染与刷新持久化，撤回后再查不可见。按 ACCEPTANCE 对文章功能逐项保留证据。使用真实服务并复查断连、空态、移动端与深浅主题。
