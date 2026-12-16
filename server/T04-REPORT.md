# T04 交付报告（含搜索连续字面匹配返修）

## 任务与身份
- 原始任务：T04（依赖 T03、CORE），Orca task `task_638e6ed64b4e`，dispatch `ctx_00cb70655b72`
- 本轮返修任务：T04 搜索修复，Orca task `task_14b3ec6359fc`，dispatch `ctx_c69ef0da0f7d`
- 本 Worker 会话：`orca_session_id:ab14ac32-838f-4d74-a76b-22c6689e400f`；协调者：`orca_session_id:9c2fb689-b1d9-4ae6-83b1-333c1f2a66f2`
- 可见模型设置：`deepseek-v4-flash`（DeepSeek Harness，root agent `lead`）；未配置或使用子代理/辅助 Worker
- 环境：Windows 11；JDK 24.0.1；Maven 3.9.12（编译 `release 21`）；MySQL 8.0.41（隔离实例 `127.0.0.1:13316`，仅使用 `.local/test.env` 指向的 `blog_test`）
- 授权范围：仅 `server/`，未执行 Git 提交；未修改其他 Worker 文件、根锁、公开部署；未清库/drop/Flyway clean；未改动已有数据；未启动 8080（本轮由 Coordinator 停止旧 8080，我未启动任何 8080 服务）。

## 本轮返修：根因、修复与反例
### 1. 失败现象
- 旧 8080 停止后，根目录执行 `mvn -f server/pom.xml verify` 失败：日志 `.local/t04-verify.log`（623 行）显示 `ArticlePublicIntegrationTest.publicListSupportsIntersectingFiltersPaginationAndRejectsInvalidParams` 第 250 行 `withSearch` 断言 `page total expected 1 but was 2`。
- 该用例在 category+tag+month 过滤后查询固定关键词 `查询暗语73190528`：目标文章 a2 正文包含该词，a3 不含；但 a3 标题中含随机 `runToken`，随机串偶然与查询词共享某个 2 字符 bigram 时，旧查询会多返回 a3，因此失败具有随机性（此前多次运行偶发通过/失败）。

### 2. 根因
- 旧实现为 `MATCH(title, excerpt, markdown) AGAINST (q IN NATURAL LANGUAGE MODE) OR escaped LIKE`。MySQL 8 ngram（token_size=2）下 `NATURAL LANGUAGE MODE` 会把查询切成 bigram 并按“命中任意一个 bigram 即相关”返回文档，`OR LIKE` 不会收敛这些部分重叠结果；因此只共享单个 bigram、并不包含连续关键词的文章也会命中。
- 确定性复现（`server/evidence/T04-ngram-evidence.txt`）：关键词 `麒麟甲虫7391` 与 4 个部分重叠干扰文章（只含 `麒麟`/`甲虫`/`7391` 或两端不连续出现）；仅 `MATCH ... NATURAL LANGUAGE` 命中 5 篇，而目标仅 1 篇。

### 3. 修复方案（不放宽任何断言）
- `ArticleMapper.xml` 搜索条件改为“ngram 候选过滤 `AND` 转义字面连续匹配”：
  - 多字可 ngram 覆盖查询：`MATCH(a.title, a.excerpt, a.markdown) AGAINST (#{q} IN NATURAL LANGUAGE MODE) AND (a.title LIKE ... ESCAPE '!' OR a.excerpt LIKE ... ESCAPE '!' OR a.markdown LIKE ... ESCAPE '!')`；只有连续字面命中且通过 ngram 的文章才返回。
  - `PublicArticleService.list` 与 `AdminArticleService.list`：当 `useFulltext` 且首次 ngram 候选计数为 0（单字、短停用词如 `at`/`is`、符号如 `C++` 等 ngram 无法覆盖的查询）时，自动回退 `useFulltext=false` 的纯转义字面查询并重新计数/查询；`%`/`_` 继续从开始就关闭 MATCH 分支。分页 `total` 与 `items` 使用同一模式。
