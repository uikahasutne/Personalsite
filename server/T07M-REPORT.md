# T07M · 媒体图片 API、StorageService 与 Flyway V3 交付报告

## 任务与模型
- 任务：`T07M`（仅 `server/`，媒体与 V3）；任务 ID `task_ece4ab567db1`，Dispatch `ctx_32aa42c85b66`；Coordinator 会话 `orca_session_id:9c2fb689-b1d9-4ae6-83b1-333c1f2a66f2`；本 Worker 会话 `orca_session_id:d57baa15-c6de-4a30-9daa-fe4bf799bd5c`。
- 模型：DeepSeek Harness `deepseek-v4-flash`；未使用子代理/辅助 Worker。
- 依赖与契约：`docs/BACKOFFICE.md`（T07M 媒体契约）、`docs/FOUNDATION.md`、`docs/CORE.md`、`docs/ARCHITECTURE.md`、`docs/ACCEPTANCE.md`、`AGENTS.md`、`WORKER.md`。T06 已通过。
- 范围与约束：本 Worker 只修改/新增 `server/` 下文件；未提交 Git、未改根依赖/锁、未重启现有服务、未注销共享账号、未直接修改业务数据（测试只通过真实 API/自有记录清理与临时目录）、未打印 `.local/test.env` 凭据。工作区中 `apps/admin/` 的并发改动属于其他 Worker，本任务未触碰。

## 实现摘要
- **Flyway V3**：新增 `server/src/main/resources/db/migration/V3__create_media.sql`，`V1`、`V2` 未改。`media` 表含 8 列、唯一 `storage_key`、`(created_at,id)` 排序索引、`original_name` 索引与 4 个 CHECK（key 长度、MIME、大小、尺寸/总像素上限）。
- **媒体模块** `com.personalsite.blog.media`：
  - `controller/AdminMediaController`：`POST /api/v1/admin/media`（multipart 单 `file`，201）、`GET /api/v1/admin/media?page=&size=&q=`（200 分页，按 `created_at DESC, id DESC`，`q` 字面转义 LIKE 通配符，拒绝未知/重复参数）、`DELETE /api/v1/admin/media/{id}`（204 无响应体）。均受现有 `/api/v1/admin/**` ADMIN Bearer 保护。
  - `controller/PublicMediaController`：`GET /api/v1/media/{key}`，无认证，返回规范化图片字节；`Content-Type` 取数据库检测值，`Cache-Control: public, max-age=31536000, immutable`、`X-Content-Type-Options: nosniff`；不返回文件名/磁盘路径/存储键。
  - `service/ImageNormalizer`：使用 ImageIO 从内容识别真实格式（仅 PNG/JPEG；忽略扩展名与客户端 Content-Type）；解码前读取头部尺寸并按每边 ≤8192、总像素 ≤2000 万拒绝解压炸弹；解码后重绘到新画布重编码（PNG 保留透明通道；JPEG 质量 0.92），不携带源元数据（EXIF/COM/tEXt 等被剥离）；限制原始与规范化字节 ≤8 MiB。
  - `service/MediaService`：原名净化（仅保留文件名、拒绝控制字符/空名/`.`/`..`/超 255 字符）；规范化后随机生成 32 位小写十六进制 key（`SecureRandom`）；先写存储再写元数据，元数据插入失败补偿删除已写对象；存储冲突重试且绝不覆盖；删除前遍历 `MediaReferenceChecker`，引用返回 409 `MEDIA_IN_USE`；列表/公开读取/删除映射 `MEDIA_NOT_FOUND`/`VALIDATION_ERROR`/`INTERNAL_ERROR`。
  - `storage/StorageService` 抽象（`put/get/delete/exists`）与 `LocalStorageService` 本地实现：可配置根目录（`app.media.storage-dir` / `MEDIA_STORAGE_DIR`，默认 `./data/media`，首次写入才创建）；对象路径 `<root>/<key前两位>/<key>`；key 白名单、拒绝根/分片/对象符号链接与路径逃逸、写入使用分片内临时文件＋原子移动不覆盖、异常消息不含磁盘路径。
  - `service/MediaReferenceChecker` 扩展接口：`ArticleMediaReferenceChecker`（`article` 模块）检查所有文章（含草稿）`title/excerpt/markdown` 中的固定媒体 URL；T07S 可直接新增配置引用检查 Bean。
  - `domain/MediaAsset`、`dto/Media`（字段严格 `{id,originalName,mimeType,sizeBytes,width,height,url,createdAt}`）、`mapper/MediaMapper`（参数化 SQL）。
