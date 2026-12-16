#!/usr/bin/env node
'use strict'

/*
 * T07W browser verification for apps/web public settings + dynamic theme.
 * BOUNDARY STUB: the running backend on 127.0.0.1:8080 is the old T04 jar without
 * GET /api/v1/settings or /api/v1/media/* (both probed 404). ONLY those two GET routes are
 * fulfilled in-browser by Playwright route interception with clearly marked stub data;
 * all other requests (health, articles, categories, archives, static build) hit the real
 * server through the isolated static+proxy server on 127.0.0.1:4187.
 * Outputs: .local/t07w/verify.log, .local/t07w/verify-report.json and
 * redacted screenshots under docs/evidence/phase3/t07w/.
 */
const fs = require('node:fs')
const path = require('node:path')
const { spawn } = require('node:child_process')

// Script lives at docs/evidence/phase3/t07w/verify.cjs, so the repo root is four
// levels up. All run outputs go to .local/t07w/rerun so the archived evidence in
// docs/evidence/phase3/t07w (original verify.log/report/screenshots) stays intact.
const HERE = __dirname
const ROOT = path.resolve(HERE, '..', '..', '..', '..')
const OUT = path.join(ROOT, '.local', 't07w', 'rerun')
const DIST = path.join(ROOT, 'apps', 'web', 'dist')
const SHOTS = path.join(OUT, 'screenshots')
const LOG = path.join(OUT, 'verify.log')
const REPORT = path.join(OUT, 'verify-report.json')
const CHROME = 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe'
const { chromium } = require(path.join(ROOT, '.local', 'e2e-phase1', 'node_modules', 'playwright-core'))
const PORT = 4187
const BASE = `http://127.0.0.1:${PORT}`
const MEDIA_KEY = 'a'.repeat(32)
const MEDIA_URL = `/api/v1/media/${MEDIA_KEY}`
const PNG = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAIAAACQd1PeAAAADElEQVR4nGP4//8/AAX+Av4N70a4AAAAAElFTkSuQmCC', 'base64')

fs.mkdirSync(SHOTS, { recursive: true })
fs.writeFileSync(LOG, '')
const log = (line) => { fs.appendFileSync(LOG, `${line}\n`); console.log(line) }
const checks = []
function check(name, ok, detail) {
  checks.push({ name, ok: Boolean(ok), detail })
  log(`${ok ? 'PASS' : 'FAIL'} ${name}${detail === undefined ? '' : ` :: ${JSON.stringify(detail)}`}`)
  return Boolean(ok)
}
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

function baseSettings(over = {}) {
  return {
    revision: 3, name: '星港手记', logo: MEDIA_URL, avatar: MEDIA_URL,
    signature: '慢慢写，慢慢到达。', backgrounds: { articles: MEDIA_URL, home: MEDIA_URL, articleDetail: MEDIA_URL },
    accent: '#9381C9', font: 'sans', opacity: 80, blur: 16, motion: true, particles: true,
    navigation: ['home', 'archives', 'articles', 'moments', 'projects'], modules: ['archives', 'moments', 'latest'],
    socials: [{ label: 'GitHub', url: 'https://example.com/gh' }],
    footer: '页脚纯文本：<b>不是粗体</b>', player: { enabled: true, volume: 50 },
    seo: { title: '星港 SEO', description: '星港描述 <script>alert(1)</script>' },
    announcement: '公告纯文本 <img src=x onerror=alert(1)>', ...over,
  }
}

function startServer() {
  return new Promise((resolve, reject) => {
    const child = spawn(process.execPath, [path.join(ROOT, '.local', 't07e', 'serve.cjs'), DIST, String(PORT)], { stdio: ['ignore', 'pipe', 'pipe'] })
    const timer = setTimeout(() => reject(new Error('server start timeout')), 8000)
    child.stdout.on('data', (c) => { if (String(c).includes('READY')) { clearTimeout(timer); resolve(child) } })
    child.on('exit', (code) => { clearTimeout(timer); reject(new Error(`server exited ${code}`)) })
  })
}

