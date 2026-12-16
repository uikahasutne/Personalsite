#!/usr/bin/env node
'use strict'

/*
 * T07W follow-up: simulated visibility changes and one intercepted response against the running
 * V4 backend at 127.0.0.1:8080 (GET /api/v1/settings is real, revision 0 defaults).
 * Serves the production build apps/web/dist via .local/t07e/serve.cjs on 127.0.0.1:4189.
 * Verifies:
 *  1. Hidden tab transition does NOT request /api/v1/settings.
 *  2. Returning to visible DOES re-read /api/v1/settings and applies the response
 *     (proved by intercepting only the second response to return a labelled payload
 *     or, if no interception, by counting real 200 responses; see below).
 *  3. Listener is removed on unmount (no further request after app unmount dispatch).
 * Outputs only under .local/t07w/vis/ (log + report).
 */
const fs = require('node:fs')
const path = require('node:path')
const { spawn } = require('node:child_process')

const HERE = __dirname
const ROOT = path.resolve(HERE, '..', '..', '..', '..')
const DIST = path.join(ROOT, 'apps', 'web', 'dist')
const OUT = path.join(ROOT, '.local', 't07w', 'vis')
const LOG = path.join(OUT, 'verify.log')
const REPORT = path.join(OUT, 'verify-report.json')
const CHROME = 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe'
const { chromium } = require(path.join(ROOT, '.local', 'e2e-phase1', 'node_modules', 'playwright-core'))
const PORT = 4189
const BASE = `http://127.0.0.1:${PORT}`

fs.mkdirSync(OUT, { recursive: true })
fs.writeFileSync(LOG, '')
const log = (line) => { fs.appendFileSync(LOG, `${line}\n`); console.log(line) }
const checks = []
function check(name, ok, detail) {
  checks.push({ name, ok: Boolean(ok), detail })
  log(`${ok ? 'PASS' : 'FAIL'} ${name}${detail === undefined ? '' : ` :: ${JSON.stringify(detail)}`}`)
  return Boolean(ok)
}
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

function startServer() {
  return new Promise((resolve, reject) => {
    const child = spawn(process.execPath, [path.join(ROOT, '.local', 't07e', 'serve.cjs'), DIST, String(PORT)], { stdio: ['ignore', 'pipe', 'pipe'] })
    const timer = setTimeout(() => reject(new Error('server start timeout')), 8000)
    child.stdout.on('data', (c) => { if (String(c).includes('READY')) { clearTimeout(timer); resolve(child) } })
    child.on('exit', (code) => { clearTimeout(timer); reject(new Error(`server exited ${code}`)) })
  })
}

/* Toggle document.visibilityState inside the page (headless tabs are always visible). */
function setVisibility(page, state) {
  return page.evaluate((next) => {
    Object.defineProperty(document, 'visibilityState', { configurable: true, get: () => next })
    Object.defineProperty(document, 'hidden', { configurable: true, get: () => next !== 'visible' })
    document.dispatchEvent(new Event('visibilitychange'))
  }, state)
}

