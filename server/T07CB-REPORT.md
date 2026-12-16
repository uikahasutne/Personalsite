# T07CB · 分类标签管理与草稿删除交付报告

## 任务 ID
task_5143a3b0fd64 / dispatch ctx_5dfbbdce8501。仅修改 `server/`；未改前端、Git、已应用迁移（V1–V4）、运行中服务；未清理历史数据。

## 实现摘要
- **管理分类/标签**（`AdminTaxonomyController`）：
  - `GET /api/v1/admin/categories`、`/api/v1/admin/tags`：`page`、`size`、`q`，分页含零引用项，`articleCount` 计入草稿与已发布，`{id,name,articleCount}`，按名称与 id 升序。
  - `POST` 集合与 `PUT /{id}` 接受 `{name}`，去首尾空白后按 Unicode 码点 1–40 字符；201/200 返回 `CountedTerm`；重名（含大小写不敏感冲突）409 `TERM_CONFLICT`；缺失 404 `TERM_NOT_FOUND`；改名保留文章关联。
  - `DELETE /{id}` 成功 204；被文章引用（含草稿）409 `TERM_IN_USE`（外键 RESTRICT 为最终保障）；缺失 404；不级联清理媒体或其它词条。
- **草稿文章删除**：`DELETE /api/v1/admin/articles/{id}` 行锁后仅允许 DRAFT，204 无响应体；已发布 409 `ARTICLE_PUBLISHED`；缺失 404 `ARTICLE_NOT_FOUND`；同事务显式删除 `article_tag`；不级联清理媒体/词条。
- **并发一致性**：文章写入解析分类/标签改为“普通一致性读 → 共享主键锁（FOR SHARE，无间隙锁）→ 未命中时普通 INSERT（唯一键冲突回读获胜行）”，消除与并发管理端创建/删除之间的间隙锁死锁；删除词条依赖主键行锁 + 外键 RESTRICT 兜底；删除文章以主键行锁 + `WHERE id=? AND status='DRAFT'` 条件删除，避免与并发发布竞态。
- **国际化与 OpenAPI**：新增 `ARTICLE_PUBLISHED`、`TERM_NOT_FOUND`、`TERM_CONFLICT`、`TERM_IN_USE` 中英日文案；OpenAPI 自动收录新路径并声明 `bearerAuth`，描述更新。
- **MediaCleanupService.cleanupAfterCommit 针对性检查与修复**：
  - 发现：`cleanupAfterCommit` 在 `afterCommit` 回调中直接调用 `cleanupMapper.deleteTask` / `recordFailure`。此时 Spring 仍绑定已提交事务的 JDBC 连接与 MyBatis `SqlSession`（`afterCommit` 早于 `cleanupAfterCompletion`），MyBatis 判定连接为事务型而不提交；语句只在已完成连接上隐式执行，未保证为独立事务提交。
  - 修复：`MediaCleanupService` 注入 `PlatformTransactionManager`，任务删除与失败记录均通过 `TransactionTemplate(PROPAGATION_REQUIRES_NEW)` 在独立新事务中执行并提交；失败记录异常仍被捕获不抛出。
  - 检查：`MediaCleanupServiceTest` 新增 3 项（任务删除 REQUIRES_NEW 并 commit、失败记录 REQUIRES_NEW 并 commit、失败记录异常回滚自身事务且吞掉）；`MediaStorageFailureIntegrationTest` 新增 `postCommitTaskRemovalAndFailureRecordCommitInIndependentTransactions`（在真实 `afterCommit` 回调中执行清理并验证提交可见；真实 HTTP 删除存储失败时 `attempts=1`/`last_error=StorageException` 持久化）。

## 修改文件（全部 `server/`）
新增：
- `server/src/main/java/com/personalsite/blog/taxonomy/controller/AdminTaxonomyController.java`
- `server/src/main/java/com/personalsite/blog/taxonomy/service/TermInputValidator.java`
- `server/src/main/java/com/personalsite/blog/common/web/QueryParams.java`
- `server/src/test/java/com/personalsite/blog/integration/TaxonomyAdminIntegrationTest.java`
- `server/T07CB-REPORT.md`

