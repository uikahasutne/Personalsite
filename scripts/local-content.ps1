param([ValidateSet('Start','Backup')][string]$Action = 'Start')
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot)
$config = @{}
foreach ($line in Get-Content -LiteralPath .env) {
    if ($line -match '^([A-Z_]+)=(.+)$') { $config[$Matches[1]] = $Matches[2] }
}
if ($config.DB_URL -notlike 'jdbc:mysql://127.0.0.1:13306/personalsite[?]*' -or !$config.DB_PASSWORD) {
    throw 'Expected the local personalsite database on port 13306.'
}
function Test-ContentPort([int]$Port) {
    return [bool](Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue)
}
if ($Action -eq 'Backup') {
    $folder = New-Item -ItemType Directory -Force -Path .local/backups
    $path = Join-Path $folder.FullName "personalsite-$(Get-Date -Format yyyyMMdd-HHmmss-fff).sql"
    $original = $env:MYSQL_PWD
    try {
        $env:MYSQL_PWD = $config.DB_PASSWORD
        mysqldump --no-defaults -h 127.0.0.1 -P 13306 -u $config.DB_USER --single-transaction --no-tablespaces --set-gtid-purged=OFF "--result-file=$path.partial" personalsite
        if ($LASTEXITCODE -ne 0) { throw 'Backup failed.' }
        Move-Item -LiteralPath "$path.partial" -Destination $path
        Get-Item -LiteralPath $path | Select-Object Name,Length
    } finally { $env:MYSQL_PWD = $original }
    return
}
$data = (Resolve-Path .local/author-db).Path
if (!(Test-ContentPort 13306)) {
    Start-Process mysqld -WindowStyle Hidden -ArgumentList "--no-defaults --datadir=`"$data`" --bind-address=127.0.0.1 --mysqlx=OFF --port=13306"
    for ($i=0; $i -lt 30 -and !(Test-ContentPort 13306); $i++) { Start-Sleep -Seconds 1 }
}
if (!(Test-ContentPort 13306)) { throw 'MySQL did not start.' }
if (Test-ContentPort 8080) { throw 'Port 8080 is occupied. Check the running backend before starting.' }
$jar = (Resolve-Path server/target/blog-server-0.1.0-SNAPSHOT.jar).Path
foreach ($key in 'DB_URL','DB_USER','DB_PASSWORD','JWT_SECRET','ADMIN_USERNAME','ADMIN_PASSWORD') {
    if (!$config[$key]) { throw "Missing $key" }
    [Environment]::SetEnvironmentVariable($key, $config[$key], 'Process')
}
java -jar $jar