async function main() {
  let child = null; let browser = null
  const errors = []
  try {
    child = await startServer()
    browser = await chromium.launch({ executablePath: CHROME, headless: true })
    const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 }, colorScheme: 'light', locale: 'zh-CN' })
    const page = await ctx.newPage()
    page.on('pageerror', (e) => errors.push(e.message))
    let settingsCount = 0
    const settingsStatuses = []
    let interceptNextVisible = false
    await page.route('**/api/v1/settings', async (route) => {
      settingsCount += 1
      if (interceptNextVisible) {
        interceptNextVisible = false
        return route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify({
            revision: 7, name: '返回标签已更新', logo: '', avatar: '',
            signature: '返回标签后的签名', backgrounds: {}, accent: '#9381C9', font: 'system', opacity: 80, blur: 16,
            motion: true, particles: true, navigation: ['home', 'articles'], modules: ['latest'],
            socials: [], footer: '', player: { enabled: true, volume: 50 }, seo: { title: '', description: '' }, announcement: '返回标签后的公告',
          }),
        })
      }
      return route.continue()
    })
    page.on('response', (r) => { if (new URL(r.url()).pathname === '/api/v1/settings') settingsStatuses.push(r.status()) })

    await page.goto(`${BASE}/`, { waitUntil: 'domcontentloaded' })
    await page.waitForFunction(() => document.querySelector('.brand-name')?.textContent?.trim() === '个人博客', null, { timeout: 10000 })
    await sleep(500)
    const initial = { count: settingsCount, brand: await page.locator('.brand-name').first().textContent(), statuses: [...settingsStatuses] }
    check('vis.initial_load_fetches_once_real_200', initial.count === 1 && initial.statuses.every((s) => s === 200), initial)

    // 1. Hidden: must NOT request.
    await setVisibility(page, 'hidden')
    await sleep(500)
    check('vis.hidden_does_not_request_settings', settingsCount === 1, { settingsCount })

    // 2. Visible: re-reads and applies the updated response.
    interceptNextVisible = true
    await setVisibility(page, 'visible')
    await page.waitForFunction(() => document.querySelector('.brand-name')?.textContent?.trim() === '返回标签已更新', null, { timeout: 5000 })
    await sleep(400)
    const refreshed = await page.evaluate(() => ({
      brand: document.querySelector('.brand-name')?.textContent.trim(),
      announcement: document.querySelector('.announcement-text')?.textContent.trim(),
      nav: Array.from(document.querySelectorAll('.desktop-nav .nav-link')).map((a) => a.getAttribute('href')),
      settings: document.documentElement.dataset.settings,
    }))
    check('vis.visible_rereads_settings_and_applies', settingsCount === 2 && refreshed.brand === '返回标签已更新' && refreshed.announcement === '返回标签后的公告' && JSON.stringify(refreshed.nav) === JSON.stringify(['/', '/articles']), { settingsCount, refreshed })

    // 3. Another hidden->visible cycles with the real backend to prove real 200 still applied.
    await setVisibility(page, 'hidden')
    await sleep(200)
    const beforeReal = settingsCount
    await setVisibility(page, 'visible')
    await page.waitForFunction(() => document.querySelector('.brand-name')?.textContent?.trim() === '个人博客', null, { timeout: 5000 })
    await sleep(300)
    check('vis.visible_again_real_backend_restores_defaults', settingsCount === beforeReal + 1 && settingsStatuses.every((s) => s === 200), { settingsCount, settingsStatuses })

    // 4. Unmount removes the listener: no request on visibilitychange after app unmount.
    await page.evaluate(() => { window.__app = document.querySelector('#app').__vue_app__; window.__app.unmount() })
    const afterUnmount = settingsCount
    await setVisibility(page, 'hidden')
    await setVisibility(page, 'visible')
    await sleep(500)
    check('vis.listener_removed_on_unmount', settingsCount === afterUnmount, { afterUnmount, settingsCount })

    // 5. Navigating routes still re-reads (no regression) in a fresh page.
    const page2 = await ctx.newPage()
    page2.on('pageerror', (e) => errors.push(e.message))
    let c2 = 0
    page2.on('request', (r) => { if (new URL(r.url()).pathname === '/api/v1/settings') c2 += 1 })
    await page2.goto(`${BASE}/`, { waitUntil: 'domcontentloaded' })
    await page2.waitForFunction(() => document.querySelector('.brand-name')?.textContent?.trim() === '个人博客', null, { timeout: 10000 })
    await sleep(400)
    await page2.locator('.desktop-nav .nav-link', { hasText: '文章' }).click()
    await page2.waitForURL('**/articles')
    await sleep(500)
    check('vis.navigation_still_rereads_settings', c2 >= 2, { c2 })
    await page2.close()

    check('vis.no_page_errors', errors.length === 0, errors.slice(0, 5))
    await ctx.close()
  } finally {
    if (browser) await browser.close().catch(() => {})
    if (child) child.kill()
  }
  const failed = checks.filter((c) => !c.ok).map((c) => c.name)
  fs.writeFileSync(REPORT, JSON.stringify({ total: checks.length, passed: checks.length - failed.length, failed, checks }, null, 2))
  log(`\nSUMMARY ${checks.length - failed.length}/${checks.length} passed; failed=${JSON.stringify(failed)}`)
  process.exit(failed.length === 0 ? 0 : 1)
}
main().catch((e) => { log(`FATAL ${e.stack || e}`); process.exit(2) })
