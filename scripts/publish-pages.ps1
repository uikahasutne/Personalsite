param([switch]$Publish)

$ErrorActionPreference = 'Stop'
Push-Location (Split-Path $PSScriptRoot)
try {
    $output = 'apps/web/.local/published-pages-site'
    if ($env:BLOG_APPROVED_REVISION) { $output = 'apps/web/.local/admin-pages-site' }
    if ($Publish) {
        Write-Host '[release:backup]'
        pwsh -NoProfile -File scripts/local-content.ps1 Backup
        if ($LASTEXITCODE -ne 0) { throw '备份失败，已停止发布。' }
    }
    Write-Host '[release:build]'
    pnpm --dir apps/web build:pages
    if ($LASTEXITCODE -ne 0 -or !(Test-Path "$output/index.html")) {
        throw '构建失败，已停止。请确认本地后端 8080 正在运行，且至少有一篇已发布稿件。'
    }
    if (!$Publish) {
        Write-Host "仅完成本地构建。确认内容后运行 pwsh -File scripts/publish-pages.ps1 -Publish 上线。"
        return
    }
    Write-Host '[release:upload]'
    npx --registry=https://registry.npmjs.org --yes wrangler@4.176.0 pages deploy $output --project-name metalpoison --branch main
    if ($LASTEXITCODE -ne 0) {
        throw 'Cloudflare 部署未成功。请检查上方提示和登录状态。'
    }
    Write-Host '[release:verify]'
    node scripts/verify-pages.mjs $output
    if ($LASTEXITCODE -ne 0) { throw '上传完成，但公网校验未通过。请检查缓存和部署状态。' }
    Write-Host '请访问 https://metalpoison.loc.cc 检查更新。'
} finally {
    Pop-Location
}
