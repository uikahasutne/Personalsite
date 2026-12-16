# blog-server（T03 后端骨架 · 迁移 · 认证）

个人博客后端第一阶段实现，范围限于 `server/`，对应 `docs/FOUNDATION.md` 与 `docs/jobs/T03.md`。

## 1. 已实现内容

- Spring Boot 3.5.16（Java 编译 `release 21`，本机 JDK 24.0.1 / Maven 3.9.12）
- MyBatis-Plus 3.5.19 + MySQL 8.0.41（真实隔离库 `127.0.0.1:13316/blog_test`）
- Flyway `V1__create_admin_user.sql`（仅 `admin_user`；`V2` 留给 T04）
- Spring Security 无状态 Bearer 认证、BCrypt 密码散列、HS256 JWT（15 分钟）
- 登录按来源限流（内存固定窗口）、注销事务递增 `token_version` 立即撤销全部会话
- 统一错误 `{code, message, requestId}`、服务端生成 `X-Request-Id`、请求访问日志
- 健康检查 `GET /api/v1/health`（真实数据库 `SELECT 1` 探活）
- OpenAPI / Knife4j 文档（仅本地 `local` profile 开放）
- 中文默认错误文案，预留英文/日文资源（`Accept-Language` 可选切换）
- 可重复运行的单元/集成测试与进程级运行时验证脚本

## 2. 依赖版本（精确锁定于 `pom.xml`）

| 组件 | 版本 |
|---|---|
| Spring Boot BOM / parent | 3.5.16 |
| Spring Framework / Security | 6.2.19 / 6.5.11（由 BOM 管理） |
| MyBatis-Plus Spring Boot 3 Starter | 3.5.19 |
| MySQL Connector/J | 9.7.0 |
| Flyway（core + mysql） | 11.7.2 |
| JJWT（api + impl + jackson） | 0.12.7 |
| Knife4j OpenAPI3 Jakarta Starter | 5.0.0 |
| springdoc-openapi-starter-webmvc-ui | 2.10.2 |

模板渲染、Redis、MQ、H2 均未引入。

## 3. 目录结构

```
server/
├─ pom.xml
├─ scripts/verify-local.ps1          # 进程级运行时验证（需先构建 jar）
├─ README.md
├─ T03-REPORT.md                     # 交付报告
└─ src/
   ├─ main/java/com/personalsite/blog/
   │  ├─ BlogServerApplication.java
   │  ├─ auth/{config,controller,domain,dto,mapper,security,service}/
   │  ├─ health/{controller,dto,service}/
   │  └─ common/{config,error,openapi,web}/
   ├─ main/resources/
   │  ├─ application.yml / application-local.yml
   │  ├─ db/migration/V1__create_admin_user.sql
   │  └─ i18n/messages{,_en,_ja}.properties
   └─ test/java/com/personalsite/blog/  # 单元、集成、迁移重启、限流测试
```

## 4. 配置与环境变量

应用只读取以下六个契约变量（不读取 `.local/test.env`，生产/本机启动时由外部注入）：

| 变量 | 说明 |
|---|---|
| `DB_URL` | JDBC URL，仅允许指向隔离测试库 `127.0.0.1:13316/blog_test` |
| `DB_USER` | 数据库用户 |
| `DB_PASSWORD` | 数据库密码 |
| `JWT_SECRET` | HS256 密钥，必须至少 32 字节（UTF-8）；启动时校验，不满足则拒绝启动 |
| `ADMIN_USERNAME` | 首次空表引导的管理员用户名（最长 64 字符） |
| `ADMIN_PASSWORD` | 首次空表引导的管理员密码（BCrypt，最长 72 字节）；无默认值 |

安全约定：

