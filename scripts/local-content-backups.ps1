# Helpers for local-content.ps1. Managed backups are immutable after publication.
$contentBackupName = '^personalsite-backup-v1-([0-9]{8}T[0-9]{9}Z)-[0-9a-f]{32}$'
$contentBackupFormat = 'personalsite-local-backup-v1'
$mediaObjectName = '^[0-9a-f]{32}$'
$contentMysqlOptions = @(
    '--no-defaults', '--protocol=TCP', '--host=127.0.0.1', '--port=13306',
    '--default-character-set=utf8mb4'
)

function Assert-PlainContentPath([string]$Path) {
    for ($current = [IO.Path]::GetFullPath($Path); $current; $current = [IO.Path]::GetDirectoryName($current)) {
        $item = Get-Item -LiteralPath $current -Force -ErrorAction SilentlyContinue
        if ($item -and ($item.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
            throw "路径包含链接或联接点：$current"
        }
    }
}

function Get-ContentMediaFiles([string]$Root, [switch]$Live) {
    Assert-PlainContentPath $Root
    if ($Live -and !(Test-Path -LiteralPath $Root)) { return }
    if (!(Test-Path -LiteralPath $Root -PathType Container)) { throw "媒体目录不可用：$Root" }

    foreach ($shard in Get-ChildItem -LiteralPath $Root -Force) {
        if (!$shard.PSIsContainer -or $shard.Name -cnotmatch '^[0-9a-f]{2}$' -or
            ($shard.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
            throw "媒体分片路径异常：$($shard.FullName)"
        }
        foreach ($item in Get-ChildItem -LiteralPath $shard.FullName -Force) {
            if ($item.PSIsContainer -or ($item.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
                throw "媒体文件路径异常：$($item.FullName)"
            }
            if ($Live -and $item.Name -like '.upload-*.tmp') { continue }
            if ($item.Name -cnotmatch $mediaObjectName -or !$item.Name.StartsWith($shard.Name)) {
                throw "媒体文件名异常：$($item.FullName)"
            }
            $item
        }
    }
}

function Invoke-ContentMysql([string]$User, [string]$Password, [string]$Sql, [string]$Database) {
    $original = $env:MYSQL_PWD
    try {
        $env:MYSQL_PWD = $Password
        $options = @("--user=$User", '--batch', '--skip-column-names', '--local-infile=0', '--binary-mode')
        if ($Database) { $options += "--database=$Database" }
        $Sql | & mysql @contentMysqlOptions @options
        if ($LASTEXITCODE -ne 0) { throw "本机 MySQL 操作失败，退出码 $LASTEXITCODE。" }
    } finally {
        $env:MYSQL_PWD = $original
    }
}

function Get-ContentMediaRows([string]$User, [string]$Password, [string]$Database) {
    $query = "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = 'media'"
    if ((Invoke-ContentMysql $User $Password $query $Database) -eq '1') {
        Invoke-ContentMysql $User $Password 'SELECT storage_key, size_bytes FROM media ORDER BY storage_key' $Database
    }
}

function Assert-ContentMediaRows([string[]]$Rows, [IO.FileInfo[]]$Files) {
    $sizes = @{}
    foreach ($file in $Files) { $sizes[$file.Name] = $file.Length }
    foreach ($row in $Rows) {
        $key, $size = $row -split "`t", 2
        if ($key -cnotmatch $mediaObjectName -or !$sizes.ContainsKey($key) -or $sizes[$key] -ne [long]$size) {
            throw "数据库中的媒体条目 $key 缺少文件或文件大小不一致。请检查本机媒体目录。"
        }
    }
}

function Assert-ContentBackup([string]$Path, [switch]$Staging) {
    Assert-PlainContentPath $Path
    $root = Get-Item -LiteralPath $Path -Force
    $entries = @(Get-ChildItem -LiteralPath $root.FullName -Force)
    if (!$root.PSIsContainer -or $entries.Count -ne 3) { throw '备份目录结构无效。' }
    $manifestPath = Join-Path $root.FullName 'manifest.json'
    $sqlPath = Join-Path $root.FullName 'database.sql'
    $mediaPath = Join-Path $root.FullName 'media'
    Assert-PlainContentPath $manifestPath
    Assert-PlainContentPath $sqlPath
    $manifest = Get-Content -LiteralPath $manifestPath -Raw | ConvertFrom-Json -AsHashtable
    if ($manifest.createdUnixMs -isnot [long]) { throw '备份时间无效。' }
    $created = [DateTimeOffset]::FromUnixTimeMilliseconds($manifest.createdUnixMs)
    $stamp = $created.UtcDateTime.ToString("yyyyMMdd'T'HHmmssfff'Z'", [Globalization.CultureInfo]::InvariantCulture)
    if ($manifest.format -cne $contentBackupFormat -or $manifest.id -cnotmatch $contentBackupName -or
        $Matches[1] -cne $stamp -or $manifest.database -cne 'personalsite' -or
        (!$Staging -and $manifest.id -cne $root.Name)) {
        throw '备份标识或时间无效。'
    }
    $sql = Get-Item -LiteralPath $sqlPath -Force
    if ($sql.PSIsContainer -or $sql.Length -eq 0 -or
        (Get-Content -LiteralPath $sqlPath -Tail 1) -notlike '-- Dump completed on *') {
        throw '数据库备份不完整。'
    }

    $files = @{ 'database.sql' = $sql }
    foreach ($file in Get-ContentMediaFiles $mediaPath) {
        $files["media/$($file.Directory.Name)/$($file.Name)"] = $file
    }
    if ($manifest.files -isnot [System.Collections.IDictionary] -or $manifest.files.Count -ne $files.Count) {
        throw '文件清单与备份内容不一致。'
    }
    foreach ($name in $files.Keys) {
        $file = $files[$name]
        $record = $manifest.files[$name]
        if (!$record -or $record.bytes -isnot [long] -or $record.bytes -ne $file.Length -or
            $record.sha256 -isnot [string] -or
            (Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash -cne $record.sha256) {
            throw "备份文件校验失败：$name"
        }
    }
    [pscustomobject]@{
        Id = $manifest.id
        Path = $root.FullName
        Created = $created.LocalDateTime
        MediaFiles = $files.Count - 1
    }
}

function Get-ContentBackupDate([string]$Name) {
    if ($Name -cnotmatch $contentBackupName) { return }
    try {
        [DateTime]::ParseExact($Matches[1], "yyyyMMdd'T'HHmmssfff'Z'", [Globalization.CultureInfo]::InvariantCulture,
            [Globalization.DateTimeStyles]::AssumeUniversal).Date
    } catch [FormatException] { return }
}

function Remove-ExpiredContentBackups([string]$Root, [DateTime]$Today) {
    $dailyStart = $Today.AddDays(-6)
    $priorWeek = $dailyStart.AddDays(-1)
    $weeklyStart = $priorWeek.AddDays(-((([int]$priorWeek.DayOfWeek + 6) % 7) + 21))
    $retained = @{}
    foreach ($item in Get-ChildItem -LiteralPath $Root -Directory -Force | Sort-Object Name -Descending) {
        $day = Get-ContentBackupDate $item.Name
        if (!$day -or $day -gt $Today) { continue }
        try {
            $null = Assert-ContentBackup $item.FullName
        } catch {
            Write-Warning "保留未能通过校验的目录 $($item.Name)。"
            continue
        }
        $bucket = if ($day -ge $dailyStart) { $day } elseif ($day -ge $weeklyStart) {
            $day.AddDays(-(([int]$day.DayOfWeek + 6) % 7))
        }
        if ($bucket -and !$retained.ContainsKey($bucket)) {
            $retained[$bucket] = $true
            continue
        }
        # Only remove a verified, direct child of the managed backup root.
        $candidate = [IO.Path]::GetFullPath($item.FullName)
        if ([IO.Path]::GetDirectoryName($candidate) -cne $Root) { throw '备份清理路径不在备份目录内。' }
        Remove-Item -LiteralPath $candidate -Recurse -Force
    }
}

function New-ContentBackup([string]$Root, [string]$MediaPath, [hashtable]$Config, [switch]$Daily) {
    Assert-PlainContentPath $Root
    [IO.Directory]::CreateDirectory($Root) | Out-Null
    $lockPath = Join-Path $Root '.backup.lock'
    Assert-PlainContentPath $lockPath
    $lock = [IO.File]::Open($lockPath, 'OpenOrCreate', 'ReadWrite', 'None')
    $stage = $null
    $original = $env:MYSQL_PWD
    try {
        $now = [DateTimeOffset]::Now
        if ($Daily) {
            foreach ($item in Get-ChildItem -LiteralPath $Root -Directory -Force | Sort-Object Name -Descending) {
                if ((Get-ContentBackupDate $item.Name) -ne $now.Date) { continue }
                try { return (Assert-ContentBackup $item.FullName) }
                catch { Write-Warning "备份 $($item.Name) 校验失败，将尝试创建新备份。" }
            }
        }

        $stamp = $now.UtcDateTime.ToString("yyyyMMdd'T'HHmmssfff'Z'", [Globalization.CultureInfo]::InvariantCulture)
        $id = "personalsite-backup-v1-$stamp-$([guid]::NewGuid().ToString('N'))"
        $stage = Join-Path $Root "$id.partial"
        $stageMedia = Join-Path $stage 'media'
        [IO.Directory]::CreateDirectory($stageMedia) | Out-Null
        $rowsBefore = @(Get-ContentMediaRows $Config.DB_USER $Config.DB_PASSWORD 'personalsite')
        $sqlPath = Join-Path $stage 'database.sql'
        $env:MYSQL_PWD = $Config.DB_PASSWORD
        & mysqldump @contentMysqlOptions "--user=$($Config.DB_USER)" --single-transaction --skip-triggers --no-tablespaces --set-gtid-purged=OFF --hex-blob "--result-file=$sqlPath" personalsite
        if ($LASTEXITCODE -ne 0) { throw "数据库备份失败，退出码 $LASTEXITCODE。" }

        $files = [ordered]@{ 'database.sql' = Get-Item -LiteralPath $sqlPath }
        foreach ($file in Get-ContentMediaFiles $MediaPath -Live) {
            $shard = Join-Path $stageMedia $file.Directory.Name
            [IO.Directory]::CreateDirectory($shard) | Out-Null
            $destination = Join-Path $shard $file.Name
            [IO.File]::Copy($file.FullName, $destination)
            $files["media/$($file.Directory.Name)/$($file.Name)"] = Get-Item -LiteralPath $destination
        }
        $rowsAfter = @(Get-ContentMediaRows $Config.DB_USER $Config.DB_PASSWORD 'personalsite')
        if (($rowsBefore -join "`n") -cne ($rowsAfter -join "`n")) {
            throw '备份期间媒体清单发生变化。请等待上传或删除完成后重试。'
        }
        Assert-ContentMediaRows $rowsBefore @(Get-ContentMediaFiles $stageMedia)

        $checks = [ordered]@{}
        foreach ($name in $files.Keys) {
            $file = $files[$name]
            $checks[$name] = @{ bytes = $file.Length; sha256 = (Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash }
        }
        [ordered]@{
            format = $contentBackupFormat
            id = $id
            createdUnixMs = $now.ToUnixTimeMilliseconds()
            database = 'personalsite'
            files = $checks
        } | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $stage 'manifest.json') -Encoding utf8
        $verified = Assert-ContentBackup $stage -Staging
        $destination = Join-Path $Root $id
        [IO.Directory]::Move($stage, $destination)
        $stage = $null
        $verified.Path = $destination
        try { Remove-ExpiredContentBackups $Root $now.Date }
        catch { Write-Warning "本次备份已校验，旧备份清理失败：$($_.Exception.Message)" }
        $verified
    } finally {
        $env:MYSQL_PWD = $original
        $lock.Dispose()
        if ($stage -and [IO.Directory]::Exists($stage)) {
            Assert-PlainContentPath $stage
            if ([IO.Path]::GetDirectoryName($stage) -ceq $Root) { Remove-Item -LiteralPath $stage -Recurse -Force }
        }
    }
}

function Restore-ContentBackup([string]$Path, [string]$RootPassword) {
    $backup = Assert-ContentBackup $Path
    if (!$RootPassword) { throw '恢复需要 .env 中的本机 MYSQL_ROOT_PASSWORD 来新建隔离数据库。' }

    $id = [guid]::NewGuid().ToString('N')
    $schema = "personalsiterestore$id"
    $user = "ps_restore_$($id.Substring(0, 20))"
    $random = [byte[]]::new(32)
    [Security.Cryptography.RandomNumberGenerator]::Fill($random)
    $password = "Aa1!$([Convert]::ToBase64String($random))"
    $account = "'$user'@'127.0.0.1'"
    $workspace = Join-Path $projectRoot ".local/restores/$id"
    Assert-PlainContentPath $workspace
    [IO.Directory]::CreateDirectory($workspace) | Out-Null
    $staging = Join-Path $workspace $backup.Id
    $schemaCreated = $false
    $userCreated = $false
    $completed = $false
    $original = $env:MYSQL_PWD
    try {
        Copy-Item -LiteralPath $backup.Path -Destination $staging -Recurse
        $null = Assert-ContentBackup $staging
        $null = Invoke-ContentMysql 'root' $RootPassword "CREATE DATABASE $schema CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci"
        $schemaCreated = $true
        $null = Invoke-ContentMysql 'root' $RootPassword "CREATE USER $account IDENTIFIED BY '$password'"
        $userCreated = $true
        $null = Invoke-ContentMysql 'root' $RootPassword "GRANT ALL PRIVILEGES ON ``$schema``.* TO $account"
        $env:MYSQL_PWD = $password
        $sqlPath = Join-Path $staging 'database.sql'
        $client = (Get-Command mysql -CommandType Application).Source
        $options = $contentMysqlOptions + @("--user=$user", "--database=$schema", '--binary-mode', '--local-infile=0', '--batch', '--skip-reconnect')
        $process = Start-Process -FilePath $client -ArgumentList $options -RedirectStandardInput $sqlPath -WindowStyle Hidden -Wait -PassThru
        if ($process.ExitCode -ne 0) { throw "数据库恢复失败，退出码 $($process.ExitCode)。" }
        $media = Join-Path $staging 'media'
        $rows = @(Get-ContentMediaRows $user $password $schema)
        Assert-ContentMediaRows $rows @(Get-ContentMediaFiles $media)
        $completed = $true
        [pscustomobject]@{ Database = $schema; MediaPath = $media; Backup = $backup.Id }
    } finally {
        $env:MYSQL_PWD = $original
        try {
            if ($userCreated) { $null = Invoke-ContentMysql 'root' $RootPassword "DROP USER $account" }
        } finally {
            if (!$completed) {
                try {
                    if ($schemaCreated) { $null = Invoke-ContentMysql 'root' $RootPassword "DROP DATABASE $schema" }
                } finally {
                    Assert-PlainContentPath $workspace
                    $restoreRoot = Join-Path $projectRoot '.local/restores'
                    if ([IO.Path]::GetDirectoryName($workspace) -ceq $restoreRoot) {
                        Remove-Item -LiteralPath $workspace -Recurse -Force
                    }
                }
            }
        }
    }
}