async function setupRoutes(page, state) {
  await page.route('**/api/v1/settings', async (route) => {
    const mode = state.mode
    if (mode === 'slow') {
      const delay = state.delay ?? 1400
      const payload = state.payload
      await sleep(delay)
      return route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(payload) })
    }
    if (mode === 'fail') return route.fulfill({ status: 500, contentType: 'application/json', body: JSON.stringify({ code: 'INTERNAL_ERROR', message: 'stub failure', requestId: 'stub' }) })
    return route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(state.payload) })
  })
  await page.route(`**${MEDIA_URL}`, (route) => route.fulfill({ status: 200, contentType: 'image/png', body: PNG }))
}

async function contrastOf(page, fgVar, bgVar) {
  return page.evaluate(([fgName, bgName]) => {
    const toRgb = (v) => {
      const probe = document.createElement('span'); probe.style.color = v.trim(); document.body.appendChild(probe)
      const c = getComputedStyle(probe).color; probe.remove()
      const m = c.match(/[\d.]+/g).map(Number); return m.slice(0, 3)
    }
    const lin = (c) => { const n = c / 255; return n <= 0.04045 ? n / 12.92 : Math.pow((n + 0.055) / 1.055, 2.4) }
    const lum = (rgb) => 0.2126 * lin(rgb[0]) + 0.7152 * lin(rgb[1]) + 0.0722 * lin(rgb[2])
    const cs = getComputedStyle(document.documentElement)
    const a = lum(toRgb(cs.getPropertyValue(fgName)))
    const b = lum(toRgb(cs.getPropertyValue(bgName)))
    return Math.round(((Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05)) * 100) / 100
  }, [fgVar, bgVar])
}