- 任何密码、JWT 密钥、令牌都不得写入仓库、日志或输出；`.local/` 已被根 `.gitignore` 忽略。
- `DataSourceConfig` 直接使用 `DB_URL` / `DB_USER` / `DB_PASSWORD` 构建 Hikari 数据源，绕过 `spring.datasource.*` 宽松绑定，避免本机已有的 `SPRING_DATASOURCE_URL` / `SPRING_DATASOURCE_USERNAME` 等环境变量劫持数据源。
- 服务仅监听 `127.0.0.1:8080`（`server.address`）；默认 `spring.profiles.default=local`。
- `local` profile 开启 OpenAPI/Knife4j；其他 profile（如 `SPRING_PROFILES_ACTIVE=prod`）或显式 `--app.openapi.enabled=false` 时文档关闭，文档路径统一返回 404 `NOT_FOUND`。
- 登录限流默认 `10 次 / 60 秒`，按 TCP 对端地址（`request.getRemoteAddr()`）计数，忽略 `X-Forwarded-For` / `Forwarded`；超限返回 429 `RATE_LIMITED` 与 `Retry-After`。

## 5. 构建、启动与验证命令

```powershell
# 1) 构建并运行全部测试（自动读取仓库根目录 .local/test.env，仅测试进程使用）
mvn -f server/pom.xml verify

# 2) 进程级运行时验证（需已构建 server/target/blog-server-0.1.0-SNAPSHOT.jar）
pwsh -File server/scripts/verify-local.ps1

# 3) 手工启动示例：先把 .local/test.env 按首个 '=' 切分注入当前进程环境变量
#    （不要打印变量值），再执行：
java -jar server/target/blog-server-0.1.0-SNAPSHOT.jar
```

- 测试进程通过 `LocalTestEnvironment.Initializer` 读取 `.local/test.env`：跳过注释/空行，按**首个 `=`** 切分，注入 `DB_URL`、`DB_USER`、`DB_PASSWORD`、`JWT_SECRET`、`ADMIN_USERNAME`、`ADMIN_PASSWORD`，作为最高优先级属性源；缺失键只报键名，不回显值。
- `verify-local.ps1` 会连续启动打包后的 jar 两次（同库重启），并检查回环监听、接口契约、日志脱敏与 Flyway 重启幂等；脚本不输出任何密码/令牌。
- 迁移验证只操作 `127.0.0.1:13316/blog_test`，不使用 Flyway `clean`、不执行 `DROP`；`spring.flyway.clean-disabled=true`、`validate-on-migrate=true`、`baseline-on-migrate=false`。

## 6. HTTP 接口契约

JSON UTF-8；成功直接返回对象；错误统一返回 `{code, message, requestId}`；`X-Request-Id` 由服务端生成并写入响应头与访问日志（忽略客户端传入值）。ID 为十进制字符串，时间为 ISO-8601 UTC。

| 方法 | 路径 | 认证 | 成功 | 主要错误 |
|---|---|---|---|---|
| GET | `/api/v1/health` | 无 | 200 `{status:"UP"}` | 503 `SERVICE_UNAVAILABLE` |
| POST | `/api/v1/admin/auth/login` | 无 | 200 `{accessToken, expiresAt, username}` | 400 `VALIDATION_ERROR`、401 `INVALID_CREDENTIALS`、429 `RATE_LIMITED` |
| GET | `/api/v1/admin/auth/me` | Bearer | 200 `{username, role:"ADMIN"}` | 401 `UNAUTHORIZED`、403 `FORBIDDEN` |
| POST | `/api/v1/admin/auth/logout` | Bearer | 204 无响应体 | 401 `UNAUTHORIZED`、403 `FORBIDDEN` |

统一错误码：`VALIDATION_ERROR`、`INVALID_CREDENTIALS`、`RATE_LIMITED`、`UNAUTHORIZED`、`FORBIDDEN`、`NOT_FOUND`、`METHOD_NOT_ALLOWED`、`UNSUPPORTED_MEDIA_TYPE`、`SERVICE_UNAVAILABLE`、`INTERNAL_ERROR`。