- 保留 ngram 能力：`FULLTEXT ft_article_search ... WITH PARSER ngram` 未改；EXPLAIN 实测新 `MATCH AND literal` 查询仍走 `ft_article_search`（type=fulltext），纯 `MATCH` 也使用该索引。
- 保留特殊符号兜底：`%`/`_`/`!` 以 `!` 转义；单字/停用词/符号/操作符类字符查询通过回退字面匹配保持既有正确性与 200 响应。
- 新增确定性部分重叠反例测试：`ArticleSearchIntegrationTest.contiguousKeywordExcludesPartialBigramOverlapMatches`，固定关键词 `麒麟甲虫7391`，创建目标文章与 4 篇确定性部分重叠干扰文章（含仅前缀/中段/后缀/两端不连续）；先断言纯 ngram `ngramMatchCount >= 2`，再断言公开与 ADMIN 搜索均只返回目标 1 篇。原 `ArticlePublicIntegrationTest` 第 250 行断言保持不变。
- 保留随机数据场景：既有用例仍使用随机 `runToken`，修复后 `withSearch` 只依赖连续字面匹配，随机标题是否共享 bigram 不再影响结果。

## 实现摘要
按 `docs/CORE.md` 完成第二阶段文章发布与阅读契约的真实实现：
- 公开接口：文章列表/中文搜索/分页/分类标签月份交集筛选、文章详情、访问计数递增、分类与标签计数、归档。
- 管理接口：ADMIN Bearer 保护的文章列表（状态/关键词/分页）、详情、创建（201）、完整替换（200）；草稿、发布、撤回共用写入接口。
- 资源形状：`Term`、`CountedTerm`、`Summary`、`Detail`、`AdminSummary`、`AdminDetail`、`{items,page,size,total}`、`{viewCount}`、`[{month,articleCount}]`；ID 为十进制字符串，计数为数字，时间为 ISO-8601 UTC。
- 发布事务：文章行、按名称查找或创建分类/标签、`article_tag` 关系替换在同一 `@Transactional` 中完成；重复 slug 409 时整体回滚（含新建分类/标签与关系）。
- 中文搜索：见上节；单字、短停用词、符号、通配符安全、连续字面精确匹配与 ngram 候选过滤/回退均实测覆盖。
- 迁移 V2：`category`、`tag`、`article`、`article_tag`、索引、外键、CHECK、ngram FULLTEXT；V1 逐字节未改动。
- OpenAPI：全部新增公开/管理路径、schema 与 `bearerAuth` 安全声明；本地 profile 可用 `/v3/api-docs` 与 `/doc.html`。
- 错误与文案：新增 `ARTICLE_NOT_FOUND`(404)、`SLUG_CONFLICT`(409)，中文/英文/日文资源同步。

## 修改与新增文件（全部位于 `server/`）
- 本轮返修改动：
  - `server/src/main/resources/mapper/ArticleMapper.xml`（ngram MATCH 与转义字面 LIKE 由 OR 改为 AND，注释更新）
  - `server/src/main/java/com/personalsite/blog/article/service/PublicArticleService.java`（ngram 无候选时回退纯字面查询）
  - `server/src/main/java/com/personalsite/blog/article/service/AdminArticleService.java`（同上，管理端同语义）
  - `server/src/main/java/com/personalsite/blog/article/service/ArticleSearchQuery.java`（Javadoc 语义更新）
  - `server/src/test/java/com/personalsite/blog/integration/ArticleSearchIntegrationTest.java`（新增确定性部分重叠反例）
  - `server/README.md`（第 11 节搜索语义与 63 测试说明）
  - `server/evidence/T04-ngram-evidence.sql`、`.txt`（新增确定性部分重叠与 EXPLAIN 证据）
  - `server/T04-REPORT.md`（本报告）
