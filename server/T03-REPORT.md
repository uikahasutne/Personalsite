# T03 交付报告

## 任务 ID
- T03（依赖 T01 FOUNDATION）
- Orca task：`task_34ddd7f4813a`，dispatch：`ctx_17f5dfc8c1c7`
- 授权范围：仅 `server/`；未修改范围外文件、未提交 Git、未部署、未修改现有 MySQL80。

## 可见模型设置
- 当前 Worker 会话声明模型：`deepseek-v4-flash`（DeepSeek Harness，root agent `lead`）；未配置子代理或辅助 Worker。
- 工作目录：`A:\Personalsite`；OS：Windows 11；JDK 24.0.1；Maven 3.9.12；编译 release 21。
- 说明：本环境的 Windows 沙箱 ACL 授权失败（`grantWrite(A:\Personalsite)` Win32 error 5），因此构建/测试/Orca 命令通过提升权限执行；未影响仓库内容。

## 实现摘要
按 `docs/FOUNDATION.md` 契约完成第一阶段后端：
- Spring Boot 3.5.16 + MyBatis-Plus 3.5.19 + Flyway V1 + Spring Security 无状态认证 + BCrypt + HS256 JWT（15 分钟、版本/管理员状态校验）+ OpenAPI/Knife4j（仅本地 profile）+ 请求日志 + 统一错误。
- 接口：`GET /api/v1/health`、`POST /api/v1/admin/auth/login`、`GET /api/v1/admin/auth/me`、`POST /api/v1/admin/auth/logout`。
- 统一错误 `{code,message,requestId}`，服务端生成并记录 `X-Request-Id`；不记录请求体/令牌/密码。
- 登录按来源限流（`remoteAddr`，忽略转发头），超限 429 + `Retry-After`；首次空表仅从环境引导管理员，无默认密码；注销事务递增 `token_version` 立即撤销全部会话。
- 额外加固：显式 `DataSourceConfig` 使用 `DB_URL/DB_USER/DB_PASSWORD`，避免本机环境已存在的 `SPRING_DATASOURCE_URL/USERNAME` 劫持数据源；Jackson 禁止数字/布尔隐式转字符串；文档关闭时守卫过滤器统一返回 404。

## 修改文件（全部位于 `server/`）
- 构建与文档：`server/pom.xml`、`server/README.md`、`server/T03-REPORT.md`
- 验证脚本：`server/scripts/verify-local.ps1`
- 主代码（36 个源文件）：
  - `server/src/main/java/com/personalsite/blog/BlogServerApplication.java`
  - `auth/config/{JwtProperties,BootstrapProperties,RateLimitProperties}.java`
  - `auth/controller/AdminAuthController.java`
  - `auth/domain/{AdminUser,AdminPrincipal}.java`
  - `auth/dto/{LoginRequest,LoginResponse,MeResponse}.java`
  - `auth/mapper/AdminUserMapper.java`
  - `auth/security/{SecurityConfig,JwtAuthenticationFilter,LoginRateLimitFilter,RestAuthenticationEntryPoint,RestAccessDeniedHandler}.java`
  - `auth/service/{AdminAuthService,AdminBootstrapRunner,JwtService,LoginRateLimiter,InvalidTokenException}.java`
  - `health/controller/HealthController.java`、`health/service/HealthService.java`、`health/dto/HealthResponse.java`
  - `common/config/{DataSourceConfig,JacksonConfig}.java`
  - `common/error/{ApiException,RateLimitExceededException,ErrorResponse,RestErrorWriter,GlobalExceptionHandler,ApiErrorController}.java`
  - `common/openapi/{OpenApiConfig,OpenApiDocsGuardFilter}.java`
  - `common/web/{RequestIdFilter,ApiMessageResolver}.java`
- 资源：
  - `server/src/main/resources/application.yml`、`application-local.yml`
  - `server/src/main/resources/db/migration/V1__create_admin_user.sql`
  - `server/src/main/resources/i18n/messages{,_en,_ja}.properties`