约定细节：

- 登录请求 `{username, password}`：`username` 非空且 ≤64 字符，`password` 非空且 ≤72 字节；JSON 数字/布尔不得隐式转字符串；非法输入统一 400 `VALIDATION_ERROR`。
- 错误密码、不存在用户、禁用账号在登录时均返回同一 401 `INVALID_CREDENTIALS`（统一文案，未知用户也做 BCrypt 比对以减小时序差异）。
- 登录成功响应无 `Set-Cookie`、无 CORS 响应头；JWT 仅由调用方保存在内存中，刷新页面需重新登录；服务端不保存会话（无状态 Bearer）。
- JWT：HS256，默认 15 分钟；Claims 包含 `iss`、`sub`（用户名）、`role`、`ver`（token 版本）、`iat`、`exp`。每次请求校验签名、算法、签发方、过期时间，并回查数据库校验账号 `enabled=true` 且 `token_version` 与 `ver` 一致。
- 注销在事务内执行 `token_version = token_version + 1`，该账号全部已签发令牌立即失效（包括本次令牌）；重放 `/me` 或 `/logout` 均 401 `UNAUTHORIZED`。
- 后台路径 `/api/v1/admin/**` 除登录外强制 Bearer；行为 `USER` 的有效签名令牌访问后台返回 403 `FORBIDDEN`。
- CSRF 关闭、CORS 关闭、Session 策略 `STATELESS`、禁用 Basic/Form 登录；无认证 Cookie。

## 7. 持久化与首次引导

`V1__create_admin_user.sql`：

| 列 | 定义 |
|---|---|
| `id` | `BIGINT NOT NULL AUTO_INCREMENT` 主键 |
| `username` | `VARCHAR(64) NOT NULL`，唯一键 `uk_admin_user_username` |
| `password_hash` | `VARCHAR(100) NOT NULL`（BCrypt，实际 60 字符，`$2a$` 前缀） |
| `enabled` | `TINYINT(1) NOT NULL` |
| `token_version` | `INT NOT NULL` |
| `created_at` | `DATETIME(3) NOT NULL`（UTC 写入） |
| `updated_at` | `DATETIME(3) NOT NULL`（UTC 写入） |

- 表为空时由 `AdminBootstrapRunner` 从 `ADMIN_USERNAME` / `ADMIN_PASSWORD` 创建首个管理员；变量缺失或非法则启动失败，**禁止默认密码**。
- 表非空时跳过引导，不覆盖已有账号；重启不会重复插入。
- `V2` 及后续迁移由 T04 等模块评审后顺序追加；禁止重写已应用迁移。

## 8. 文档与日志

- 本地文档：`http://127.0.0.1:8080/doc.html`（Knife4j）、`http://127.0.0.1:8080/v3/api-docs`（OpenAPI JSON）、`/swagger-ui.html`。
- 访问日志单行格式：`http_request requestId=... method=... path=... status=... durationMs=... client=...`，同时通过 MDC 将 `requestId` 写入应用日志前缀。
- **不记录**请求体、`Authorization` 头、令牌、密码、JWT 密钥或数据库密码；异常处理不向客户端泄漏内部细节。
- 错误文案资源位于 `src/main/resources/i18n/messages{,_en,_ja}.properties`，默认中文。

## 9. 已执行的验证（2026-12-16，本机）

> 数据库：`127.0.0.1:13316/blog_test`（MySQL 8.0.41），验证前为全新空库；未触碰现有 MySQL80、未 clean/drop、未删除数据。

### 9.1 自动化测试

命令：`mvn -f server/pom.xml verify`（多次重复执行，含在已有迁移与管理员数据之上的重复运行）

结果：`BUILD SUCCESS`，`Tests run: 27, Failures: 0, Errors: 0, Skipped: 0`。