- **错误与国际化**：`ApiException` 新增 `MEDIA_NOT_FOUND`（404）、`MEDIA_IN_USE`（409）、`INVALID_IMAGE`（400）、`FILE_TOO_LARGE`（413）；`GlobalExceptionHandler` 新增 `MaxUploadSizeExceededException -> 413 FILE_TOO_LARGE` 与 `MultipartException -> 400 VALIDATION_ERROR`；`ApiErrorController` 补容器 413 映射；中/英/日 `messages*.properties` 同步 4 个错误键。
- **配置**：`application.yml` 增加 `spring.servlet.multipart.max-file-size=8MB`、`max-request-size=10MB`、`server.tomcat.max-swallow-size=16MB`、`app.media.storage-dir=${MEDIA_STORAGE_DIR:./data/media}`。
- **OpenAPI**：管理媒体路径声明 `bearerAuth`，公开媒体路径无安全要求；`Media` schema 文档化；`OpenApiConfig` 描述补充媒体；仅 `local` profile 开放保持原样。

## 修改/新增文件（全部位于 server/）
新增：
- `server/src/main/resources/db/migration/V3__create_media.sql`
- `server/src/main/java/com/personalsite/blog/media/domain/MediaAsset.java`
- `server/src/main/java/com/personalsite/blog/media/dto/Media.java`
- `server/src/main/java/com/personalsite/blog/media/mapper/MediaMapper.java`
- `server/src/main/java/com/personalsite/blog/media/controller/AdminMediaController.java`
- `server/src/main/java/com/personalsite/blog/media/controller/PublicMediaController.java`
- `server/src/main/java/com/personalsite/blog/media/service/ImageNormalizer.java`
- `server/src/main/java/com/personalsite/blog/media/service/MediaReferenceChecker.java`
- `server/src/main/java/com/personalsite/blog/media/service/MediaService.java`
- `server/src/main/java/com/personalsite/blog/media/storage/StorageService.java`
- `server/src/main/java/com/personalsite/blog/media/storage/StorageException.java`
- `server/src/main/java/com/personalsite/blog/media/storage/StorageObjectExistsException.java`
- `server/src/main/java/com/personalsite/blog/media/storage/LocalStorageService.java`
- `server/src/main/java/com/personalsite/blog/article/service/ArticleMediaReferenceChecker.java`
- `server/src/test/java/com/personalsite/blog/support/MediaFixtures.java`
- `server/src/test/java/com/personalsite/blog/media/service/ImageNormalizerTest.java`
- `server/src/test/java/com/personalsite/blog/media/service/MediaServiceTest.java`
- `server/src/test/java/com/personalsite/blog/media/storage/LocalStorageServiceTest.java`
- `server/src/test/java/com/personalsite/blog/integration/MediaIntegrationSupport.java`
- `server/src/test/java/com/personalsite/blog/integration/MediaIntegrationTest.java`
- `server/src/test/java/com/personalsite/blog/integration/MediaRestartIntegrationTest.java`
- `server/src/test/java/com/personalsite/blog/integration/MediaOpenApiIntegrationTest.java`
- `server/T07M-REPORT.md`

修改：
- `server/src/main/java/com/personalsite/blog/article/mapper/ArticleMapper.java`（仅新增 `countByMediaUrl`）
- `server/src/main/java/com/personalsite/blog/common/error/ApiException.java`
- `server/src/main/java/com/personalsite/blog/common/error/GlobalExceptionHandler.java`
- `server/src/main/java/com/personalsite/blog/common/error/ApiErrorController.java`
- `server/src/main/java/com/personalsite/blog/common/openapi/OpenApiConfig.java`
- `server/src/main/resources/application.yml`
- `server/src/main/resources/i18n/messages.properties`、`messages_en.properties`、`messages_ja.properties`
- `server/src/test/java/com/personalsite/blog/common/error/GlobalExceptionHandlerTest.java`
- `server/src/test/java/com/personalsite/blog/integration/MigrationRestartIntegrationTest.java`
- `server/README.md`

未修改：`V1`/`V2`、根 `pom.xml`/锁/配置、其他模块、`apps/`、`docs/`、服务进程或数据库既有数据。

## 接口/迁移变化
- 新增 4 个 HTTP 操作：`POST/GET /api/v1/admin/media`、`DELETE /api/v1/admin/media/{id}`、`GET /api/v1/media/{key}`；错误码新增 `MEDIA_NOT_FOUND`/`MEDIA_IN_USE`/`INVALID_IMAGE`/`FILE_TOO_LARGE`。
- 新增 Flyway `V3__create_media.sql`；无既有表变更。
- 新增 `MediaReferenceChecker` 服务扩展点供 T07S 配置引用保护接入。
- 新增可选环境变量 `MEDIA_STORAGE_DIR`（默认相对工作目录 `./data/media`）；未加入 FOUNDATION 六变量契约，不提供默认值时仍可启动（首次上传时创建）。