- 原始 T04 新增/改动（均在 `server/`）：
  - 迁移与配置：`db/migration/V2__create_article_taxonomy.sql`、`resources/mapper/ArticleMapper.xml`、`application.yml`、`i18n/messages{,_en,_ja}.properties`
  - 公共层：`common/error/ApiException.java`、`common/openapi/OpenApiConfig.java`、`common/web/{PageResponse,RequestParams}.java`
  - 分类标签模块（`taxonomy/`）：`controller/TaxonomyController.java`、`service/TaxonomyService.java`、`mapper/{CategoryMapper,TagMapper,CountedTermRow,TagAssignmentRow}.java`、`domain/{Category,Tag}.java`、`dto/{Term,CountedTerm}.java`
  - 文章模块（`article/`）：`controller/{PublicArticleController,ArchiveController,AdminArticleController}.java`、`service/{PublicArticleService,AdminArticleService,ArticleAssembler,ArticleInputValidator,NormalizedArticleInput,ExcerptGenerator,ArticleSearchQuery}.java`、`mapper/{ArticleMapper,ArticleTagMapper,ArchiveRow}.java`、`domain/{Article,ArticleStatus}.java`、`dto/{ArticleEditRequest,ArticleSummary,ArticleDetail,ArticleLink,AdminArticleSummary,AdminArticleDetail,ViewCountResponse,ArchiveEntry}.java`
  - 测试：`article/service/{ArticleInputValidatorTest,ArticleSearchQueryTest,ExcerptGeneratorTest}.java`；`integration/{ArticleIntegrationSupport,ArticleAdminIntegrationTest,ArticlePublicIntegrationTest,ArticleSearchIntegrationTest,ArticleOpenApiIntegrationTest}.java`；更新 `integration/MigrationRestartIntegrationTest.java`（V2 断言改为 V1/V2 各成功一次 + 表/索引/FULLTEXT 断言）
  - 证据：`server/evidence/T04-ngram-evidence.sql`、`.txt`、`server/evidence/T04-verify-summary.txt`

## 接口与迁移契约变化
- 新增 10 个路径/方法（详见 `server/README.md` 第 11 节）：`GET /api/v1/articles`、`GET /api/v1/articles/{slug}`、`POST /api/v1/articles/{slug}/views`、`GET /api/v1/categories`、`GET /api/v1/tags`、`GET /api/v1/archives`、`GET/POST /api/v1/admin/articles`、`GET/PUT /api/v1/admin/articles/{id}`。
- 新增错误码：`ARTICLE_NOT_FOUND`、`SLUG_CONFLICT`；错误体仍为 `{code,message,requestId}`。
- `V2__create_article_taxonomy.sql`：`article` 唯一 slug；`(status,published_at,id)`、`(updated_at,id)`、`(category_id,status,published_at,id)` 索引；`FULLTEXT (title,excerpt,markdown) WITH PARSER ngram`；`article_tag` 复合主键与反向索引；FK 与 CHECK 约束。
- 编辑输入细则：`title` 去首尾空白后 1–150 字符；`slug` 不裁剪且匹配 `^[a-z0-9]+(-[a-z0-9]+)*$`、≤120；`markdown` 原样存储（草稿 null 归一 `""`）、≤500000 码点、发布时非空白；`excerpt` 空/空白自动生成纯文本摘要（去代码块/Markdown 标记、压缩空白、≤200 码点、无文本回退标题），手填去首尾空白后 1–300；`categoryName` 空/空白为无分类，分类与标签名称去空白后 1–40（`categoryName` 上限按标签规则与列宽推断）；`tagNames` 去空白去重后 ≤12；`status` 严格仅 `DRAFT`/`PUBLISHED`。
- 发布时间：首次发布/再发布取当前 UTC 毫秒时间；已发布编辑保持原 `publishedAt`；撤回清空；`updated_at` 每次写入更新；视图递增不改 `updated_at`。
- 搜索语义（本轮已修正）：要求连续字面匹配；ngram 作为候选过滤并用于索引能力，无法覆盖时自动回退纯转义字面匹配；`%`/`_` 禁用 MATCH 分支并按字面处理。
- 归档与月份筛选统一按 `Asia/Shanghai`（UTC+8）换算，存储仍为 UTC。

## 实际执行命令与结果
1. 本轮聚焦验证：`mvn -f server/pom.xml "-Dtest=ArticleSearchIntegrationTest,ArticlePublicIntegrationTest,ArticleSearchQueryTest" test`
   - 结果：`BUILD SUCCESS`，`Tests run: 18, Failures: 0, Errors: 0, Skipped: 0`（含新增部分重叠反例与全部搜索/公开列表用例）。
   - 日志：`server/target/t04-partial-fix-focused.log`