| 测试类 | 数量 | 覆盖 |
|---|---|---|
| `FoundationIntegrationTest` | 10 | 真实 HTTP + 真实库：健康检查、正确/错误登录、统一错误结构、参数错误（空/超长/类型错误/中文超 72 字节/非法 JSON/415/405/404）、未认证、畸形/错签/错签发方/过期/错版本/未知用户令牌、403、注销与重放、禁用账号、请求 ID 防伪造与唯一性、本地 OpenAPI/Knife4j、无 Cookie/CORS |
| `RateLimitIntegrationTest` | 1 | 3 次/2 秒窗口：第 4 次即使凭据正确也 429 + `Retry-After`；伪造 `X-Forwarded-For`/`Forwarded` 仍限流；窗口过期后可再次登录 |
| `MigrationRestartIntegrationTest` | 1 | 同一数据库连续启动两次完整应用上下文（随机端口、真实 Tomcat）：Flyway V1 仅 1 条成功记录、无 V2、无失败迁移；管理员始终 1 行；二次启动凭据仍可登录；本地文档开启、禁用配置下文档 404 |
| `JwtServiceTest` / `JwtPropertiesTest` / `LoginRateLimiterTest` | 6 | HS256 签发/解析/15 分钟、过期/错签发方/非 HS256/篡改/畸形令牌拒绝、≥32 字节密钥与 TTL 校验、限流窗口与按来源隔离 |
| `AdminBootstrapRunnerTest` | 3 | 空表缺凭据启动失败且不插入、非空表跳过、首次插入 BCrypt 哈希与初始版本 0 |
| `HealthServiceTest` / `GlobalExceptionHandlerTest` | 6 | 数据库探活成功/失败、503 `SERVICE_UNAVAILABLE` 映射、未预期异常 500 `INTERNAL_ERROR` 不泄漏异常细节、错误体与 `X-Request-Id` 一致 |

日志脱敏扫描（Maven 完整日志）：`DB_PASSWORD`、`JWT_SECRET`、`ADMIN_PASSWORD` 与 JWT 字面量均未出现；Flyway 默认日志会打印不含用户/密码的 JDBC URL 与 schema 名 `blog_test`。

### 9.2 进程级运行时验证

命令：`pwsh -File server/scripts/verify-local.ps1`

结果：全部断言通过，脚本退出成功（`run1` 与 `run2` 两次进程启动）：

- 监听地址仅 `127.0.0.1:8080`，关闭后端口释放。
- 健康检查 200 `UP`；未认证 401；空请求体 400；错误密码 401；正确登录 200（响应字段齐全、约 15 分钟过期、无 Cookie/CORS）；`/me` 200 `ADMIN`；本地 `/v3/api-docs`、`/doc.html` 200；注销 204；注销后 `/me` 与 `/logout` 重放均 401。
- 日志脱敏：`run1` 日志不含 `DB_PASSWORD`、`JWT_SECRET`、`ADMIN_PASSWORD`、实际访问令牌、提交的错误密码；访问日志捕获 12 条 `http_request` 行且带服务端 `requestId`。
- 重启：第二次启动健康检查与登录/`/me` 正常；日志显示 `Successfully validated 1 migration`、`Current version of schema ...: 1`、`Schema ... is up to date. No migration necessary.`，无重复迁移。

### 9.3 数据库只读核验

- `SHOW TABLES`：仅 `admin_user`、`flyway_schema_history`（无 V2 业务表）。
- `admin_user`：1 行；`password_hash` 前缀 `$2a$`、长度 60；`enabled=1`。
- `flyway_schema_history`：仅 `version=1`、`description=create admin user`、`success=1`。

验证日志位于（已被 `.gitignore` 忽略）：`server/target/verify-final.log`、`server/target/runtime-verify/run1.out.log`、`server/target/runtime-verify/run2.out.log`、`server/target/surefire-reports/`。

## 10. 已知限制与说明