修改：
- `server/src/main/java/com/personalsite/blog/taxonomy/mapper/CategoryMapper.java`、`TagMapper.java`
- `server/src/main/java/com/personalsite/blog/taxonomy/service/TaxonomyService.java`
- `server/src/main/java/com/personalsite/blog/article/controller/AdminArticleController.java`
- `server/src/main/java/com/personalsite/blog/article/mapper/ArticleMapper.java`
- `server/src/main/java/com/personalsite/blog/article/service/AdminArticleService.java`
- `server/src/main/java/com/personalsite/blog/common/error/ApiException.java`
- `server/src/main/java/com/personalsite/blog/common/openapi/OpenApiConfig.java`
- `server/src/main/java/com/personalsite/blog/media/service/MediaCleanupService.java`
- `server/src/main/resources/i18n/messages.properties`、`messages_en.properties`、`messages_ja.properties`
- `server/src/test/java/com/personalsite/blog/media/service/MediaCleanupServiceTest.java`
- `server/src/test/java/com/personalsite/blog/integration/MediaStorageFailureIntegrationTest.java`

## 接口/迁移变化
- 新增 9 个管理端操作：`GET/POST /api/v1/admin/categories`、`GET/POST /api/v1/admin/tags`、`PUT/DELETE /api/v1/admin/{categories|tags}/{id}`、`DELETE /api/v1/admin/articles/{id}`；4 个新错误码。
- 无新迁移，V1–V4 未改。

## 实际执行命令与结果
| 命令 | 退出码 | 结果 |
|---|---|---|
| `mvn -f server/pom.xml -q -DskipTests compile` | 0 | 主代码编译通过 |
| `mvn -f server/pom.xml -q -DskipTests test-compile` | 0 | 测试编译通过 |
| `mvn -f server/pom.xml -q -Dtest='TaxonomyAdminIntegrationTest' test` | 0 | 新建集成测试 7/7 通过（列表含零引用/草稿计数/公开仅已发布/分页排序与 q 字面转义、创建改名删除校验与冲突、关联保留、草稿删除不级联媒体词条、已发布 409 与撤回后删除、401/403、并发创建/改名/文章写入对删词条/发布对删除、OpenAPI、三语错误文案） |
| `mvn -f server/pom.xml -q -Dtest='MediaCleanupServiceTest,MediaStorageFailureIntegrationTest' test` | 0 | 9 + 4 通过（含新增独立事务检查） |
| `mvn -f server/pom.xml -q -Dtest='MediaCleanupServiceTest,MediaStorageFailureIntegrationTest,MediaConcurrencyIntegrationTest,ArticleAdminIntegrationTest,ArticlePublicIntegrationTest' test` | 1（首次）| 32 项中新增回归测试 1 处断言错误（测试夹具误期望上传后元数据被删除），修正断言后重跑上表通过；其余 31 项通过 |
| `mvn -f server/pom.xml verify` | 1 | Tests run: 140, Failures: 1, Errors: 0, Skipped: 2（2 项符号链接用例原样跳过）。唯一失败为 `SettingsIntegrationTest.defaultsAreSeededAndPublicAndAdminReturnSameObject:54 initial revision expected 0 but was 11`：共享隔离库 `site_setting.revision` 已被并行运行的服务/验收写入推进（验证时公开接口为 revision 14），属既有测试对初始 revision=0 的假设与共享库状态冲突，非本任务改动导致；其中 137 项通过、2 项跳过 |

## 风险与未完成项
- 上述 `SettingsIntegrationTest` 初始 revision 断言在共享库已被写入后失败，未修改该既有测试（属 T07S 范围，且本轮被要求停止改源码）；需在干净库或由 Coordinator 决定是否改为相对断言。
- 并发竞态测试在共享库上迭代 8 次，不构成形式化证明；协议依赖 InnoDB 主键锁与外键 RESTRICT。
- 完整 `mvn verify` 后 jar 未重新打包（verify 在 test 阶段失败停止于打包前）；Coordinator 已基于当前源码构建的 jar 完成 69/69 真实 CRUD 验收。
- 未新增测试外文档；未提交 Git。
Coordinator 最终复验：将 V4 初始化数据与当前配置对照拆为两项，使用连接级临时表验证原迁移默认值，不重置持久化版本。mvn -f server/pom.xml verify 退出 0，141 项中 139 通过，2 项符号链接权限跳过，打包成功。