- 测试（11 个源文件）：
  - `server/src/test/java/com/personalsite/blog/support/{LocalTestEnvironment,TestJwtFactory}.java`
  - `server/src/test/java/com/personalsite/blog/integration/{FoundationIntegrationTest,RateLimitIntegrationTest,MigrationRestartIntegrationTest}.java`
  - `server/src/test/java/com/personalsite/blog/auth/config/JwtPropertiesTest.java`
  - `server/src/test/java/com/personalsite/blog/auth/service/{AdminBootstrapRunnerTest,JwtServiceTest,LoginRateLimiterTest}.java`
  - `server/src/test/java/com/personalsite/blog/common/error/GlobalExceptionHandlerTest.java`
  - `server/src/test/java/com/personalsite/blog/health/HealthServiceTest.java`

未新增/修改 `server/` 之外的任何文件（根 `pnpm-lock.yaml`、`pnpm-workspace.yaml`、`apps/` 为其他并行 Worker 改动，未触碰）。

## 接口或迁移变化
- 新增 HTTP 接口：`GET /api/v1/health`；`POST /api/v1/admin/auth/login`；`GET /api/v1/admin/auth/me`；`POST /api/v1/admin/auth/logout`。
- 错误码：`VALIDATION_ERROR`、`INVALID_CREDENTIALS`、`RATE_LIMITED`、`UNAUTHORIZED`、`FORBIDDEN`、`NOT_FOUND`、`METHOD_NOT_ALLOWED`、`UNSUPPORTED_MEDIA_TYPE`、`SERVICE_UNAVAILABLE`、`INTERNAL_ERROR`。
- 迁移：`V1__create_admin_user.sql` 仅创建 `admin_user`（字段、唯一键与非空约束按 FOUNDATION）；未创建 V2（留给 T04）。
- 首次空表由 `ADMIN_USERNAME`/`ADMIN_PASSWORD` 引导，BCrypt 存储；表非空跳过。
- 配置契约：仅读取 `DB_URL`、`DB_USER`、`DB_PASSWORD`、`JWT_SECRET`、`ADMIN_USERNAME`、`ADMIN_PASSWORD`；默认 `server.address=127.0.0.1`、`server.port=8080`、`spring.profiles.default=local`。

## 实际执行命令与结果
1. `mvn -f server/pom.xml verify`（最终一次，工作目录仓库根）
   - 退出码 0，`BUILD SUCCESS`
   - `Tests run: 27, Failures: 0, Errors: 0, Skipped: 0`
   - 分布：`FoundationIntegrationTest` 10、`RateLimitIntegrationTest` 1、`MigrationRestartIntegrationTest` 1、`JwtServiceTest` 2、`JwtPropertiesTest` 3、`AdminBootstrapRunnerTest` 3、`LoginRateLimiterTest` 1、`GlobalExceptionHandlerTest` 2、`HealthServiceTest` 4。
   - 此前多次重复运行同样的 verify 均通过（含在已迁移/已有管理员数据的库上运行），证明可重复。
2. `pwsh -File server/scripts/verify-local.ps1`
   - 成功完成两次进程级启动验证（`run1`/`run2`），无失败断言。
   - 覆盖：仅回环监听 127.0.0.1、健康检查、401/400/401 登录、正确登录、`/me`、本地 OpenAPI/Knife4j、注销 204、令牌/注销重放 401、日志脱敏、重启幂等。
3. MySQL 只读核验（`127.0.0.1:13316/blog_test`，未输出凭据）
   - `SHOW TABLES`：`admin_user`、`flyway_schema_history`。
   - `admin_user` 1 行；`password_hash` 前缀 `$2a$`、长度 60；`enabled=1`。
   - `flyway_schema_history`：`version=1`、`description=create admin user`、`success=1`（1 条记录）。
