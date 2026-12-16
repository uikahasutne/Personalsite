# 第一阶段集成契约 · 2026-12-16

## 边界与版本
Node 24.13.0、pnpm 12.11.2。两个应用各自 package.json 固定精确版本，统一 Vue 3、Router 4、Pinia 3、Vite 8、TypeScript 6、Tailwind 4，后台 Element Plus 2。根锁由 Coordinator 在合并依赖后生成。通过 @blog/theme（workspace:*）导入 @blog/theme/tokens.css。html 设置 data-theme 为解析后的 light 或 dark，data-motion 为 off 时禁用动效。断点 48rem、64rem，正文基础 1rem，辅助文字至少 0.875rem。核验 360/390/768/1024/1440。首页插画、Bento 与业务内容留 T05，当前界面只展示真实功能。
本机 JDK 24.0.1，Maven 3.9.12，编译 release 21，Spring Boot 3.5.16 BOM，MySQL 8.0.41，其他精确依赖锁在 pom。应用仅监听回环地址。前台 5173，后台 5174，均代理 /api 至 http://127.0.0.1:8080。

## HTTP
JSON UTF-8。成功直接返回下列对象，错误统一 {code,message,requestId}，X-Request-Id 由服务端生成并记录，不记录请求体、令牌或密码。分页 page 从 1 起，size 默认 20 最大 100，响应 {items,page,size,total}，ID 为十进制字符串，时间 ISO UTC。
- GET /api/v1/health 真实数据库探活，200 {status:"UP"} 或 503 SERVICE_UNAVAILABLE。
- POST /api/v1/admin/auth/login 输入 {username,password}，200 {accessToken,expiresAt,username}。错误凭据统一 401 INVALID_CREDENTIALS，非法输入 400 VALIDATION_ERROR，限流 429 RATE_LIMITED。
- GET /api/v1/admin/auth/me 返回 {username,role:"ADMIN"}。POST /api/v1/admin/auth/logout 返回 204 并立即撤销。后台除登录外强制 Bearer，缺失、无效、过期或已撤销为 401 UNAUTHORIZED，权限不足 403 FORBIDDEN。未知错误 500 INTERNAL_ERROR。
- JWT HS256 至少 32 字节密钥、15 分钟、校验版本与管理员状态。仅内存保存，刷新重新登录。无认证 Cookie，无跨域授权，仅无状态 Bearer 接口关闭 CSRF。登录按来源限速，不信任转发头。开放文档仅本地开发。

## 持久化
V1 仅 admin_user，id BIGINT 主键、username VARCHAR(64) 唯一、password_hash VARCHAR(100) BCrypt、enabled、token_version、created_at、updated_at 均非空。首次空表才从环境引导，禁默认密码；退出事务递增版本使该账号全部会话失效。V2 由 T04 独占，article 关联 category 和 article_tag（文章与标签复合主键，反向索引），slug 唯一，按状态、发布时间、id 索引，发布与关联更新同事务，检索只含已发布，验证中文 ngram。后续迁移按模块评审后顺序追加，禁止重写已应用迁移。
本机 .local/test.env 仅供服务端测试进程按首个等号切分并注入 DB_URL、DB_USER、DB_PASSWORD、JWT_SECRET、ADMIN_USERNAME、ADMIN_PASSWORD。不得打印。仅允许在 127.0.0.1:13316/blog_test 非破坏性验证，禁 clean/drop。