- 真实 503 路径未通过停库验证（遵守不修改/不停止现有数据库的约束）；由 `HealthServiceTest` 与 `GlobalExceptionHandlerTest` 覆盖探活失败与 503 错误体映射。
- 首次空表引导仅在首次运行时对真实库执行；后续重复验证覆盖“表非空跳过引导/重启幂等”，空表缺凭据与首次插入分支由 `AdminBootstrapRunnerTest` 覆盖。
- 限流为进程内内存实现，应用重启后清零，多实例部署不共享计数（当前阶段不引入 Redis）。
- 注销使该账号全部会话失效（契约要求），没有单会话黑名单或刷新令牌接口。
- Mockito 在 JDK 24 上使用 inline mock maker 自附加，测试日志有一条 self-attaching 警告，不影响结果；未来升级 JDK 时需按 Mockito 文档改用 agent。
- 测试会临时将管理员 `enabled` 置 0 再恢复、并递增 `token_version`，均不破坏数据且已验证可重复运行。
- 未启动或修改任何已存在的 MySQL80 实例；未修改 `server/` 之外的文件；未执行 Git 提交或部署。

## 11. 第二阶段（T04）· 文章、分类标签、归档与中文搜索

按 `docs/CORE.md` 新增文章发布与阅读契约，`V1` 保持不变，新增 `V2__create_article_taxonomy.sql`。

### 11.1 迁移 V2

- 表：`category`、`tag`、`article`、`article_tag`（`article_tag` 复合主键 `(article_id, tag_id)`，反向索引 `(tag_id, article_id)`）。
- `article`：`slug` 唯一；`idx_article_status_published (status, published_at, id)`、`idx_article_updated (updated_at, id)`、`idx_article_category (category_id, status, published_at, id)`；`FULLTEXT ft_article_search (title, excerpt, markdown) WITH PARSER ngram`；CHECK 约束保证状态只能为 `DRAFT/PUBLISHED`、`published_at` 与状态一致、`view_count >= 0`。
- 时间字段以 UTC 存入 `DATETIME(3)`；归档按月按 `Asia/Shanghai`（UTC+8）换算。

### 11.2 新增接口

| 方法 | 路径 | 认证 | 成功 | 主要错误 |
|---|---|---|---|---|
| GET | `/api/v1/articles?page=&size=&q=&categoryId=&tagId=&month=` | 无 | 200 `{items,page,size,total}`（Summary） | 400 `VALIDATION_ERROR` |
| GET | `/api/v1/articles/{slug}` | 无 | 200 Detail | 404 `ARTICLE_NOT_FOUND` |
| POST | `/api/v1/articles/{slug}/views` | 无 | 200 `{viewCount}` | 404 `ARTICLE_NOT_FOUND` |
| GET | `/api/v1/categories`、`/api/v1/tags` | 无 | 200 CountedTerm[] | — |
| GET | `/api/v1/archives` | 无 | 200 `[{month,articleCount}]` | — |
| GET | `/api/v1/admin/articles?page=&size=&q=&status=` | ADMIN | 200 分页 AdminSummary | 400、401、403 |
| GET | `/api/v1/admin/articles/{id}` | ADMIN | 200 AdminDetail | 400、401、403、404 `ARTICLE_NOT_FOUND` |
| POST | `/api/v1/admin/articles` | ADMIN | 201 AdminDetail | 400、401、403、409 `SLUG_CONFLICT` |
| PUT | `/api/v1/admin/articles/{id}` | ADMIN | 200 AdminDetail | 400、401、403、404、409 |

