# infra — 本地 MySQL 8 开发实例

本目录只提供本地开发用 MySQL 8 的 Compose 定义与启动恢复说明，不负责服务端启动、Flyway 迁移或备份脚本（分别由 `server/` 与后续 `scripts/` 任务负责）。版本与边界遵循 `docs/FOUNDATION.md`、`docs/ARCHITECTURE.md` 与 `docs/DECISIONS.md`（ADR-006）。

## 文件

- `infra/compose.yaml`：固定版本 `mysql:8.0.41`、命名持久卷、健康检查、仅回环端口映射与必填变量校验。
- 根 `.env.example`：Compose 与服务端共用的环境变量模板；敏感字段留空，需用下文脚本或手工在根 `.env` 中填入独立随机值（`.env` 已被 `.gitignore` 忽略）。

## 边界与安全

- **不启动、不修改现有 MySQL80（3306）与 `.local` 隔离测试实例**（`127.0.0.1:13316` 的 `blog_test`，见 `.local/test.env`）。本 Compose 实例默认使用 `127.0.0.1:13306`，二者相互独立。
- 端口映射固定绑定 `127.0.0.1`，不向其他网卡开放；禁止改为 `0.0.0.0`，不用于公开部署。
- `.env`、备份文件与 `.local/` 不入库；日志、报告与提交中不得出现真实密码、JWT 密钥或 `.local/test.env` 的内容。
- 下文运维命令通过容器内环境变量认证，不在命令行参数、文档或 Git 中出现密码。

## 环境变量（根 `.env`）

| 变量 | 必需 | 默认 | 用途与约束 |
|---|---|---|---|
| `DB_PORT` | 否 | `13306` | 宿主机回环端口，映射容器 3306；修改时必须同步修改 `DB_URL` |
| `MYSQL_ROOT_PASSWORD` | 是 | 示例留空 | Compose MySQL root 密码，仅用于初始化与运维；填入独立随机值 |
| `MYSQL_DATABASE` | 是 | 无 | 首次初始化创建的应用库名，须与 `DB_URL` 中的库名一致 |
| `DB_USER` | 是 | 无 | 服务端 `DB_USER`，同时映射为 Compose 的 `MYSQL_USER`；禁止用 `root` |
| `DB_PASSWORD` | 是 | 示例留空 | 服务端 `DB_PASSWORD`，同时映射为 Compose 的 `MYSQL_PASSWORD`；填入独立随机值 |
| `DB_URL` | 是（服务端） | 无 | 服务端 JDBC 地址，如 `jdbc:mysql://127.0.0.1:13306/personalsite?...`；端口、库名与上表一致，不含密码 |
| `JWT_SECRET` | 是（服务端） | 示例留空 | HS256 签名密钥，至少 32 字节；填入独立随机值 |
| `ADMIN_USERNAME` | 是（服务端） | 无 | 首次空表引导的管理员用户名，仅在 `admin_user` 为空时生效 |
| `ADMIN_PASSWORD` | 是（服务端） | 示例留空 | 首次空表引导的管理员密码，禁止默认弱密码；填入独立随机值 |

服务端变量名与 `docs/FOUNDATION.md` 及服务端注入的 6 个变量（`DB_URL`、`DB_USER`、`DB_PASSWORD`、`JWT_SECRET`、`ADMIN_USERNAME`、`ADMIN_PASSWORD`）完全一致；`server/src/main/resources/application.yml` 读取同名环境变量，Compose 直接复用 `DB_USER`、`DB_PASSWORD`，避免应用凭据与容器初始化凭据漂移。Spring Boot 不自动加载根 `.env`，需按 `server/` 的启动说明将变量注入服务端进程。`.local/test.env` 仅供隔离测试实例使用，不要复制到 `.env`，也不要打印其内容。

## 创建 `.env`（PowerShell 7.2+）

`.env.example` 中的 `MYSQL_ROOT_PASSWORD`、`DB_PASSWORD`、`JWT_SECRET`、`ADMIN_PASSWORD` 故意留空；空值会被 `infra/compose.yaml` 的必填校验（`${VAR:?}`）拒绝，因此不能用示例文件直接初始化已知密码。不要用 `Copy-Item`/`cp` 覆盖已有 `.env`。

在仓库根目录用 PowerShell 7.2+（`pwsh`）运行下面脚本：它使用 `RandomNumberGenerator.GetBytes` 为 4 个敏感字段分别生成独立随机值（JWT 为 32 字节，其余各 24 字节，均编码为十六进制），先写唯一命名的临时文件再用不覆盖的 `System.IO.File::Move` 重命名为 `.env`；已存在 `.env` 时拒绝覆盖，且不会回显任何密钥值。