4. 日志脱敏扫描
   - Maven 完整日志与运行时日志：`DB_PASSWORD`、`JWT_SECRET`、`ADMIN_PASSWORD`、访问令牌、提交的错误密码均未出现。
   - 说明：Flyway 默认 INFO 日志打印不含用户/密码的 JDBC URL 与 schema 名 `blog_test`（与 DB_USER 字符串相同，属数据库名而非凭据输出）。

调试期间发现并修复的问题（保留复现信息）：
- 首次 verify 因本机存在 `SPRING_DATASOURCE_URL/USERNAME` 环境变量，Boot 宽松绑定将数据源重定向到不可达地址（`Connect timed out`）；改为 `DataSourceConfig` 直接绑定契约变量后通过。
- Jackson 默认把 JSON 数字/布尔转字符串导致 `{"username":1,"password":true}` 返回 401 而非 400；增加严格 Textual coercion 配置后返回 400 `VALIDATION_ERROR`。
- Knife4j UI 静态资源在禁用配置下仍可由静态资源处理器返回 `/doc.html` 200；增加 `OpenApiDocsGuardFilter`，非本地时统一 404 `NOT_FOUND`。
- 1 次测试断言与 1 次限流单测断言修正后全绿；一次中间失败运行导致 12 个用例因上下文阈值跳过，根因同为上述环境变量劫持，修复后全部执行。

## 截图或验证证据（文本）
- 测试报告：`server/target/surefire-reports/`（`Tests run` 汇总见上）。
- 最终 Maven 日志：`server/target/verify-final.log`（`BUILD SUCCESS`、27 tests）。
- 运行时日志：`server/target/runtime-verify/run1.out.log`、`server/target/runtime-verify/run2.out.log`。
  - 访问日志示例：`http_request requestId=3df0936e-d70e-428b-9c53-51848549c136 method=GET path=/api/v1/health status=200 durationMs=56 client=127.0.0.1`。
  - 重启证据（run2）：`Successfully validated 1 migration`、`Current version of schema `blog_test`: 1`、`Schema `blog_test` is up to date. No migration necessary.`。
- 数据库状态证据：仅 `admin_user`/`flyway_schema_history` 两张表；管理员 1 行；BCrypt `$2a$` 60 字符；Flyway V1 成功 1 次。
- 以上日志/报告均位于被 `.gitignore` 忽略的 `server/target/`，不包含任何凭据值。

## 风险与未完成项
- 真实 503（数据库探活失败）未通过停止数据库验证（遵守不改现有 MySQL80 的约束），仅由单元测试覆盖 `HealthService` 失败与 503 错误体映射。
- 空表首次引导只在首次真实运行发生；后续验证覆盖非空跳过/重启幂等，首次插入与缺凭据失败由单元测试覆盖。
- 限流为单实例内存计数，重启清零；未引入 Redis/分布式限流（当前阶段约束）。
- 注销撤销该账号全部会话（按契约），无刷新令牌/单会话撤销。
- Mockito 在 JDK 24 自附加警告（仅测试日志）。
- 本地文档默认随 `local` profile 开放；生产部署（不在本任务范围）必须使用非 `local` profile 或显式关闭，且 App 仅绑定回环地址。
- 本任务不含前端联调、文章 V2 及后续模块接口、E2E 浏览器检查（由后续任务负责）。

## 后续建议
- T04 按契约新增 `V2` 迁移（不要重写 V1）；控制器/服务使用现有 `DataSource`、MyBatis-Plus 与统一异常/错误码体系。
- Coordinator 集成前可重新执行 `mvn -f server/pom.xml verify` 与 `pwsh -File server/scripts/verify-local.ps1` 复核；确认后更新 TASKS/PROGRESS 并将 T03 标记通过。
- 若后续引入 CI 或生产 profile，保持 `ADMIN_*` 仅首次引导注入并轮换密钥；不要将 `.local/test.env` 纳入版本控制。