2. 规定的完整工作区命令（8080 已由 Coordinator 停止，本轮未启动 8080）：`mvn -f server/pom.xml verify`
   - 结果：`BUILD SUCCESS`，`Tests run: 63, Failures: 0, Errors: 0, Skipped: 0`；`jar` 与 `spring-boot:repackage` 均成功生成可执行 jar。
   - 日志：`server/target/t04-verify-rerun.log`；测试类/数量摘录：`server/evidence/T04-verify-summary.txt`。
   - 说明：修复前同一命令在测试阶段复现失败（`.local/t04-verify.log`，62 运行/1 失败：第 250 行预期 1 实得 2）；修复后 63/63 通过，原断言未放宽。
3. 真实 ngram 探测（`server/evidence/T04-ngram-evidence.sql` → `.txt`，在 `13316/blog_test` 执行，探测行脚本首尾清理；前后行数 10→0）：
   - 环境：MySQL 8.0.41，`ngram_token_size=2`，`innodb_ft_enable_stopword=1`。
   - 单字：`MATCH` 查 `龙`、`中` 均 0 行；字面 `LIKE` 查 `龙` 命中 `t04-evidence-b`。
   - 多字/正文：`中文` 命中已发布 a/b（不含草稿 c）；正文词 `所有权` 命中 a/b。
   - 停用词：`MATCH` 查 `at` 0 行；字面 `LIKE` 命中 a。
   - 符号：`MATCH` 查 `C++` 0 行；字面 `LIKE` 命中 a。
   - 通配符：`MATCH` 查 `100%` 命中 a 与含 `1000` 的干扰行 d；应用禁用 MATCH 后转义字面 `100!%` 仅命中 a；`%`/`_`/`a_b` 字面转义均仅命中 a，不命中 d。
   - 草稿：无状态过滤 `MATCH` 草稿词命中草稿 c；加 `status='PUBLISHED'` 后 0 行。
   - 确定性部分重叠：`MATCH` 查 `麒麟甲虫7391` 命中 5 篇（目标+4 篇部分重叠）；新条件 `MATCH AND 字面 LIKE` 仅命中 `t04-evidence-overlap-target`。
   - EXPLAIN：纯 `MATCH` 与新 `MATCH AND literal` 均使用 `ft_article_search`（type=fulltext）。
   - 归档时区：`2099-01-31 16:30 UTC` 归入 `2099-02`（Asia/Shanghai）。
4. 既有/初始阶段迁移与测试记录：`MigrationRestartIntegrationTest` 通过（V2 首次应用后重启幂等，V1/V2 各 1 条 `success=1`、无失败迁移，表/索引/FULLTEXT 断言通过）；其余 62 项后端测试均通过，总计入当前 63 项。
5. 数据库与日志核验：
   - 测试/证据脚本后 `blog_test`：业务表 `article/category/tag/article_tag` 均为 0 行，`admin_user=1`，`flyway_schema_history` 仅 V1/V2 成功各 1；V1 `git diff` 为空。
   - 日志脱敏扫描（`server/target/t04-*.log`）：`.local/test.env` 中 `DB_PASSWORD`、`JWT_SECRET`、`ADMIN_PASSWORD` 值与 JWT 字面量出现次数均 0；未打印任何密钥值。
   - 8080：本轮未启动服务（没有监听 8080）；完整 verify 仅使用随机端口运行测试上下文。

