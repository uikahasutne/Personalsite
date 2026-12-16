# 工程架构
Monorepo：apps/web（Vue 3 + TypeScript + Vite + Tailwind CSS + Pinia + Vue Router），apps/admin（同基础栈 + Element Plus），server（Spring Boot 3.x、MyBatis-Plus、MySQL 8、Spring Security、JWT、BCrypt、Flyway、OpenAPI/Knife4j），infra（Compose 与配置），scripts（备份恢复），docs。选择兼容且受支持的具体版本并锁定依赖；建议 Java 21 LTS，实际版本由 Coordinator 核实后记录。
后端模块化单体：article、taxonomy、moment、music、game、album、project、profile、link、interaction、media、auth、settings、statistics。模块内按 controller/service/mapper/domain/dto 分层；跨模块使用明确服务接口，禁止循环依赖。公共层仅放必要基础设施。初期不引入 Redis、MQ、微服务。
REST API 使用 /api/v1 与 /api/v1/admin 路径区分；定义分页、错误码、校验、统一异常、请求日志、OpenAPI 契约。前端 API 客户端集中处理错误；前台与后台共享渲染逻辑或独立公共包，避免重复 Markdown 实现。
数据模型建议：admin_user、article、category、tag、article_tag、moment、music、game、album、album_photo、project、friend_link、comment、guestbook、reaction、media、site_setting、visit_stat。明确外键、唯一键、索引、发布/审核状态、时间字段、事务边界；实际 DDL 由契约任务确定。全文搜索先验证 MySQL 中文检索能力（如 ngram FULLTEXT），不满足则记录替代方案，不默认引入 ES。
StorageService 抽象上传、读取、删除；初期本地存储，预留 MinIO/OSS 实现，数据库保存媒体元数据与稳定引用。限制类型、大小，防路径穿越和恶意上传。Markdown/HTML/Mermaid 安全渲染，防 XSS；管理员 JWT 有有效期和退出策略，BCrypt 密码散列，限制登录频率；明确 token 存储、CORS、CSRF 策略，禁止默认弱密码。访客互动限流和审核，统计最小化个人数据。
本地运行支持独立启动三个应用，提供 .env.example、开发代理、数据库迁移、健康检查和 Compose 持久卷。密钥不入库；备份数据库、媒体和配置，提供恢复验证脚本。暂不公开部署。