- 统一错误新增 `ARTICLE_NOT_FOUND`（404）与 `SLUG_CONFLICT`（409），中/英/日文案同步。
- 全部成功体直接返回对象；ID 为十进制字符串，计数为数字，时间为 ISO-8601 UTC。
- `POST /views` 仅对已发布文章原子递增 `view_count` 并返回最新值；详情 GET 不计数。
- 编辑输入校验：`title` 必填去首尾空白后 1–150 字符；`slug` 1–120 且匹配 `^[a-z0-9]+(-[a-z0-9]+)*$`；`markdown` 原样存储、最多 500000 字符、发布时非空白；`excerpt` 为空（或空白）时由 Markdown 生成纯文本摘要（≤200 字符），手填去首尾空白后 ≤300；`categoryName` 可空，分类与标签名称去空白后 1–40 字符；`tagNames` 去空白去重后至多 12 个；`status` 仅 `DRAFT`/`PUBLISHED`。
- 发布事务：文章写入、按名称查找或创建分类/标签、替换 `article_tag` 关系在同一事务内完成；`slug` 唯一冲突（含新建/替换）整体回滚并返回 409 `SLUG_CONFLICT`。
- 发布时间：首次发布/再发布取当前时间；已发布编辑保持原 `publishedAt`；撤回清空 `publishedAt`；草稿/撤回文章不出现在任何公开接口、关联、计数、归档、搜索中。
- 列表/详情：公开列表按 `publishedAt DESC, id DESC`，非空筛选取交集；管理列表按 `updatedAt DESC, id DESC`；详情 `previous` 较旧、`next` 较新；`related` 至多 4 项，优先同标签（共享标签数降序，再发布时间/id 降序）再同分类，不含自己与未发布文章。
- 中文搜索（MySQL 8.0.41，`ngram` ACTIVE，`ngram_token_size=2`）：`q` 去首尾空白后最多 100 字符，覆盖 `title/excerpt/markdown`，全部参数化；正常多字查询以 `MATCH ... AGAINST (? IN NATURAL LANGUAGE MODE)` 作为候选过滤，并 `AND` 转义字面 `LIKE ... ESCAPE '!'` 强制连续字面匹配，因此仅命中任一重叠 bigram、并非连续出现的文章不会返回；当 ngram 候选计数为 0（单字、短停用词如 `at`/`is`、符号如 `C++` 等无法覆盖的字符串）时，服务自动回退为纯转义字面匹配。查询含 `%` 或 `_` 时直接关闭 MATCH 分支，确保通配字符按字面匹配、不扩大结果。EXPLAIN 实测新的 `MATCH AND literal` 查询仍使用 `ft_article_search` 全量索引。实测证据见 `server/evidence/T04-ngram-evidence.sql` 与同名 `.txt`（含确定性部分重叠反例，探测数据行在脚本首尾自行清理）。
- OpenAPI 覆盖全部新增公开/管理路径、请求/响应 schema 与 `bearerAuth` 管理端安全要求；仅 `local` profile 开放。

### 11.3 测试

- `mvn -f server/pom.xml verify`：当前 63 个测试，覆盖单元校验/摘要/搜索转义、真实 HTTP + 真实 MySQL 的公开与管理文章、分类标签、归档跨月、访问量并发原子递增、分页与筛选交集、草稿泄漏、撤回、权限 401/403、重复 slug 与失败回滚、ngram 连续字面匹配/确定性部分重叠反例/单字/停用词/符号/通配符、OpenAPI 与中英日错误文案、Flyway V1/V2 重启幂等及表/索引断言。
- 文章集成测试使用唯一 `t04-<runToken>` 前缀并在 `@AfterEach` 仅删除自身创建的 `article/article_tag/tag/category` 行；不使用 Flyway clean/drop，不改动已有数据。真实 HTTP 每个请求独立提交事务，且 InnoDB FULLTEXT 不检索未提交行（已实测），因此未用测试级事务回滚，而采用自有数据清理；纯校验/摘要/转义逻辑为无数据库单元测试。
- 证据与报告见 `server/T04-REPORT.md`、`server/evidence/` 与 `server/target/`（被 `.gitignore` 忽略）。

### 11.4 运行注意

