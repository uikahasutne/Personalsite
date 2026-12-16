# 个人博客 · 本地开发

第一阶段提供访客入口、外观偏好、站点状态与管理员认证。内容发布和阅读按 [开发路线](docs/ROADMAP.md) 分阶段接入。进度见 [PROGRESS](docs/PROGRESS.md)，恢复开发先读 [HANDOFF](docs/HANDOFF.md)。

## 本机启动

使用 Node 24.13.0、pnpm 12.11.2、JDK 24.0.1（编译目标 21）、Maven 3.9.12、MySQL 8 和 PowerShell 7.2+。以下命令均从仓库根目录执行。

1. 运行 `pnpm install --frozen-lockfile`。
2. 新环境按 [数据库说明](infra/README.md) 生成根目录 .env 并启动 Compose，默认 127.0.0.1:13306/personalsite。已有本项目隔离测试库时可直接使用 .local/test.env 和 13316/blog_test，跳过 Compose。两套配置不要混用。
3. 在专用终端启动后端。以下读取脚本适用于项目生成的无引号、每行一项的配置。首次启动自动迁移，管理员表为空时使用所选文件中的 ADMIN_USERNAME 与 ADMIN_PASSWORD 初始化账号。

```powershell
$config = '.env' # 本项目已有隔离测试环境时改成 '.local/test.env'
$keys = 'DB_URL','DB_USER','DB_PASSWORD','JWT_SECRET','ADMIN_USERNAME','ADMIN_PASSWORD'
$values = @{}
foreach ($line in Get-Content -LiteralPath $config -ErrorAction Stop) {
    $name, $value = $line -split '=', 2
    if ($name -in $keys) { $values[$name] = $value }
}
foreach ($name in $keys) {
    if ([string]::IsNullOrWhiteSpace($values[$name])) { throw "缺少 $name" }
    [Environment]::SetEnvironmentVariable($name, $values[$name], 'Process')
}
mvn -f server/pom.xml spring-boot:run
```

4. 在两个新终端分别执行 `pnpm --filter @blog/web dev` 和 `pnpm --filter @blog/admin dev`。打开 [访客端](http://127.0.0.1:5173/) 与 [管理端](http://127.0.0.1:5174/)。两者代理 /api 到 [本地服务](http://127.0.0.1:8080/api/v1/health)。刷新管理端需重新登录，退出将注销该账号的全部会话。
5. 在各终端用 Ctrl+C 停止对应应用。若使用 Compose，运行 `docker compose --env-file .env -f infra/compose.yaml stop` 保留数据。

## 检查

前端依次运行 `pnpm lint`、`pnpm typecheck`、`pnpm build`。后端测试要求单独的 127.0.0.1:13316/blog_test 实例和 .local/test.env，包含上面六项变量。测试会写入管理员数据并撤销测试令牌，使用专用空库。运行 `mvn -f server/pom.xml verify`，进程级验证另见 [后端说明](server/README.md)。请勿将凭据、令牌、日志或数据库文件提交到仓库。
