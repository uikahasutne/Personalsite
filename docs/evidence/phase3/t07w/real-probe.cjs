#!/usr/bin/env node
'use strict'
/* T07W real-backend probe: apps/web production build served via .local/t07e/serve.cjs (proxy
 * to 127.0.0.1:8080, which now serves real GET /api/v1/settings from V4/T07S). No route stubs;
 * only reads real default settings (revision 0) and real public article/category data. */
const fs = require('node:fs')
const path = require('node:path')
const { spawn } = require('node:child_process')
// Script lives at docs/evidence/phase3/t07w/real-probe.cjs: root is four levels up.
// Output goes to .local/t07w/rerun so the archived real-probe.log stays intact.
const ROOT = path.resolve(__dirname, '..', '..', '..', '..')
const OUT = path.join(ROOT, '.local', 't07w', 'rerun')
const CHROME = 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe'
const { chromium } = require(path.join(ROOT, '.local', 'e2e-phase1', 'node_modules', 'playwright-core'))
const PORT = 4188
const BASE = `http://127.0.0.1:${PORT}`
const out = []
function log(l) { out.push(l); console.log(l) }
async function main() {
  const child = spawn(process.execPath, [path.join(ROOT, '.local', 't07e', 'serve.cjs'), path.join(ROOT, 'apps', 'web', 'dist'), String(PORT)], { stdio: ['ignore', 'pipe', 'pipe'] })
  await new Promise((res, rej) => { const t = setTimeout(() => rej(new Error('timeout')), 8000); child.stdout.on('data', (c) => { if (String(c).includes('READY')) { clearTimeout(t); res() } }) })
  const browser = await chromium.launch({ executablePath: CHROME, headless: true })
  const errors = []
  try {
    const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 }, colorScheme: 'light', locale: 'zh-CN' })
    const page = await ctx.newPage()
    page.on('pageerror', (e) => errors.push(e.message))
    let settingsResp = null
    page.on('response', (r) => { if (new URL(r.url()).pathname === '/api/v1/settings') settingsResp = r.status() })
    await page.goto(`${BASE}/`, { waitUntil: 'domcontentloaded' })
    await page.waitForSelector('.brand-name', { timeout: 8000 })
    await page.waitForTimeout(700)
    const home = await page.evaluate(() => ({ brand: document.querySelector('.brand-name')?.textContent.trim(), signature: document.querySelector('.hero-signature-text')?.textContent.trim(), nav: Array.from(document.querySelectorAll('.desktop-nav .nav-link')).map((a) => a.textContent.trim()), title: document.title, dataSettings: document.documentElement.dataset.settings, accent: getComputedStyle(document.documentElement).getPropertyValue('--accent').trim(), health: document.querySelector('.status-panel')?.textContent.includes('站点运行正常') ?? null }))
    log(`REAL home=${JSON.stringify(home)} settingsStatus=${settingsResp}`)
    await page.locator('.desktop-nav .nav-link', { hasText: '文章' }).click()
    await page.waitForURL('**/articles')
    await page.waitForTimeout(500)
    const articles = await page.evaluate(() => ({ title: document.title, h1: document.querySelector('h1')?.textContent.trim(), active: document.querySelector('.nav-link.is-active')?.textContent.trim() }))
    log(`REAL articles=${JSON.stringify(articles)}`)
    const okBrand = home.brand === '个人博客' && home.signature === '愿每一次到站，都有故事可写。' && home.title === '个人博客 · 慢慢写，认真生活'
    const okNav = JSON.stringify(home.nav) === JSON.stringify(['首页', '文章', '分类', '标签', '归档'])
    const okSeo = articles.title === '文章 · 个人博客'
    log(`${okBrand && okNav && okSeo && settingsResp === 200 && errors.length === 0 ? 'PASS' : 'FAIL'} real.default_settings_render_and_navigation errors=${JSON.stringify(errors)}`)
    await ctx.close()
  } finally { await browser.close().catch(() => {}); child.kill() }
  fs.mkdirSync(OUT, { recursive: true })
  fs.writeFileSync(path.join(OUT, 'real-probe.log'), out.join('\n') + '\n')
}
main().catch((e) => { log(`FATAL ${e.stack || e}`); process.exit(2) })