- 若本机 8080 正运行旧的可执行 jar（`server/target/blog-server-0.1.0-SNAPSHOT.jar`），Windows 会锁定该文件导致 `spring-boot:repackage` 重命名失败；需先停止旧服务再执行 `mvn -f server/pom.xml verify`。不要在未停旧进程时反复构建覆盖该 jar。

## 12. 第三阶段（T07M）· 媒体图片与 V3

按 `docs/BACKOFFICE.md` 实现媒体 API、`StorageService` 本地存储与 `V3__create_media.sql`；`V1`/`V2` 未改动。

### 12.1 迁移 V3

- 新增 `media` 表：`id BIGINT AUTO_INCREMENT`、`storage_key CHAR(32)` 唯一、`original_name VARCHAR(255)`、`mime_type VARCHAR(32)`、`size_bytes BIGINT`、`width/height INT`、`created_at DATETIME(3)`（UTC）。
- 索引：`uk_media_storage_key (storage_key)`、`idx_media_created (created_at, id)`、`idx_media_original_name (original_name)`。
- CHECK 约束：`storage_key` 长度 32、`mime_type` 仅 `image/png`/`image/jpeg`、`size_bytes` 1–8388608、宽高 1–8192 且总像素 ≤ 20000000。

### 12.2 接口

| 方法 | 路径 | 认证 | 成功 | 主要错误 |
|---|---|---|---|---|
| POST | `/api/v1/admin/media` | ADMIN | 201 `Media` | 400 `VALIDATION_ERROR`/`INVALID_IMAGE`、401、403、413 `FILE_TOO_LARGE`、415 |
| GET | `/api/v1/admin/media?page=&size=&q=` | ADMIN | 200 分页 `Media` | 400、401、403 |
| DELETE | `/api/v1/admin/media/{id}` | ADMIN | 204 无响应体 | 400、401、403、404 `MEDIA_NOT_FOUND`、409 `MEDIA_IN_USE` |
| GET | `/api/v1/media/{key}` | 无 | 200 规范化图片字节（`image/png` 或 `image/jpeg`） | 404 `MEDIA_NOT_FOUND` |

- `Media = {id,originalName,mimeType,sizeBytes,width,height,url,createdAt}`；`id` 为十进制字符串，`url` 固定 `/api/v1/media/{key}`，`key` 为小写 32 位随机十六进制串；`sizeBytes` 是规范化后实际返回字节数；`createdAt` 为 UTC ISO-8601。
- 上传仅接受 `multipart/form-data` 单个 `file` 字段（拒绝多余字段、多文件、错误字段名、缺失文件、非 multipart 415）；`originalName` 去除路径分隔符前后仅保留文件名（控制字符、空名、`.`/`..`、超过 255 字符拒绝）。
- 实际内容校验：仅按解码器识别的真实 PNG/JPEG 接受（忽略文件名扩展名与客户端 Content-Type），伪造图片/SVG/GIF/BMP 等 400 `INVALID_IMAGE`；上传原始文件大小、每边 8192 像素、总像素 2000 万、规范化后大小均受限，超限 413 `FILE_TOO_LARGE`。
- 规范化：用 ImageIO 读取像素后重绘到新画布并按格式重编码（PNG 保留透明通道；JPEG 以质量 0.92 重编码），源 EXIF/COM/tEXt 等元数据全部丢弃；规范化结果 ≤ 8 MiB。JPEG EXIF Orientation 不会应用到像素（随元数据一起移除），见报告风险。
- 列表：`page` 默认 1、`size` 默认 20 最大 100；`q` 去首尾空白后最多 100 字符，按 `original_name` 包含匹配（字面转义 `%`/`_`/`!`，不成为通配符）；按 `created_at DESC, id DESC` 排序；拒绝未知/重复参数。
- 删除：存在任意文章（含草稿）的 `title/excerpt/markdown` 含固定媒体 URL 时 409 `MEDIA_IN_USE`；`MediaReferenceChecker` 为 T07S 配置引用检查预留扩展点；成功后同时删除元数据与存储对象（存储删除失败时事务回滚保留元数据）。
- `StorageService` 抽象（`put/get/delete/exists`）当前由 `LocalStorageService` 实现：可配置 `app.media.storage-dir`（环境变量 `MEDIA_STORAGE_DIR`，默认 `./data/media`，目录在首次写入时创建）；对象路径 `<root>/<key前两位>/<key>`；key 白名单校验、拒绝根/分片/对象符号链接、拒绝路径逃逸；写入先落到分片内临时文件再原子移动且不覆盖已有对象；随机 key 冲突重试；异常信息与 API 响应均不含磁盘路径。上传后元数据写入失败会补偿删除已写入对象。