```powershell
if ([version]$PSVersionTable.PSVersion -lt [version]'7.2') { throw '需要 PowerShell 7.2+（RandomNumberGenerator.GetBytes）' }
$templatePath = Join-Path (Get-Location) '.env.example'
$envPath = Join-Path (Get-Location) '.env'
if (-not (Test-Path -LiteralPath $templatePath -PathType Leaf)) { throw '未找到 .env.example，请在仓库根目录执行' }
if (Test-Path -LiteralPath $envPath) { throw '.env 已存在，拒绝覆盖；如需重建请先手动备份并移走现有 .env' }

function New-HexSecret([int]$ByteCount) {
    [Convert]::ToHexString([System.Security.Cryptography.RandomNumberGenerator]::GetBytes($ByteCount))
}
$secrets = [ordered]@{
    MYSQL_ROOT_PASSWORD = New-HexSecret 24
    DB_PASSWORD         = New-HexSecret 24
    JWT_SECRET          = New-HexSecret 32
    ADMIN_PASSWORD      = New-HexSecret 24
}
$content = Get-Content -LiteralPath $templatePath -Raw -Encoding utf8
foreach ($name in $secrets.Keys) {
    $pattern = '(?m)^' + [regex]::Escape($name) + '=(?=\r?$)'
    if ([regex]::Matches($content, $pattern).Count -ne 1) { throw "模板中 $name 必须恰好有一行空值" }
    $content = [regex]::Replace($content, $pattern, ($name + '=' + $secrets[$name]))
}
if ($content -match '(?m)^(MYSQL_ROOT_PASSWORD|DB_PASSWORD|JWT_SECRET|ADMIN_PASSWORD)=(?=\r?$)') { throw '敏感字段仍为空，拒绝写入' }

$tempPath = Join-Path (Get-Location) ('.env.tmp-' + [guid]::NewGuid().ToString('N'))
try {
    [System.IO.File]::WriteAllText($tempPath, $content, [System.Text.UTF8Encoding]::new($false))
    [System.IO.File]::Move($tempPath, $envPath, $false)
} finally {
    if (Test-Path -LiteralPath $tempPath) { Remove-Item -LiteralPath $tempPath -Force }
}
Write-Output '已创建 .env（4 个独立随机密钥已写入，未回显）；请勿提交或分享该文件。'
```

- 若 `.env` 已存在，脚本直接报错退出且不修改原文件；如确需重建，先手动备份并移走旧文件，不要用复制命令覆盖。
- 手工填写时也应确保四项敏感值互不相同且来自密码学随机源（例如 `openssl rand -hex 32`），不要把随机值输出到日志或聊天。
- 启动前用 `docker compose --env-file .env -f infra/compose.yaml config -q` 校验配置；失败时不要打印 `.env` 或真实密钥。

## 启动

前置：已安装 Docker Desktop / Docker Engine 与 Compose v2（`docker compose version` 可用）。

1. 在仓库根目录按上文创建根 `.env`（不会覆盖已有 `.env`），再执行 `docker compose --env-file .env -f infra/compose.yaml config -q` 校验配置。
2. 启动并等待健康：`docker compose --env-file .env -f infra/compose.yaml up -d --wait`。
3. 查看状态与日志：`docker compose --env-file .env -f infra/compose.yaml ps`，期望状态为 `healthy`；异常时看 `docker compose --env-file .env -f infra/compose.yaml logs mysql`。
4. 健康后再启动服务端（见 `server/README.md`），由 Flyway 迁移并首次引导管理员；本目录不执行迁移、不创建业务表。
5. 核对仅监听回环：`Get-NetTCPConnection -LocalPort 13306 -State Listen` 应显示 `127.0.0.1`（若改了 `DB_PORT` 则查对应端口）。

首次初始化由官方镜像根据 `MYSQL_DATABASE`、`DB_USER`、`DB_PASSWORD` 创建数据库和账号；这些变量只在数据目录为空时生效。

## 停止、重启与持久化

- 停止但保留数据：`docker compose --env-file .env -f infra/compose.yaml stop`
- 移除容器但保留数据卷：`docker compose --env-file .env -f infra/compose.yaml down`（**不要加 `-v`**）
- 数据卷 `personalsite-mysql-data` 挂载到容器 `/var/lib/mysql`，`down`、容器重建与再次 `up` 都不会丢数据；可用 `docker volume inspect personalsite-mysql-data` 查看。
- 危险操作：`down -v` 会删除卷及全部本地数据，仅可在确认放弃数据并重新初始化时使用；绝不对 MySQL80 或 13316 隔离测试实例执行任何停止、清理或重建。

## 启动恢复说明