## 实际执行命令与结果
| 命令 | 退出码 | 结果 |
|---|---|---|
| `mvn -f server/pom.xml -q -DskipTests compile`（需提升沙箱权限写 `server/target`） | 0 | 主代码编译通过 |
| `mvn -f server/pom.xml -q -Dtest='ImageNormalizerTest,LocalStorageServiceTest,MediaServiceTest,GlobalExceptionHandlerTest' test` | 0 | 单元测试通过（ImageNormalizer 5、MediaService 10、LocalStorageService 5 中 2 跳过、GlobalExceptionHandler 4） |
| `mvn -f server/pom.xml -q -Dtest='MediaIntegrationTest,MediaRestartIntegrationTest,MediaOpenApiIntegrationTest,MigrationRestartIntegrationTest' test` | 0 | 12 个集成测试通过（MediaIntegration 7、MediaRestart 1、MediaOpenApi 3、MigrationRestart 1） |
| `mvn -f server/pom.xml verify`（第一次） | 0 | **BUILD SUCCESS，Tests run: 96, Failures: 0, Errors: 0, Skipped: 2**，jar 打包成功 |
| `mvn -f server/pom.xml verify`（第二次，验证迁移幂等） | 0 | **BUILD SUCCESS，Tests run: 96, Failures: 0, Errors: 0, Skipped: 2**；Flyway 重新校验 3 个迁移，schema 已为 3，无重复执行 |
| 独立日志扫描 `ADMIN_PASSWORD`/`JWT_SECRET`/`DB_PASSWORD`（仅进程内比较，不打印值） | 0 | `t07m-verify.log`、`t07m-verify-second.log`、`t07m-media-it.log` 命中均为 0 |
| 只读数据库核验（MySQL CLI，仅 SELECT/SHOW） | 0 | `flyway_schema_history`：V1/V2/V3 均 `success=1`、无失败记录；`media` 表 0 行；无 `t07m-%` 文章残留；`admin_user` 1 行；`media` 表结构/索引/CHECK 与 V3 一致 |

- 测试用临时目录：每个媒体测试类使用 `Files.createTempDirectory("t07m-media-...")` 作为 `app.media.storage-dir`，`@AfterAll` 删除；运行后 `server/data` 与根 `data` 均未生成。
- 测试数据隔离：媒体集成测试以唯一 `t07m-<runToken>` 前缀命名，`@AfterEach` 仅删除自有 `article_tag/article/tag/category/media` 行并通过注入的 `StorageService.delete` 清理自有对象；重启测试在 finally 中仅删自有 `original_name` 行。未使用 Flyway clean/drop、未触碰 T04/T05/T06/T06E 数据。
- 现有 8080 服务在测试前后均保持运行，未被重启或停止；本轮未执行真实登出/注销。