### 12.3 配置与 OpenAPI

- `application.yml`：`spring.servlet.multipart.max-file-size=8MB`、`max-request-size=10MB`、`server.tomcat.max-swallow-size=16MB`（保证超限上传收到统一 413 JSON 而非连接重置）；`app.media.storage-dir=${MEDIA_STORAGE_DIR:./data/media}`。
- `GlobalExceptionHandler` 新增 `MaxUploadSizeExceededException -> 413 FILE_TOO_LARGE`、`MultipartException -> 400 VALIDATION_ERROR`；`ApiErrorController` 的容器 413 也映射 `FILE_TOO_LARGE`；统一错误新增 `MEDIA_NOT_FOUND`、`MEDIA_IN_USE`、`INVALID_IMAGE`、`FILE_TOO_LARGE`，中/英/日文案同步。
- OpenAPI 文档新增 `/api/v1/admin/media`（GET/POST）、`/api/v1/admin/media/{id}`（DELETE，`bearerAuth`）、`/api/v1/media/{key}`（GET 公开）与 `Media` schema（不含 storageKey/磁盘路径）。

### 12.4 测试与验证

- `mvn -f server/pom.xml verify`（连续运行两次，第二次验证 V3 迁移幂等）：**BUILD SUCCESS，Tests run: 96, Failures: 0, Errors: 0, Skipped: 2**（2 个符号链接用例因 Windows 当前用户无创建符号链接权限被 JUnit assumption 跳过）。
- 新增单元测试：`ImageNormalizerTest`（PNG/JPEG 规范化、去元数据、伪造格式、超限/像素/边长、边界 8192）、`LocalStorageServiceTest`（读写删、拒绝覆盖、非法 key/路径、根/对象符号链接跳过）、`MediaServiceTest`（Mockito：上传失败补偿、存储失败不写元数据、key 冲突重试、原名净化、引用删除、通配符转义、缺失资源）、`GlobalExceptionHandlerTest` 追加 413/畸形 multipart。
- 新增集成测试：`MediaIntegrationTest`（真实 HTTP + MySQL + 临时存储目录：上传/立即公开访问/去元数据/响应无磁盘路径、伪 PNG 检测、认证 401/403、参数与未知字段校验、超限 413、列表顺序/分页/通配符字面过滤、草稿/已发布/摘录/标题引用保护、删除与缺失）、`MediaRestartIntegrationTest`（同库同临时目录重启两次：V3 不重复、媒体元数据与规范化字节持久、重启后删除清理）、`MediaOpenApiIntegrationTest`（文档/schema/security 与三语错误文案）；`MigrationRestartIntegrationTest` 更新为 V1/V2/V3 三次成功迁移并断言 media 表列/索引/CHECK 约束。
- 测试使用唯一 `t07m-<runToken>` 前缀，`@AfterEach` 仅清理自有 article/tag/category/media 行与自有存储对象；存储根均为系统临时目录并在类结束后删除；未使用 Flyway clean/drop，未修改已有数据。只读核验隔离库：`flyway_schema_history` V1/V2/V3 均 success=1 且无失败记录；`media` 表 0 行；无 `t07m-%` 残留文章；管理员仍 1 行。详细记录见 `server/T07M-REPORT.md`。