- **重启恢复**：服务配置了 `restart: unless-stopped`。Docker 引擎或主机重启后会自动拉起容器；等待 `ps` 显示 `healthy` 后再启动或使用服务端。若未自动拉起，在根目录执行 `up -d`。
- **不健康排查**：先看 `ps` 与 `logs mysql`。常见原因：端口被占用（修改 `DB_PORT` 并同步 `DB_URL`，且避开 3306 与 13316）、磁盘空间不足、数据卷权限异常、首次初始化时间超过 `start_period: 30s`（等待健康重试完成，最多约 10 次 × 10s）。
- **修改凭据**：MySQL 官方镜像只在空数据目录初始化时应用 `MYSQL_*`。已有数据卷时修改 `.env` 不会自动修改数据库账号；请先备份，再在容器内用 `ALTER USER` 同步（示例：`docker compose --env-file .env -f infra/compose.yaml exec mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -e "ALTER USER ..."'`，具体账号名与密码由操作者填入并注意 shell 历史），或确认可丢弃数据后 `down -v` 重建。修改后同步更新 `.env` 中的 `DB_USER`、`DB_PASSWORD`、`DB_URL`。
- **数据卷丢失或损坏**：先确认卷是否存在；再从备份恢复（见下节）。恢复后由服务端校验 Flyway 迁移历史与 `/api/v1/health`，不手工跳过已应用迁移。
- **镜像升级/回退**：固定 `mysql:8.0.41`，不要改用 `latest`。升级前先完整备份；MySQL 不支持简单降级数据目录，回退应切回旧镜像并恢复旧备份。

## 备份与恢复（本地开发数据，非生产方案）

备份目录使用 `.local/backups/`（已忽略，不入库）。在仓库根目录用 PowerShell 7（`pwsh`，避免 Windows PowerShell 5 管道编码问题）执行；命令本身不含密码，容器内用环境变量认证。备份文件含业务数据，不要提交 Git 或分享。

备份：

```powershell
$backupDir = Join-Path (Get-Location) '.local\backups'
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$finalPath = Join-Path $backupDir "personalsite-$stamp.sql"
$tempPath = "$finalPath.$([guid]::NewGuid().ToString('N')).tmp"
New-Item -ItemType Directory -Force -Path $backupDir -ErrorAction Stop | Out-Null
if (Test-Path -LiteralPath $finalPath) { throw "目标备份已存在，拒绝覆盖：$finalPath" }


try {
    & docker compose --env-file .env -f infra/compose.yaml exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysqldump -uroot --default-character-set=utf8mb4 --single-transaction --routines --triggers --databases "$MYSQL_DATABASE"' > $tempPath
    $dumpExit = $LASTEXITCODE
    if ($dumpExit -ne 0) { throw "备份失败：mysqldump 退出码 $dumpExit" }
    $tempInfo = Get-Item -LiteralPath $tempPath -ErrorAction SilentlyContinue
    if (-not $tempInfo -or $tempInfo.Length -eq 0) { throw '备份失败：输出为空' }
    Move-Item -LiteralPath $tempPath -Destination $finalPath -ErrorAction Stop
    Write-Output "备份完成：$finalPath（$($tempInfo.Length) 字节）"
} catch {
    Remove-Item -LiteralPath $tempPath -Force -ErrorAction SilentlyContinue
    throw
}
```

说明：备份先写入 `*.sql.<独立标识>.tmp`，只有容器命令退出码为 0 且临时文件非空时才用 `Move-Item` 转正为正式 `.sql`；任一步失败都会删除临时文件并报错，不会留下可能被误用的正式备份。正式文件已存在时拒绝覆盖，执行前需确保 `.env` 已创建且使用 PowerShell 7+。

恢复（会覆盖目标库对象；先停服务端写入并先做一次当前备份）：

```powershell
$dump = Get-Item -LiteralPath '.local\backups\<backup>.sql' -ErrorAction Stop
if ($dump.Length -eq 0) { throw '备份为空' }
Get-Content -LiteralPath $dump.FullName -Raw -Encoding utf8 -ErrorAction Stop | docker compose --env-file .env -f infra/compose.yaml exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot --default-character-set=utf8mb4'
if ($LASTEXITCODE -ne 0) { throw "恢复失败，退出码 $LASTEXITCODE" }
```

恢复后核验：目标库与表存在、`flyway_schema_history` 与预期迁移一致、服务端 `/api/v1/health` 返回 UP。以上恢复流程仅针对 `127.0.0.1:${DB_PORT}` 上的本 Compose 实例，绝不指向 3306 的 MySQL80 或 13316 的隔离测试库。完整备份/恢复脚本与正式演练由后续 `scripts/` 与 T11 负责。

## 验收与交接

- **空值拒绝（预期失败）**：`docker compose --env-file .env.example -f infra/compose.yaml config -q` 应返回非 0，并提示 `MYSQL_ROOT_PASSWORD` 或 `DB_PASSWORD` 必填；这确保示例文件不会被用来初始化已知密码。
- **临时随机值解析（预期成功）**：把 `.env.example` 复制到临时目录，在该目录运行上文“创建 `.env`”脚本生成含独立随机值的临时 `.env`，再在仓库根目录执行 `docker compose --env-file <临时目录>/.env -f infra/compose.yaml config -q`，应返回 0；校验后删除临时目录，全过程不打印或提交密钥。
- **其余验收**：`up -d --wait` 启动、健康检查转 `healthy`、仅回环监听、持久卷跨重启保留、备份/恢复演练需在具备 Docker 的环境按上文步骤执行；若环境无 Docker，按 `WORKER.md` 在交接记录中如实写明未验证项，不将静态解析视为验收通过。
