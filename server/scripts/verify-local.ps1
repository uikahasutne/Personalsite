#requires -Version 7.0
<#
Runtime verification for the T03 server against the isolated test database.

- Reads .local/test.env (split on the first '=') into the process environment only.
- Never prints credentials, tokens or request bodies; log scan reports only booleans/counts.
- Starts the packaged jar twice to verify process-level migration restart and idempotent bootstrap.
- Assumes `mvn -f server/pom.xml verify` (or package) has already produced the executable jar.
#>
param(
    [int]$Port = 8080
)

$ErrorActionPreference = 'Stop'

$repoRoot = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$envFile = Join-Path $repoRoot '.local\test.env'
$jar = Join-Path $repoRoot 'server\target\blog-server-0.1.0-SNAPSHOT.jar'
$logDir = Join-Path $repoRoot 'server\target\runtime-verify'
$requiredKeys = @('DB_URL', 'DB_USER', 'DB_PASSWORD', 'JWT_SECRET', 'ADMIN_USERNAME', 'ADMIN_PASSWORD')

if (-not (Test-Path $envFile)) { throw "Missing $envFile" }
if (-not (Test-Path $jar)) { throw "Missing built jar $jar; run mvn -f server/pom.xml verify first" }
New-Item -ItemType Directory -Force -Path $logDir | Out-Null

function Load-TestEnv([string]$path) {
    $map = @{}
    foreach ($raw in Get-Content -Path $path -Encoding UTF8) {
        $line = $raw.TrimStart([char]0xFEFF)
        if ($line -match '^\s*#' -or $line -match '^\s*$') { continue }
        $index = $line.IndexOf('=')
        if ($index -le 0) { continue }
        $map[$line.Substring(0, $index).Trim()] = $line.Substring($index + 1).Trim()
    }
    foreach ($key in $requiredKeys) {
        if (-not $map.ContainsKey($key) -or [string]::IsNullOrWhiteSpace($map[$key])) {
            throw "Missing key in .local/test.env: $key"
        }
    }
    return $map
}

$envMap = Load-TestEnv $envFile
foreach ($key in $requiredKeys) { Set-Item -Path "Env:$key" -Value $envMap[$key] }

$baseUrl = "http://127.0.0.1:$Port"
$started = @()

function Assert([bool]$condition, [string]$message) {
    if (-not $condition) { throw "ASSERT FAILED: $message" }
    Write-Output "PASS $message"
}

function Invoke-Http([string]$method, [string]$path, [object]$body = $null, [hashtable]$headers = @{}) {
    $params = @{
        Method = $method
        Uri = "$baseUrl$path"
        Headers = $headers
        SkipHttpErrorCheck = $true
        UseBasicParsing = $true
        TimeoutSec = 10
    }
    if ($null -ne $body) {
        $params.ContentType = 'application/json'
        $params.Body = ($body | ConvertTo-Json -Compress)
    }
    $response = Invoke-WebRequest @params
    return $response
}