## 测试覆盖对照
- 公开列表/搜索/分页/交集筛选：`ArticlePublicIntegrationTest.publicListSupportsIntersectingFiltersPaginationAndRejectsInvalidParams`（原第 250 行断言未改）、`ArticleSearchIntegrationTest.searchPaginatesAndIntersectsCategoryTagMonthFilters`。
- 连续字面/部分重叠：`ArticleSearchIntegrationTest.contiguousKeywordExcludesPartialBigramOverlapMatches`（固定 5 篇确定性样例，公开+管理接口，断言 ngram-only 命中 ≥2、API 仅 1）。
- 单字/停用词/符号/通配符/操作符：`ArticleSearchIntegrationTest` 的 `ngramMatchesTitleExcerptAndBody`、`singleCharStopwordsAndSymbolsUseEscapedLiteralFallback`、`wildcardCharactersAreLiteralAndNeverWidenResults`、`operatorLikeAndPunctuationQueriesNeverFail`、`draftsAndWithdrawnArticlesAreHiddenFromPublicSearchAndAdminCanFilterThem`。
- 详情/上一篇下一篇/相关文章（优先同标签、再同分类、≤4、排除自己/草稿）：`detailProvidesPreviousNextAndRelatedWithTagPriority`、`relatedPrefersTagsCapsAtFourAndFallsBackToCategory`。
- 草稿泄漏、发布/编辑/撤回/再发布、发布时间规则与分类标签计数：`draftIsInvisibleOnPublicSurfacesAndAdminCanReadIt`、`publishedLifecyclePreservesPublishTimeAndDrivesPublicVisibilityAndCounts`。
- 归档 Asia/Shanghai 月份与草稿/撤回排除：`archivesUseAsiaShanghaiMonthsAndExcludeDraftsAndWithdrawn`。
- 访问量并发原子递增：`viewsIncrementAtomicallyOnlyForPublished`。
- 权限：`adminArticlePermissionsRequireAdminBearerToken`（401/403/过期令牌/USER 角色）。
- 重复 slug 与失败回滚：`duplicateSlugReturns409AndRollsBackNewTermsAndArticleRelations`（新分类/标签/关系/状态回滚）。
- 输入/查询校验：`ArticleInputValidatorTest`、`adminValidationRejectsInvalidInputsWithoutPersisting`、列表/管理端无效参数。
- 迁移重启、OpenAPI 与中英日文案：`MigrationRestartIntegrationTest`、`ArticleOpenApiIntegrationTest`。

## 证据路径
- 运行/构建证据（被 `.gitignore` 忽略）：`server/target/t04-verify-rerun.log`（最终工作区完整 verify）、`t04-partial-fix-focused.log`、`t04-migration-apply.log`、`t04-admin-test*.log`、`t04-public-test*.log`、`t04-search-openapi-test.log`、`t04-focused-test.log`、`t04-verify*.log`。
- 修复前失败复现：`.local/t04-verify.log`（Coordinator 提供，623 行，含第 250 行断言失败）。
- 提交内证据：`server/evidence/T04-ngram-evidence.sql`、`server/evidence/T04-ngram-evidence.txt`、`server/evidence/T04-verify-summary.txt`。
- 交付文档：`server/README.md` 第 11 节、`server/T04-REPORT.md`。

## 风险、未完成项与后续
1. **搜索性能与语义取舍**：当前为保证“连续字面匹配”在 SQL 中对 `MATCH` 结果再 `AND` 三个 `LIKE`，并保留 ngram 索引候选过滤；EXPLAIN 在当前数据量下走 `ft_article_search`，但数据分布/优化器变化时可能回退到其他索引或过滤扫描。`LIKE` 是精确性所需；个人博客规模可接受，后续数据量大时可在不改变语义的前提下评估分词检索/搜索引擎（不默认引入 ES）。ngram 无法覆盖的查询（单字/停用词/符号）会多一次计数回退查询，但仍保持参数化与正确性。
2. **搜索语义明确化**：现有搜索现在是连续字面子串匹配（大小写不敏感，取决于 utf8mb4_0900_ai_ci 排序规则），不再返回仅共享 ngram 的部分重叠文章；这是本轮要求的行为。若未来产品需要“多词 AND/短语/相关性排序”，需另行评审契约并同步更新测试与文档。
3. **测试数据策略**：真实 HTTP 集成测试使用真实库提交与自有 `t04-<uuid>` 前缀清理（未改变已有数据）；InnoDB FULLTEXT 对同事务未提交行不可见已实测，因此未使用测试级事务回滚，而纯校验/摘要/查询转义为无数据库单元测试。现有 T03 测试仍按原逻辑临时切换管理员 enabled/递增 token_version，属于既有行为。
4. **运行环境**：本轮未启动 8080；Coordinator 后续启动新服务、T05 前端联调与 T06 后台接入仍需执行并验证。旧 8080 进程停止后，工作区 `mvn -f server/pom.xml verify` 已可完成 repackage；若再次有进程占用目标 jar，Windows 下仍会遇到重命名锁，需要先停对应进程再构建。
5. **字段边界**：`categoryName` 采用与标签相同的 1–40 字符上限；草稿 `markdown=null` 归一 `""`；`title`/名称/摘要裁剪首尾空白而 `markdown` 原样保存；均已在 README 记录。
6. **未包含范围**：T05 前端、T06 后台接入、T07 完整管理（文章删除/分类标签重命名删除等）不在 T04；未做浏览器端 E2E、未公开部署。
