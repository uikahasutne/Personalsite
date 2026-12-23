# 本机内容库的数据库权限

Windows 原生 MySQL 内容库 `127.0.0.1:13306/personalsite` 可为后台应用和 Flyway 分配不同账号。后台账号在应用库内读取和修改数据，Flyway 账号在应用启动时校验并迁移表结构。两个连接共用 `DB_URL`。`DB_MIGRATION_USER` 和 `DB_MIGRATION_PASSWORD` 都为空或省略时，Flyway 沿用 `DB_USER` 和 `DB_PASSWORD`。启用分离时，迁移账号和应用账号须使用不同的用户名。

## 启用独立账号

先使用 `pwsh -File scripts/local-content.ps1 Backup` 创建现有内容库的备份，再停止后端，保持 MySQL 运行。以下命令用于已有 `personalsite` 库的 Windows 原生实例。用该实例的 MySQL 管理员账号在专用终端登录，按提示输入管理员密码。

```powershell
mysql --no-defaults --protocol=TCP --host=127.0.0.1 --port=13306 --user=root --password
```

在 MySQL 客户端确认 `SELECT @@port, @@datadir;` 指向内容库实例的端口和 `.local/author-db` 数据目录。逐条运行下列语句。`CREATE USER` 为两个新账号分别生成独立密码，并在客户端显示一次。将两组密码保存到本机配置即可。若同名账号已存在，先核对现有账号或改用新名称。

```sql
CREATE USER 'blog_runtime'@'127.0.0.1' IDENTIFIED BY RANDOM PASSWORD;
CREATE USER 'blog_migration'@'127.0.0.1' IDENTIFIED BY RANDOM PASSWORD;

GRANT SELECT, INSERT, UPDATE, DELETE
    ON `personalsite`.* TO 'blog_runtime'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES, CREATE TEMPORARY TABLES
    ON `personalsite`.* TO 'blog_migration'@'127.0.0.1';

SHOW GRANTS FOR 'blog_runtime'@'127.0.0.1';
SHOW GRANTS FOR 'blog_migration'@'127.0.0.1';
```

迁移权限覆盖当前迁移中的表、索引、外键、数据回填和临时表。后续迁移新增操作时可随迁移评审补齐权限。两账号的所有授权都限于 `personalsite` 库。保留管理员账号用于备份恢复等运维操作。

在本机根目录 `.env` 中把 `DB_USER` 和 `DB_PASSWORD` 填为 `blog_runtime` 及其密码，新增 `DB_MIGRATION_USER` 和 `DB_MIGRATION_PASSWORD`，填入 `blog_migration` 及其密码。值沿用项目的无引号、每行一项格式。重新打包并通过 `pwsh -File scripts/local-content.ps1 Start` 启动。若直接运行服务端，也要把新增的两个变量注入服务端进程。

启动后查看 `/api/v1/health`，在后台新建并保存一篇草稿，再运行 `pwsh -File scripts/local-content.ps1 Backup`，检查迁移、应用写入与备份都能完成。需要回到单账号配置时，恢复切换前的 `DB_USER` 和 `DB_PASSWORD`，清空两项迁移变量，然后重启后端。

[MySQL 账号创建](https://dev.mysql.com/doc/refman/8.0/en/create-user.html) · [MySQL 授权](https://dev.mysql.com/doc/refman/8.0/en/grant.html)