function Start-App([string]$tag) {
    $stdout = Join-Path $logDir "$tag.out.log"
    $stderr = Join-Path $logDir "$tag.err.log"
    Remove-Item $stdout, $stderr -ErrorAction SilentlyContinue
    $argList = @('-jar', $jar)
    if ($Port -ne 8080) { $argList += "--server.port=$Port" }
    $process = Start-Process -FilePath 'java' -ArgumentList $argList -WorkingDirectory $repoRoot `
        -RedirectStandardOutput $stdout -RedirectStandardError $stderr -PassThru -WindowStyle Hidden
    $script:started += $process
    $deadline = (Get-Date).AddSeconds(45)
    while ((Get-Date) -lt $deadline) {
        if ($process.HasExited) {
            throw "Application exited early during $tag (exit=$($process.ExitCode)); inspect $stdout"
        }
        try {
            $health = Invoke-Http 'GET' '/api/v1/health'
            if ($health.StatusCode -eq 200) {
                return @{ Process = $process; Stdout = $stdout; Stderr = $stderr }
            }
        } catch {
            Start-Sleep -Milliseconds 300
        }
        Start-Sleep -Milliseconds 300
    }
    throw "Application did not become healthy during $tag; inspect $stdout"
}

function Stop-App($app) {
    if ($null -ne $app -and $null -ne $app.Process -and -not $app.Process.HasExited) {
        Stop-Process -Id $app.Process.Id -Force -ErrorAction SilentlyContinue
        try { $app.Process.WaitForExit(10000) | Out-Null } catch {}
    }
}

$token1 = $null
$app = $null
$wrongPassword = 'wrong-password-for-runtime-smoke-7f3a'

try {
    # ---------------- Run 1 ----------------
    $app = Start-App 'run1'
    Write-Output '--- run 1: API contract ---'

    $listeners = @(Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue)
    $addresses = @($listeners | Select-Object -ExpandProperty LocalAddress -Unique)
    Assert ($addresses.Count -eq 1 -and $addresses[0] -eq '127.0.0.1') "listens on loopback only ($($addresses -join ','))"

    $health = Invoke-Http 'GET' '/api/v1/health'
    $healthBody = $health.Content | ConvertFrom-Json
    $healthRequestId = [string]$health.Headers['X-Request-Id']
    Assert ($health.StatusCode -eq 200 -and $healthBody.status -eq 'UP') 'health returns 200 UP'
    Assert (-not [string]::IsNullOrWhiteSpace($healthRequestId)) 'health returns X-Request-Id'

    $unauth = Invoke-Http 'GET' '/api/v1/admin/auth/me'
    $unauthBody = $unauth.Content | ConvertFrom-Json
    Assert ($unauth.StatusCode -eq 401 -and $unauthBody.code -eq 'UNAUTHORIZED') 'unauthenticated /me returns 401 UNAUTHORIZED'
    Assert ([string]$unauth.Headers['X-Request-Id'] -eq $unauthBody.requestId) 'error requestId matches X-Request-Id'

    $invalid = Invoke-Http 'POST' '/api/v1/admin/auth/login' @{} @{}
    Assert ($invalid.StatusCode -eq 400 -and ($invalid.Content | ConvertFrom-Json).code -eq 'VALIDATION_ERROR') 'empty login body returns 400 VALIDATION_ERROR'

    $wrong = Invoke-Http 'POST' '/api/v1/admin/auth/login' @{ username = $envMap['ADMIN_USERNAME']; password = $wrongPassword } @{}
    Assert ($wrong.StatusCode -eq 401 -and ($wrong.Content | ConvertFrom-Json).code -eq 'INVALID_CREDENTIALS') 'wrong password returns 401 INVALID_CREDENTIALS'

    $login = Invoke-Http 'POST' '/api/v1/admin/auth/login' @{ username = $envMap['ADMIN_USERNAME']; password = $envMap['ADMIN_PASSWORD'] } @{}
    $loginBody = $login.Content | ConvertFrom-Json
    $token1 = $loginBody.accessToken
    Assert ($login.StatusCode -eq 200 -and -not [string]::IsNullOrWhiteSpace($token1)) 'correct login returns 200 with token'
    $expiryMatch = [regex]::Match($login.Content, '"expiresAt"\s*:\s*"([^"]+)"')
    Assert ($loginBody.username -eq $envMap['ADMIN_USERNAME'] -and $expiryMatch.Success) 'login body has username and ISO expiresAt'
    $remaining = ([DateTimeOffset]::Parse($expiryMatch.Groups[1].Value) - [DateTimeOffset]::UtcNow).TotalSeconds
    Assert ($remaining -gt 840 -and $remaining -le 905) 'token expires in roughly 15 minutes'
    Assert ([string]::IsNullOrEmpty($login.Headers['Set-Cookie']) -and [string]::IsNullOrEmpty($login.Headers['Access-Control-Allow-Origin'])) 'login sets no cookie and no CORS header'

    $authHeaders = @{ Authorization = "Bearer $token1" }
    $me = Invoke-Http 'GET' '/api/v1/admin/auth/me' $null $authHeaders
    $meBody = $me.Content | ConvertFrom-Json
    Assert ($me.StatusCode -eq 200 -and $meBody.role -eq 'ADMIN' -and $meBody.username -eq $envMap['ADMIN_USERNAME']) 'authenticated /me returns username and ADMIN'

    $docs = Invoke-Http 'GET' '/v3/api-docs'
    Assert ($docs.StatusCode -eq 200 -and ($docs.Content -match '/api/v1/admin/auth/login')) 'local profile exposes OpenAPI docs'
    $docHtml = Invoke-Http 'GET' '/doc.html'
    Assert ($docHtml.StatusCode -eq 200) 'local profile exposes Knife4j /doc.html'

    $logout = Invoke-Http 'POST' '/api/v1/admin/auth/logout' $null $authHeaders
    Assert ($logout.StatusCode -eq 204) 'logout returns 204'
    $replay = Invoke-Http 'GET' '/api/v1/admin/auth/me' $null $authHeaders
    Assert ($replay.StatusCode -eq 401 -and ($replay.Content | ConvertFrom-Json).code -eq 'UNAUTHORIZED') 'revoked token replay returns 401'
    $logoutReplay = Invoke-Http 'POST' '/api/v1/admin/auth/logout' $null $authHeaders
    Assert ($logoutReplay.StatusCode -eq 401 -and ($logoutReplay.Content | ConvertFrom-Json).code -eq 'UNAUTHORIZED') 'logout replay returns 401'

    Stop-App $app
    $app = $null

    Write-Output '--- run 1: log redaction ---'
    $log1 = Get-Content -Path (Join-Path $logDir 'run1.out.log') -Raw -Encoding UTF8
    foreach ($secretKey in @('DB_PASSWORD', 'JWT_SECRET', 'ADMIN_PASSWORD')) {
        $leaked = $log1.Contains($envMap[$secretKey])
        Assert (-not $leaked) "log does not contain $secretKey value"
    }
    Assert (-not $log1.Contains($token1)) 'log does not contain access token'
    Assert (-not $log1.Contains($wrongPassword)) 'log does not contain submitted password'
    Assert (-not $log1.Contains($envMap['ADMIN_PASSWORD'])) 'log does not contain admin password'
    $accessLogCount = ([regex]::Matches($log1, 'http_request requestId=[0-9a-f-]+ method=\S+ path=\S+ status=\d+ durationMs=\d+ client=\S+')).Count
    Assert ($accessLogCount -ge 10) "request log lines recorded ($accessLogCount)"
    Write-Output 'PASS no credentials, passwords or tokens found in run 1 log'

    # ---------------- Run 2: process restart ----------------
    $app = Start-App 'run2'
    Write-Output '--- run 2: restart against same database ---'
    $health2 = Invoke-Http 'GET' '/api/v1/health'
    Assert ($health2.StatusCode -eq 200 -and ($health2.Content | ConvertFrom-Json).status -eq 'UP') 'second start health returns 200 UP'
    $login2 = Invoke-Http 'POST' '/api/v1/admin/auth/login' @{ username = $envMap['ADMIN_USERNAME']; password = $envMap['ADMIN_PASSWORD'] } @{}
    $login2Body = $login2.Content | ConvertFrom-Json
    Assert ($login2.StatusCode -eq 200 -and -not [string]::IsNullOrWhiteSpace($login2Body.accessToken)) 'second start login works with same bootstrap credentials'
    $me2 = Invoke-Http 'GET' '/api/v1/admin/auth/me' $null @{ Authorization = "Bearer $($login2Body.accessToken)" }
    Assert ($me2.StatusCode -eq 200 -and ($me2.Content | ConvertFrom-Json).role -eq 'ADMIN') 'second start authenticated /me works'
    Stop-App $app
    $app = $null

    $log2 = Get-Content -Path (Join-Path $logDir 'run2.out.log') -Raw -Encoding UTF8
    $flywayIdempotent = ($log2 -match 'No migration necessary') -or ($log2 -match 'Successfully validated 1 migration')
    Assert $flywayIdempotent 'second start reports Flyway schema already up to date (no migration re-applied)'
    Assert (-not $log2.Contains($envMap['ADMIN_PASSWORD'])) 'run 2 log does not contain admin password'
    Assert (-not $log2.Contains($login2Body.accessToken)) 'run 2 log does not contain access token'
    Write-Output 'PASS runtime verification completed'
}
finally {
    if ($null -ne $app) { Stop-App $app }
    foreach ($process in $started) {
        if ($null -ne $process -and -not $process.HasExited) {
            Stop-Process -Id $process.Id -Force -ErrorAction SilentlyContinue
        }
    }
    foreach ($key in $requiredKeys) { Remove-Item -Path "Env:$key" -ErrorAction SilentlyContinue }
}