## 验证证据要点
- **上传/公开访问**：PNG（带 tEXt 元数据）上传 201，`originalName` 去除 `C:\fakepath\..\` 路径，`mimeType=image/png`，尺寸/大小正确，响应/响应头/列表均不含临时存储根路径或 `storageKey`；上传后无需认证立即 `GET /api/v1/media/{key}` 返回 200 `image/png`、`sizeBytes` 等于返回字节数、`tEXt` 标记已消失、可重新解码。
- **伪造与格式**：JPEG（带 COM 元数据）伪装 `image/png`/`.png` 文件名上传仍识别为 `image/jpeg`，返回可解码 JPEG 且 COM 标记被移除；纯文本、SVG、GIF、BMP、空文件均 400 `INVALID_IMAGE` 且不落库。
- **认证与参数**：未认证/无效令牌/过期 ADMIN 401；USER 令牌 403；缺失/多余文本字段/多文件/错误字段名 400 `VALIDATION_ERROR`；JSON/TEXT 非 multipart 415 `UNSUPPORTED_MEDIA_TYPE`；非法/超长/控制字符原名 400；路径穿越原名安全净化为 basename；列表未知/重复/越界参数与删除未知查询参数 400。
- **限制**：8192×1 PNG 接受（side 边界）；8193×1、头部长宽 8193、5000×4001（>2000 万像素）400 `INVALID_IMAGE`；8 MiB+1 上传 413 `FILE_TOO_LARGE`（统一 JSON 错误体、requestId 匹配、无 Cookie/CORS），且不落库。
- **列表**：按 `created_at DESC, id DESC` 排序（含同时间 id 倒序）、分页 page/size、`q` 去空白并按原名包含匹配；字面 `%`/`_` 查询不被当作通配符（对照诱饵文件名验证）；`Media` 字段严格匹配契约。
- **引用删除**：未引用媒体删除 204 无响应体、公开 GET 404、存储对象移除、重复删除/缺失 404、非法 id 400；草稿 Markdown 引用、已发布引用、摘要引用、标题引用均 409 `MEDIA_IN_USE` 且媒体仍公开与落库；移除最后引用后删除成功并移除对象。
- **重启与迁移**：双上下文同库同临时目录重启：V3 只执行一次、`media` 表存在、重启后公开图片字节与首次完全一致、后台列表元数据一致、重启后删除清理元数据与文件；`MigrationRestartIntegrationTest` 断言 V1/V2/V3 各成功一次、总计 3 次、无失败迁移、`media` 8 列/唯一索引/排序索引/原名索引/4 个 CHECK。
- **OpenAPI/文案**：`/v3/api-docs` 含 4 个媒体操作、管理操作 `bearerAuth`、公开 GET 无 security、`Media` schema 含 8 字段且不含 `storageKey`/`path`；4 个错误键中/英/日 12 条文案与 HTTP 英文错误响应验证。
- **失败补偿**：单元测试验证元数据插入失败时调用存储删除补偿（同 key），存储写入失败时不调用元数据插入；key 冲突重试生成新 key 绝不覆盖；无效原名/空文件/超限/伪造图片在存储前拒绝。

## 风险与未验证范围
1. **符号链接单测跳过 2 项**：当前 Windows 用户无创建符号链接权限，`LocalStorageServiceTest` 的根符号链接与对象符号链接用例被 JUnit assumption 跳过；代码已通过 `Files.isSymbolicLink` + `NOFOLLOW_LINKS` + `toRealPath().startsWith(rootReal)` 校验根/分片/对象，非法 key 与路径逃逸已测。需在支持符号链接的环境（如 Linux 或开启开发者模式）补跑这两项验证。
2. **EXIF Orientation / 色彩配置**：按“解码再编码去元数据”实现，EXIF Orientation 与 ICC 等元数据一并移除但未按 Orientation 旋转像素；带旋转标记的手机 JPEG 规范化后可能方向变化。如需视觉方向保持，后续应在解码后应用 Orientation。
3. **删除存储失败回滚**：`MediaService.delete` 依赖 Spring `@Transactional` 在存储删除异常时回滚元数据删除（单元测试验证了上传补偿与引用/删除逻辑，未在真实文件系统上注入删除失败验证事务回滚）。必要时可在 T11/后续测试用故障注入补验。
4. **伪造/畸形图片内存**：解码前按头部尺寸限制 ≤20MP（约 80MB 像素缓冲），可防常见解压炸弹；极端畸形文件仍依赖 ImageIO 解码器健壮性及 8 MiB 输入上限，未做模糊测试。
5. **存储根默认值**：默认 `./data/media` 相对进程工作目录，T11 备份/恢复需覆盖该目录或显式配置 `MEDIA_STORAGE_DIR`；当前未修改 Compose/`.env.example`（范围仅 `server/`）。
6. **查询性能**：`q` 为 `%like%` 前导通配，规模增大后索引不可用；当前媒体库规模可接受，后续可评估全文/前缀方案。
7. **删除接口无批量/回收站**，与契约一致；其他媒体类型（音视频/文档）按模块扩展尚未支持。
8. 测试进程日志包含 Spring Boot 自动生成的临时安全密码提示（既有现象），不包含 `.local/test.env` 凭据；已独立扫描三份测试日志确认无凭据值。
9. 当前 8080 运行中的旧服务未重启，因此媒体接口尚未在既有 8080 进程上做进程级运行验证；所有新接口均通过随机端口真实 Tomcat + 真实 MySQL 集成测试与 OpenAPI 测试验证，完整前台/管理端联调由 T07A/T07E/T07W/T07I 进行。

## 后续建议（T07S / T11）
- T07S 新增 `V4__...site_setting` 时保持 V1–V3 不变；实现一个 `MediaReferenceChecker` Bean 检查配置中 `logo/avatar/backgrounds` 等 URL 引用，并保留 `ArticleMediaReferenceChecker`，使删除冲突覆盖配置与文章（含草稿）。
- T07S 更新 `MigrationRestartIntegrationTest` 为 V1–V4 四次成功迁移（当前断言精确 3 次），并为配置引用 409 增加集成测试。
- T11 备份/恢复脚本纳入可配置媒体存储目录与 `MEDIA_STORAGE_DIR` 环境变量，演练媒体元数据与规范化文件一致性。
