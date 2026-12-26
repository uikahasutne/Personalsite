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

## 本机写作与备份

这台 Windows 机器的内容库为 `127.0.0.1:13306/personalsite`，数据放在 `.local/author-db`，凭据在根目录 `.env`。测试库使用独立的 `13316/blog_test`。内容库实例和 Compose 使用相同端口，只启动其中一个。重启本机后，在项目根目录使用不同的 PowerShell 终端运行下列命令。

1. `mvn -f server/pom.xml -DskipTests package` 生成服务端程序，随后执行 `pwsh -File scripts/local-content.ps1 Start` 启动已初始化的 MySQL 和后端。
2. `pnpm --filter @blog/admin dev` 启动 [管理端](http://127.0.0.1:5174/)，登录信息对应 `.env` 中的 ADMIN_USERNAME 与 ADMIN_PASSWORD。
3. 在「文章与笔记」中新建草稿，选择发布分区「笔记」，在所属分类里选择或输入书架名称，例如「Java 并发」。标签单独填写。

也可以执行 `node scripts/import-note.mjs "笔记.md" example-note "学习笔记"` 新建草稿。脚本使用首行一级标题或文件名，已有 slug 会停止导入。末尾追加 `--publish` 会直接在本地后台发布。已导入的《JUC篇》沿用 slug `juc`，后续在后台编辑。

### Markdown 图片

本地管理端「导入 Markdown」和命令行导入都会将 Markdown 行内图片、Typora 的 HTML 图片转入媒体库并替换正文链接，原始文件保持不变。相同文件按内容复用。支持单张不超过 8 MB 的 PNG、JPEG 和静态 WebP。WebP 通过 Python 3.11+ 和 Pillow 转成 PNG，转换后同样受 8 MB 限制。导入前请确认稿件中的图片确实可以随稿件公开。

默认可读取 `%APPDATA%\Typora\typora-user-images`。可在项目根目录下的 `.local/image-roots.json` 保存允许读取的目录列表，例如 `["A:/八股笔记"]`。也可以通过环境变量指定目录，在启动管理端的 PowerShell 中设置 `$env:BLOG_IMAGE_ROOTS='A:\八股笔记;A:\博客配图'` 后启动管理端。浏览器不提供所选 Markdown 的完整路径，相对图片地址按配置的目录依次查找。命令行优先从 Markdown 文件所在目录查找。图片缺失时修正路径并重新导入即可。

后端当日首次启动、执行发布命令前都会备份数据库和媒体库。手动备份运行 `pwsh -File scripts/local-content.ps1 Backup`。新版备份保存在 `.local/backups`，保留 7 份日备份和 4 份周备份，原来的 SQL 文件独立保留。备份含私密正文和账号数据，请限制本机访问。

校验用 `pwsh -File scripts/local-content.ps1 Verify -BackupPath <备份目录>`。需要恢复时执行 `pwsh -File scripts/local-content.ps1 Restore -BackupPath <备份目录> -ConfirmRestore`，恢复到新数据库和独立媒体目录，核对后再决定是否切换。数据库账号分离见[本机数据库权限说明](docs/LOCAL-DATABASE-PERMISSIONS.md)。

### 私密稿件和历史

在管理端编辑页选择「设为私密」，通过登录后的预览阅读。私密稿和历史快照专用的本地图片需要有效管理员会话，退出后再次访问返回 404。上传后尚未关联稿件的图片可通过链接访问。公开稿件、公开栏目或站点设置引用的图片仍然公开，请为私密内容单独上传图片。已下载的副本和旧版本缓存不会随权限变更删除。编辑和删除会记录快照，在「历史与回收站」可恢复为新链接的私密副本。快照引用原媒体，删除媒体可能使恢复失败。

公开过的内容转私密时请重新部署，核对旧部署和缓存。若所有稿件都撤下了，默认的空库保护会停止发布，需要先发布一篇公开占位稿或单独下线站点。回滚前确认旧版本没有已撤稿内容。在 Cloudflare Pages 项目 Deployments 中找到对应生产版本并选择 Rollback。

生产构建拒绝疑似密钥、本机路径和意外文件，生成安全响应头、备用域名跳转和 AI 爬虫拒绝规则。robots.txt 只约束遵守该规则的爬虫。资源来源策略处于观察阶段，禁止嵌入、对象和修改基址的策略直接执行。

## 已发布稿件的静态预览

启动本地后端后，在管理端发布至少一篇稿件。稿件根据发布分区进入文章列表或笔记库。生活动态在后台「动态」中选择日常、追番影视或足迹。静态构建同步公开的动态、相册及照片、游戏、音乐、项目和个人简介。演示工作台的浏览器草稿不会参与构建。

- `pnpm --dir apps/web preview:published` 从本地公开接口读取稿件并在 http://127.0.0.1:5198/ 预览。修改文章后需要停止并重新运行。
- `pnpm --dir apps/web build:published` 生成 `apps/web/.local/published-pages-site`。只使用本次命令成功生成的目录。空库、接口错误或读取期间版本变化会中止导出，旧构建可能仍在磁盘上。
- `build:pages` 和 `preview:static` 分别与上述构建和预览命令等效，均从本地公开接口读取稿件。上述命令都不会上传文件。

导出包含公开稿件的 Markdown 正文和摘要。构建会把公开正文引用的媒体库图片复制到 `site-media` 并替换链接。部署整个输出目录即可同时更新正文与图片。外部图片仍使用原地址。撤稿后需要重新构建并更新已发布的站点。

### 从本机管理后台更新公网

后端和本地管理端启动后，打开 http://127.0.0.1:5174 登录。保存公开内容、更新设置或撤稿后，点击「检查并更新」。选「暂不更新」可以继续编辑，之后从顶部「更新站点」重新打开。橙点表示当前浏览器记录过本地修改，不用于比较线上差异。添加媒体、保存草稿和新建私密稿件不弹出同步提示。

- 「仅试构建」使用本地公开接口和生产构建，检查隐私及资源，输出到 `apps/web/.local/admin-pages-site`。不会上传，也不会记录成发布成功。
- 「确认更新公网」会备份数据库及媒体库，构建全站，再用本机 Wrangler 登录上传到 metalpoison 的 main。全部已保存的公开内容会一起更新，包括之前选了暂不更新的内容。未保存的编辑不会上传。公开稿件为空时停止构建。
- 确认有效期为五分钟。公开数据在确认后或构建过程中变化会停止上传，请重新检查。发布中请保持本机服务运行。上次成功时间记录在 `.local/admin-release.json`，只记通过后台完成的发布。
- 上传完成后，后台会核对公网首页的版本、启动脚本和样式表的类型与内容，以及站点配置。若提示已上传但校验未通过，可运行 `node scripts/verify-pages.mjs apps/web/.local/admin-pages-site` 再次核对本机后台最近生成的版本。该命令只读，不会重新部署。
- 若上传失败，在本机终端检查 Wrangler 登录状态及管理端运行日志。修复后重新确认。仅用本机开发服务端口 5174 操作，静态托管的管理页面不具备发布能力。

推送 main、提交 PR 或手动运行 GitHub Actions 的 Blog CI 时，会检查前端类型、代码规范、发布保护、构建和后端单元测试。CI 无需本机数据库、文章、备份和 Cloudflare 令牌。后台发布使用当前本机工作区的访客端代码，包含未提交的修改，不等待 GitHub 检查结果。请先确认本机代码可发布。

### 自己更新 Cloudflare Pages

在本机 PowerShell 进入 `A:\Personalsite`。确认本地后端已启动，在管理端将要公开的稿件或动态设为已发布。可以先用 `pnpm --dir apps/web preview:published` 在本地检查，按 Ctrl+C 停止预览。

```powershell
pwsh -File scripts/publish-pages.ps1 -Publish
```

每次都会从本地公开接口重新构建访客站，再上传到 Cloudflare Pages 的 `metalpoison` 项目生产分支 `main`。省略 `-Publish` 只构建。构建失败会停止上传。若提示未登录，先运行 `npx --registry=https://registry.npmjs.org --yes wrangler@4.176.0 login` 并在浏览器授权，然后重试。

部署成功后打开 [正式站点](https://metalpoison.loc.cc) 检查。管理端、数据库和本机记录留在本地。修改内容、撤稿或更新代码后，需要重新运行发布命令。这个项目用直接上传方式部署，推送 GitHub 不会更新公网，发布命令也不会提交代码。

## 检查

前端依次运行 `pnpm lint`、`pnpm typecheck`、`pnpm build`。后端测试要求单独的 127.0.0.1:13316/blog_test 实例和 .local/test.env，包含上面六项变量。测试会写入管理员数据并撤销测试令牌，使用专用空库。运行 `mvn -f server/pom.xml verify`，进程级验证另见 [后端说明](server/README.md)。请勿将凭据、令牌、日志或数据库文件提交到仓库。
