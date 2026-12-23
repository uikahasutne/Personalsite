param(
    [ValidateSet('Start', 'Backup', 'Verify', 'Restore')][string]$Action = 'Start',
    [string]$BackupPath,
    [switch]$ConfirmRestore
)

#Requires -Version 7.0
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot
$BackupPath = if ($BackupPath) { $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($BackupPath) }
Set-Location -LiteralPath $projectRoot
. "$PSScriptRoot/local-content-backups.ps1"

if ($Action -in 'Verify', 'Restore' -and !$BackupPath) {
    throw '请通过 -BackupPath 指定备份目录。'
}
if ($Action -eq 'Verify') {
    Assert-ContentBackup $BackupPath
    return
}
if ($Action -eq 'Restore' -and !$ConfirmRestore) {
    throw '恢复会新建本机数据库和独立媒体目录。请先 Verify，再用 -ConfirmRestore 确认。'
}

$config = @{}
foreach ($line in Get-Content -LiteralPath .env) {
    if ($line -match '^([A-Z_]+)=(.*)$') { $config[$Matches[1]] = $Matches[2] }
}
if ($config.DB_URL -notmatch '^jdbc:mysql://127\.0\.0\.1:13306/personalsite(?:\?[^#]*)?$' -or
    !$config.DB_USER -or !$config.DB_PASSWORD) {
    throw 'Expected the local personalsite database on port 13306.'
}

if ($Action -eq 'Restore') {
    Restore-ContentBackup $BackupPath $config.MYSQL_ROOT_PASSWORD
    return
}

$mediaSetting = $env:APP_MEDIA_STORAGE_DIR ?? $env:MEDIA_STORAGE_DIR ?? $config.MEDIA_STORAGE_DIR ?? './data/media'
if ([string]::IsNullOrWhiteSpace($mediaSetting)) { throw '媒体目录不能为空。' }
$mediaPath = [IO.Path]::GetFullPath($mediaSetting.Trim(), $projectRoot)
$backupRoot = Join-Path $projectRoot '.local/backups'

if ($Action -eq 'Backup') {
    New-ContentBackup $backupRoot $mediaPath $config
    return
}

function Test-ContentPort([int]$Port) {
    return [bool](Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue)
}

if (Test-ContentPort 8080) { throw 'Port 8080 is occupied. Check the running backend before starting.' }
$jar = (Resolve-Path server/target/blog-server-0.1.0-SNAPSHOT.jar).Path
$data = (Resolve-Path .local/author-db).Path
if (!(Test-ContentPort 13306)) {
    Start-Process mysqld -WindowStyle Hidden -ArgumentList "--no-defaults --datadir=`"$data`" --bind-address=127.0.0.1 --mysqlx=OFF --port=13306"
    for ($i=0; $i -lt 30 -and !(Test-ContentPort 13306); $i++) { Start-Sleep -Seconds 1 }
}
if (!(Test-ContentPort 13306)) { throw 'MySQL did not start.' }
New-ContentBackup $backupRoot $mediaPath $config -Daily
foreach ($key in 'DB_URL','DB_USER','DB_PASSWORD','JWT_SECRET','ADMIN_USERNAME','ADMIN_PASSWORD') {
    if (!$config[$key]) { throw "Missing $key" }
    [Environment]::SetEnvironmentVariable($key, $config[$key], 'Process')
}
foreach ($key in 'DB_MIGRATION_USER','DB_MIGRATION_PASSWORD') {
    [Environment]::SetEnvironmentVariable($key, $config[$key], 'Process')
}
$env:MEDIA_STORAGE_DIR = $mediaPath
$env:APP_MEDIA_STORAGE_DIR = $mediaPath
java -jar $jar
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