async function main() {
  let child = null; let browser = null
  const errors = []
  const external = []
  try {
    child = await startServer()
    browser = await chromium.launch({ executablePath: CHROME, headless: true })
    const state = { mode: 'ok', payload: baseSettings(), delay: 1400 }
    const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 }, colorScheme: 'light', reducedMotion: 'no-preference', locale: 'zh-CN' })
    const page = await ctx.newPage()
    page.on('pageerror', (e) => errors.push(e.message))
    page.on('console', (m) => { if (m.type() === 'error' && !m.text().includes('500')) errors.push(`console:${m.text().slice(0, 200)}`) })
    page.on('request', (r) => { try { const u = new URL(r.url()); if (!['127.0.0.1', 'localhost'].includes(u.hostname) && !r.url().startsWith('data:')) external.push(r.url()) } catch {} })
    let settingsRequests = 0
    page.on('request', (r) => { if (new URL(r.url()).pathname === '/api/v1/settings') settingsRequests += 1 })
    await setupRoutes(page, state)

    // ---- 1. Initial load with valid custom settings ----
    await page.goto(`${BASE}/`, { waitUntil: 'domcontentloaded' })
    await page.waitForFunction(() => document.querySelector('.brand-name')?.textContent?.trim() === '星港手记', null, { timeout: 8000 })
    await sleep(300)
    const home = await page.evaluate(() => {
      const q = (s) => document.querySelector(s)
      const navTexts = Array.from(document.querySelectorAll('.desktop-nav .nav-link')).map((a) => [a.textContent.trim(), a.getAttribute('href')])
      const panels = Array.from(document.querySelectorAll('.home-taxonomy .panel-head h2')).map((h) => h.textContent.trim())
      const sections = Array.from(document.querySelectorAll('.home-body > section')).map((s) => s.id)
      return {
        brand: q('.brand-name')?.textContent.trim(), logo: q('.brand-mark img')?.getAttribute('src'),
        avatar: q('.hero-avatar')?.getAttribute('src'),
        signature: q('.hero-signature-text')?.textContent.trim(),
        announcementText: q('.announcement-text')?.textContent, announcementImgs: document.querySelectorAll('.announcement-text *').length,
        footerNote: q('.footer-note')?.textContent, footerChildren: document.querySelectorAll('.footer-note *').length,
        socials: Array.from(document.querySelectorAll('.social-link')).map((a) => ({ text: a.textContent.trim(), href: a.getAttribute('href'), target: a.getAttribute('target'), rel: a.getAttribute('rel') })),
        rights: q('.footer-rights')?.textContent.trim(),
        navTexts, panels, sections,
        title: document.title, description: q('meta[name="description"]')?.getAttribute('content'),
        dataSettings: document.documentElement.dataset.settings,
        heroCustom: q('.home-hero')?.classList.contains('home-hero--custom'),
        heroImageVar: q('.home-hero')?.style.getPropertyValue('--home-art-image'),
        accent: getComputedStyle(document.documentElement).getPropertyValue('--accent').trim(),
        bodyFont: getComputedStyle(document.body).fontFamily,
      }
    })
    log(`HOME ${JSON.stringify(home)}`)
    check('home.brand_logo_avatar_applied', home.brand === '星港手记' && home.logo === MEDIA_URL && home.avatar === MEDIA_URL, home.brand)
    check('home.signature_applied', home.signature === '慢慢写，慢慢到达。', home.signature)
    check('home.announcement_plain_text_not_html', home.announcementText.includes('<img src=x onerror=alert(1)>') && home.announcementImgs === 0, { len: home.announcementText.length })
    check('home.footer_plain_text_not_html', home.footerNote === '页脚纯文本：<b>不是粗体</b>' && home.footerChildren === 0, home.footerNote)
    check('home.socials_secure_external_links', home.socials.length === 1 && home.socials[0].href === 'https://example.com/gh' && home.socials[0].target === '_blank' && home.socials[0].rel === 'noopener noreferrer', home.socials)
    check('home.rights_uses_brand', home.rights.includes('星港手记'), home.rights)
    check('home.nav_order_and_reserved_hidden', JSON.stringify(home.navTexts.map((n) => n[1])) === JSON.stringify(['/', '/archives', '/articles']), home.navTexts)
    check('home.modules_order_and_reserved_hidden', JSON.stringify(home.panels) === JSON.stringify(['按时间回看']) && home.sections.includes('taxonomy-1') && home.sections.indexOf('taxonomy-1') < home.sections.indexOf('latest'), { panels: home.panels, sections: home.sections })
    check('home.seo_title_description', home.title === '星港 SEO' && home.description === '星港描述 <script>alert(1)</script>', { title: home.title })
    check('home.theme_applied_font_sans', home.dataSettings === 'on' && /system-ui|Microsoft YaHei|sans-serif/.test(home.bodyFont), { accent: home.accent, bodyFont: home.bodyFont })
    check('home.hero_custom_background', home.heroCustom === true && home.heroImageVar.includes(MEDIA_URL), home.heroImageVar)
    const homeLight = { inkOnPaper: await contrastOf(page, '--ink', '--paper'), mutedOnPaper: await contrastOf(page, '--muted', '--paper'), accentOnPaper: await contrastOf(page, '--accent', '--paper'), onAccentOnAccent: await contrastOf(page, '--on-accent', '--accent') }
    check('contrast.home_light_default_accent', homeLight.inkOnPaper >= 4.5 && homeLight.mutedOnPaper >= 4.5 && homeLight.accentOnPaper >= 4.5 && homeLight.onAccentOnAccent >= 4.5, homeLight)
    await page.screenshot({ path: path.join(SHOTS, 'home-1440-light.png'), fullPage: false })

    // ---- 2. Navigation re-reads settings; page background + detail SEO title ----
    const before = settingsRequests
    await page.locator('.desktop-nav .nav-link', { hasText: '文章' }).click()
    await page.waitForURL('**/articles')
    await sleep(500)
    const articles = await page.evaluate(() => ({
      bg: document.querySelector('.site-page-image')?.style.backgroundImage, scrim: Boolean(document.querySelector('.site-page-scrim')),
      title: document.title, activeNav: document.querySelector('.nav-link.is-active')?.textContent.trim(),
    }))
    check('nav.rereads_settings_on_navigation', settingsRequests > before, { before, after: settingsRequests })
    check('pages.background_image_applied_with_scrim', articles.bg?.includes(MEDIA_URL) && articles.scrim === true, articles.bg)
    check('seo.non_home_title_uses_seo_title_and_active_nav', articles.title === '文章 · 星港 SEO' && articles.activeNav === '文章', { title: articles.title, active: articles.activeNav })
    await page.screenshot({ path: path.join(SHOTS, 'articles-1440-light.png'), fullPage: false })

    // ---- 3. Slow stale response must not overwrite newer settings ----
    state.mode = 'slow'; state.payload = baseSettings({ name: '过期响应', announcement: '过期公告' }); state.delay = 1500
    await page.locator('.desktop-nav .nav-link', { hasText: '归档' }).click()
    await page.waitForURL('**/archives')
    await sleep(150)
    state.payload = baseSettings({ name: '最新响应', announcement: '最新公告' }); state.delay = 150
    await page.locator('.desktop-nav .nav-link', { hasText: '首页' }).click()
    await page.waitForURL(`${BASE}/`)
    await page.waitForFunction(() => document.querySelector('.announcement-text')?.textContent === '最新公告', null, { timeout: 5000 })
    await sleep(1900)
    const afterRace = await page.evaluate(() => ({ brand: document.querySelector('.brand-name')?.textContent.trim(), ann: document.querySelector('.announcement-text')?.textContent }))
    check('race.slow_stale_settings_do_not_override_newer', afterRace.brand === '最新响应' && afterRace.ann === '最新公告', afterRace)

    // ---- 4. Failed reload keeps last valid settings ----
    state.mode = 'fail'
    await page.locator('.desktop-nav .nav-link', { hasText: '文章' }).click()
    await page.waitForURL('**/articles')
    await sleep(700)
    const afterFail = await page.evaluate(() => ({ brand: document.querySelector('.brand-name')?.textContent.trim(), dataSettings: document.documentElement.dataset.settings, bg: document.querySelector('.site-page-image')?.style.backgroundImage }))
    check('error.failed_reload_keeps_last_valid_settings', afterFail.brand === '最新响应' && afterFail.dataSettings === 'on' && afterFail.bg?.includes(MEDIA_URL), afterFail)

    // ---- 5. Dark theme + contrast, persistence, system ----
    state.mode = 'ok'; state.payload = baseSettings({ name: '最新响应' })
    await page.locator('.header-controls input[value="dark"]').first().click({ force: true })
    await sleep(300)
    const dark = await page.evaluate(() => ({ theme: document.documentElement.dataset.theme, stored: localStorage.getItem('personalsite:theme'), accent: getComputedStyle(document.documentElement).getPropertyValue('--accent').trim() }))
    const darkContrast = { inkOnPaper: await contrastOf(page, '--ink', '--paper'), mutedOnPaper: await contrastOf(page, '--muted', '--paper'), accentOnPaper: await contrastOf(page, '--accent', '--paper'), onAccentOnAccent: await contrastOf(page, '--on-accent', '--accent') }
    check('theme.manual_dark_persisted', dark.theme === 'dark' && dark.stored === 'dark', dark)
    check('contrast.manual_dark_default_accent', darkContrast.inkOnPaper >= 4.5 && darkContrast.mutedOnPaper >= 4.5 && darkContrast.accentOnPaper >= 4.5 && darkContrast.onAccentOnAccent >= 4.5, darkContrast)
    await page.reload({ waitUntil: 'domcontentloaded' })
    await page.waitForFunction(() => document.querySelector('.brand-name')?.textContent?.trim() === '最新响应', null, { timeout: 8000 })
    const reloaded = await page.evaluate(() => ({ theme: document.documentElement.dataset.theme }))
    check('theme.persisted_after_refresh', reloaded.theme === 'dark', reloaded)
    await page.locator('.header-controls input[value="system"]').first().click({ force: true })
    await page.emulateMedia({ colorScheme: 'dark' })
    await sleep(200)
    const sysDark = await page.evaluate(() => document.documentElement.dataset.theme)
    await page.emulateMedia({ colorScheme: 'light' })
    await sleep(200)
    const sysLight = await page.evaluate(() => document.documentElement.dataset.theme)
    check('theme.system_follows_os_changes', sysDark === 'dark' && sysLight === 'light', { sysDark, sysLight })

    // ---- 6. Site motion off, reduced motion, manual override ----
    state.mode = 'ok'; state.payload = baseSettings({ name: '动效关闭', motion: false, accent: '#FFFF00' })
    await page.goto(`${BASE}/`, { waitUntil: 'domcontentloaded' })
    await page.waitForFunction(() => document.querySelector('.brand-name')?.textContent?.trim() === '动效关闭', null, { timeout: 8000 })
    await sleep(200)
    const motionOff = await page.evaluate(() => ({ motion: document.documentElement.dataset.motion, disabled: document.querySelector('.header-controls .switch-button')?.disabled ?? null, toggleTitle: document.querySelector('.header-controls .switch-button')?.getAttribute('title') }))
    check('motion.site_off_disables_motion_and_toggle', motionOff.motion === 'off' && motionOff.disabled === true, motionOff)
    const yellowContrast = { light: { accentOnPaper: await contrastOf(page, '--accent', '--paper'), onAccentOnAccent: await contrastOf(page, '--on-accent', '--accent') } }
    await page.evaluate(() => localStorage.setItem('personalsite:theme', 'dark'))
    await page.reload({ waitUntil: 'domcontentloaded' })
    await page.waitForFunction(() => document.querySelector('.brand-name')?.textContent?.trim() === '动效关闭', null, { timeout: 8000 })
    yellowContrast.dark = { accentOnPaper: await contrastOf(page, '--accent', '--paper'), onAccentOnAccent: await contrastOf(page, '--on-accent', '--accent') }
    check('contrast.bright_accent_derived_readable', ['light', 'dark'].every((t) => yellowContrast[t].accentOnPaper >= 4.5 && yellowContrast[t].onAccentOnAccent >= 4.5), yellowContrast)

    // Reduced motion with site motion true.
    const ctxReduced = await browser.newContext({ viewport: { width: 768, height: 1024 }, colorScheme: 'light', reducedMotion: 'reduce', locale: 'zh-CN' })
    const p2 = await ctxReduced.newPage()
    p2.on('pageerror', (e) => errors.push(e.message))
    const s2 = { mode: 'ok', payload: baseSettings({ name: '动效偏好' }) }
    await setupRoutes(p2, s2)
    await p2.goto(`${BASE}/`, { waitUntil: 'domcontentloaded' })
    await p2.waitForFunction(() => document.querySelector('.brand-name')?.textContent?.trim() === '动效偏好', null, { timeout: 8000 })
    await sleep(250)
    const reduced = await p2.evaluate(() => ({ motion: document.documentElement.dataset.motion, osReduce: matchMedia('(prefers-reduced-motion: reduce)').matches, revealedHidden: Array.from(document.querySelectorAll('.reveal-item')).filter((el) => parseFloat(getComputedStyle(el).opacity) < 0.9).length }))
    check('motion.system_reduced_disables_motion', reduced.motion === 'off' && reduced.osReduce && reduced.revealedHidden === 0, reduced)
    await p2.screenshot({ path: path.join(SHOTS, 'home-768-light-reduced.png'), fullPage: false })
    await p2.evaluate(() => document.querySelector('.header-controls .switch-button')?.click())
    await sleep(150)
    const manual = await p2.evaluate(() => ({ motion: document.documentElement.dataset.motion, stored: localStorage.getItem('personalsite:motion') }))
    check('motion.manual_toggle_overrides_system_when_site_allows', manual.motion === 'on' && manual.stored === 'on', manual)

    // ---- 7. Invalid settings fall back field by field ----
    const ctxInv = await browser.newContext({ viewport: { width: 1440, height: 900 }, colorScheme: 'light', locale: 'zh-CN' })
    const p3 = await ctxInv.newPage()
    p3.on('pageerror', (e) => errors.push(e.message))
    const s3 = { mode: 'invalid', payload: {
      revision: -5, name: '   ', logo: 'javascript:alert(1)', avatar: 'https://evil.example/a.png', signature: 'x'.repeat(201),
      backgrounds: { home: 'https://evil.example/bg.png', articleDetail: '/api/v1/media/../../x', nope: MEDIA_URL },
      accent: 'red;background:url(x)', font: 'comic', opacity: 200, blur: -1, motion: 'yes', particles: 1,
      navigation: ['home', 'home', 'pages'], modules: ['latest', 'latest', 'music'],
      socials: [{ label: 'bad', url: 'javascript:alert(1)' }, { label: 'userinfo', url: 'https://user:pass@example.com' }, { label: 'ok', url: 'https://example.com/ok' }],
      footer: 123, player: { enabled: 'true', volume: 101 }, seo: { title: ['x'], description: 'y'.repeat(301) }, announcement: null,
    } }
    await setupRoutes(p3, s3)
    await p3.goto(`${BASE}/`, { waitUntil: 'domcontentloaded' })
    await sleep(900)
    const inv = await p3.evaluate(() => ({
      brand: document.querySelector('.brand-name')?.textContent.trim(), logoImg: Boolean(document.querySelector('.brand-mark img')), avatarImg: Boolean(document.querySelector('.hero-avatar')),
      signature: document.querySelector('.hero-signature-text')?.textContent.trim(), announcement: Boolean(document.querySelector('.site-announcement')),
      footer: document.querySelector('.footer-note')?.textContent.trim(), socials: Array.from(document.querySelectorAll('.social-link')).map((a) => a.getAttribute('href')),
      nav: Array.from(document.querySelectorAll('.desktop-nav .nav-link')).map((a) => a.getAttribute('href')),
      panels: Array.from(document.querySelectorAll('.home-taxonomy .panel-head h2')).map((h) => h.textContent.trim()), hasLatest: Boolean(document.querySelector('#latest')),
      accent: getComputedStyle(document.documentElement).getPropertyValue('--accent').trim(),
      title: document.title, description: document.querySelector('meta[name="description"]')?.getAttribute('content'),
      heroCustom: document.querySelector('.home-hero')?.classList.contains('home-hero--custom'), bodyBg: document.body.style.backgroundImage,
    }))
    log(`INVALID ${JSON.stringify(inv)}`)
    check('fallback.invalid_fields_reset_to_defaults', inv.brand === '个人博客' && inv.logoImg === false && inv.avatarImg === false && inv.signature === '愿每一次到站，都有故事可写。' && inv.announcement === false && inv.socials.length === 1 && inv.socials[0] === 'https://example.com/ok', { brand: inv.brand, socials: inv.socials })
    check('fallback.invalid_nav_modules_restore_defaults', JSON.stringify(inv.nav) === JSON.stringify(['/', '/articles', '/categories', '/tags', '/archives']) && JSON.stringify(inv.panels) === JSON.stringify(['按分类浏览', '按时间回看']) && inv.hasLatest, { nav: inv.nav, panels: inv.panels })
    check('fallback.invalid_theme_values_safe', !inv.heroCustom && inv.accent === '#5A4E80' && inv.title === '个人博客 · 慢慢写，认真生活', { accent: inv.accent, title: inv.title })
    await p3.close(); await ctxInv.close()

    // ---- 8. Responsive + keyboard + mobile nav with settings ----
    state.mode = 'ok'; state.payload = baseSettings({ name: '星港手记' })
    await page.evaluate(() => localStorage.setItem('personalsite:theme', 'light'))
    await page.setViewportSize({ width: 360, height: 780 })
    await page.goto(`${BASE}/`, { waitUntil: 'domcontentloaded' })
    await page.waitForFunction(() => document.querySelector('.brand-name')?.textContent?.trim() === '星港手记', null, { timeout: 8000 })
    await sleep(400)
    const m360 = await page.evaluate(() => ({ overflowX: document.documentElement.scrollWidth - window.innerWidth, toggleVisible: getComputedStyle(document.querySelector('.nav-toggle')).display !== 'none' }))
    check('responsive.360_no_horizontal_overflow', m360.overflowX <= 1 && m360.toggleVisible, m360)
    await page.screenshot({ path: path.join(SHOTS, 'home-360-light.png'), fullPage: false })
    await page.locator('.nav-toggle').focus()
    await page.keyboard.press('Enter')
    await sleep(250)
    const menuOpen = await page.evaluate(() => ({ expanded: document.querySelector('.nav-toggle')?.getAttribute('aria-expanded'), links: Array.from(document.querySelectorAll('.mobile-nav-link')).map((a) => a.getAttribute('href')) }))
    check('keyboard.mobile_menu_opens_with_enter_and_respects_nav', menuOpen.expanded === 'true' && JSON.stringify(menuOpen.links) === JSON.stringify(['/', '/archives', '/articles']), menuOpen)
    await page.screenshot({ path: path.join(SHOTS, 'home-360-menu-light.png'), fullPage: false })
    await page.keyboard.press('Escape')
    await sleep(150)
    const menuClosed = await page.evaluate(() => ({ expanded: document.querySelector('.nav-toggle')?.getAttribute('aria-expanded'), focusOnToggle: document.activeElement === document.querySelector('.nav-toggle') }))
    check('keyboard.escape_closes_menu_and_restores_focus', menuClosed.expanded === 'false' && menuClosed.focusOnToggle, menuClosed)

    await page.setViewportSize({ width: 768, height: 1024 })
    await sleep(300)
    const m768 = await page.evaluate(() => ({ overflowX: document.documentElement.scrollWidth - window.innerWidth, nav: Array.from(document.querySelectorAll('.desktop-nav .nav-link')).map((a) => a.getAttribute('href')) }))
    check('responsive.768_no_overflow_settings_nav', m768.overflowX <= 1 && JSON.stringify(m768.nav) === JSON.stringify(['/', '/archives', '/articles']), m768)
    await page.screenshot({ path: path.join(SHOTS, 'home-768-light.png'), fullPage: false })

    await page.setViewportSize({ width: 1440, height: 900 })
    await page.evaluate(() => localStorage.setItem('personalsite:theme', 'dark'))
    await page.goto(`${BASE}/articles`, { waitUntil: 'domcontentloaded' })
    await page.waitForFunction(() => document.querySelector('.brand-name')?.textContent?.trim() === '星港手记', null, { timeout: 8000 })
    await sleep(500)
    const d1440 = await page.evaluate(() => ({ theme: document.documentElement.dataset.theme, overflowX: document.documentElement.scrollWidth - window.innerWidth, bg: document.querySelector('.site-page-image')?.style.backgroundImage }))
    check('responsive.1440_dark_page_background', d1440.theme === 'dark' && d1440.overflowX <= 1 && d1440.bg?.includes(MEDIA_URL), d1440)
    await page.screenshot({ path: path.join(SHOTS, 'articles-1440-dark.png'), fullPage: false })

    check('diag.no_page_errors', errors.length === 0, errors.slice(0, 5))
    check('diag.no_external_requests', external.length === 0, external.slice(0, 5))
    await ctx.close(); await ctxReduced.close()
  } finally {
    if (browser) await browser.close().catch(() => {})
    if (child) child.kill()
  }
  const failed = checks.filter((c) => !c.ok).map((c) => c.name)
  fs.writeFileSync(REPORT, JSON.stringify({ boundaryStub: 'GET /api/v1/settings and GET /api/v1/media/* fulfilled by Playwright route (real backend 8080 lacks V4/media)', total: checks.length, passed: checks.length - failed.length, failed, checks }, null, 2))
  log(`\nSUMMARY ${checks.length - failed.length}/${checks.length} passed; failed=${JSON.stringify(failed)}`)
  process.exit(failed.length === 0 ? 0 : 1)
}
main().catch((e) => { log(`FATAL ${e.stack || e}`); process.exit(2) })
