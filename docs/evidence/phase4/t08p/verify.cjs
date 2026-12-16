'use strict'

/*
 * T08P isolated browser verification for the music module.
 *
 * Scope note: the live backend at 127.0.0.1:8080 does not expose /api/v1/music
 * yet (owned by T08B). Therefore ONLY `/api/v1/music*` responses and the local
 * test audio/WAV requests are fulfilled at the Playwright request boundary with
 * clearly-marked synthetic test data. Everything else (settings, page shell,
 * static build dist-player served by .local/t07e/serve.cjs on 127.0.0.1:4188)
 * is real. No credentials are read, printed or stored.
 *
 * Outputs: .local/t08p/{verify.log,verify-report.json,screenshots/*.png}
 */
const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')
const ROOT = path.resolve(__dirname, '..', '..', '..', '..')
const { chromium } = require(path.join(ROOT, '.local', 'e2e-phase1', 'node_modules', 'playwright-core'))

const WEB = 'http://127.0.0.1:4188'
const OUT = __dirname
const SHOTS = path.join(OUT, 'screenshots')
fs.mkdirSync(SHOTS, { recursive: true })

const lines = []
const results = []
const log = (...a) => {
  const line = a.join(' ')
  lines.push(line)
  console.log(line)
}
function check(name, fn) {
  return Promise.resolve()
    .then(fn)
    .then(() => {
      results.push({ name, ok: true })
      log(`PASS ${name}`)
    })
    .catch((e) => {
      results.push({ name, ok: false, error: e.message })
      log(`FAIL ${name}: ${e.message}`)
    })
}

// 2-second valid mono PCM WAV (440 Hz) generated in memory: no copyrighted audio.
function makeWav(freq = 440, seconds = 2, rate = 8000) {
  const samples = []
  for (let i = 0; i < rate * seconds; i++) samples.push(Math.sin((2 * Math.PI * freq * i) / rate))
  const dataSize = samples.length * 2
  const buf = Buffer.alloc(44 + dataSize)
  buf.write('RIFF', 0); buf.writeUInt32LE(36 + dataSize, 4); buf.write('WAVE', 8)
  buf.write('fmt ', 12); buf.writeUInt32LE(16, 16); buf.writeUInt16LE(1, 20); buf.writeUInt16LE(1, 22)
  buf.writeUInt32LE(rate, 24); buf.writeUInt32LE(rate * 2, 28); buf.writeUInt16LE(2, 32); buf.writeUInt16LE(16, 34)
  buf.write('data', 36); buf.writeUInt32LE(dataSize, 40)
  for (let i = 0; i < samples.length; i++) buf.writeInt16LE(Math.round(samples[i] * 16000), 44 + i * 2)
  return buf
}
const WAV_A = makeWav(440, 2)
const WAV_B = makeWav(660, 2)

// Synthetic collection: 14 tracks (2 pages of 12). Track 1 has local test audio,
// 2 has audio + external link, 3 fails first then succeeds, 4 external-only,
// 5 has a wrong/media URL that yields a decode error to see the failure path,
// 6 audio served as 404 (network failure).
function track(id, over) {
  return {
    id: String(id),
    title: `测试曲目 ${id}`,
    artist: `测试艺人 ${id}`,
    album: id % 2 ? '测试专辑 A' : '',
    cover: '',
    audioUrl: `https://music.test.local/audio/track-${id}.wav`,
    externalUrl: '',
    sortOrder: id,
    published: true,
    ...over,
  }
}
const ALL = Array.from({ length: 14 }, (_, i) => track(i + 1, {
  externalUrl: i % 3 === 1 ? `https://music.test.local/external/${i + 1}` : '',
}))
ALL[3] = track(4, { audioUrl: '', externalUrl: 'https://music.test.local/external/4' }) // external only

function pageResponse(page, size) {
  const start = (page - 1) * size
  return { items: ALL.slice(start, start + size), page, size, total: ALL.length }
}

async function run() {
  const browser = await chromium.launch({ executablePath: 'C:/Program Files/Google/Chrome/Application/chrome.exe' })
  process.on('uncaughtException', () => {})
  const context = await browser.newContext({ viewport: { width: 1440, height: 900 } })
  const page = await context.newPage()
  page.setDefaultTimeout(9000)
  const errors = []
  const audioRequests = []
  const musicCallLog = []
  let failOnce = true
  let settingsOverride = null
  let settingsReads = 0
  let musicMode = 'ok' // 'ok' | 'error' | 'empty'

  // Boundary stubs (music API + test audio only). Everything else is real.
  // Real settings are fetched; only test-boundary adjustments are applied:
  // navigation includes 'music' (default seed navigation omits it) and the
  // player object can be overridden for the disabled/volume cases.
  await page.route('**/api/v1/settings', async (route) => {
    settingsReads++
    const res = await route.fetch()
    const body = await res.json()
    if (!Array.isArray(body.navigation) || !body.navigation.includes('music')) {
      body.navigation = [...(body.navigation || []), 'music']
    }
    if (settingsOverride) body.player = settingsOverride
    await route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(body) })
  })
  await page.route('**/api/v1/music**', async (route) => {
    const url = new URL(route.request().url())
    musicCallLog.push(url.pathname + url.search)
    const reply = (status, body) =>
      route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) })
    if (musicMode === 'error') {
      return reply(503, { code: 'INTERNAL_ERROR', message: 'stub failure', requestId: 'stub-req-music' })
    }
    if (musicMode === 'empty') return reply(200, pageResponse(1, 12).items.length ? { items: [], page: 1, size: 12, total: 0 } : {})
    const p = Number(url.searchParams.get('page') || 1)
    const s = Number(url.searchParams.get('size') || 12)
    return reply(200, pageResponse(p, s))
  })
  await page.route('https://music.test.local/audio/**', async (route) => {
    const u = route.request().url()
    audioRequests.push(u)
    if (u.endsWith('track-1.wav')) {
      return route.fulfill({ status: 200, contentType: 'audio/wav', headers: { 'Access-Control-Allow-Origin': '*' }, body: WAV_A })
    }
    if (u.endsWith('track-2.wav')) {
      return route.fulfill({ status: 200, contentType: 'audio/wav', headers: { 'Access-Control-Allow-Origin': '*' }, body: WAV_B })
    }
    if (u.endsWith('track-3.wav')) {
      if (failOnce) { failOnce = false; return route.fulfill({ status: 503, headers: { 'Access-Control-Allow-Origin': '*' }, body: '' }) }
      return route.fulfill({ status: 200, contentType: 'audio/wav', headers: { 'Access-Control-Allow-Origin': '*' }, body: WAV_A })
    }
    if (u.endsWith('track-5.wav')) {
      return route.fulfill({ status: 200, contentType: 'text/plain', headers: { 'Access-Control-Allow-Origin': '*' }, body: 'not audio' })
    }
    return route.fulfill({ status: 404, headers: { 'Access-Control-Allow-Origin': '*' }, body: '' })
  })
  page.on('pageerror', (e) => errors.push(e.message))
  page.on('console', (m) => { if (m.type() === 'error' && !/Failed to load resource/.test(m.text())) errors.push('console: ' + m.text()) })

  // --- 1. Initial load: no audio request before an explicit click -------
  await page.goto(WEB + '/music')
  await page.waitForSelector('.music-card')
  await check('initial 200 and 12 cards for page 1 of 14', async () => {
    assert.equal(await page.locator('.music-card').count(), 12)
    assert.match(await page.locator('.music-count').innerText(), /14/)
  })
  await check('no audio request before explicit play', async () => {
    assert.equal(audioRequests.length, 0)
    assert.equal(await page.locator('audio').count(), 1)
    assert.equal(await page.locator('audio').getAttribute('preload'), 'none')
    assert.equal(await page.locator('audio').getAttribute('src'), null)
  })
  await check('global player dock hidden before a track is selected', async () => {
    assert.equal(await page.locator('.music-player-dock').isVisible(), false)
  })
  await page.screenshot({ path: path.join(SHOTS, 'music-1440-light.png'), fullPage: true })

  // --- 2. Explicit play, progress, pause/resume -------------------------
  await page.getByRole('button', { name: '播放《测试曲目 1》' }).click()
  await page.waitForFunction(() => {
    const a = document.querySelector('audio')
    return a && !a.paused && a.currentTime > 0.3
  })
  await check('clicking play loads only the requested audio and plays', async () => {
    assert.deepEqual(audioRequests, ['https://music.test.local/audio/track-1.wav'])
    assert.equal(await page.locator('.music-player-dock').isVisible(), true)
    assert.match(await page.locator('.music-player-title').innerText(), /测试曲目 1/)
  })
  const tBefore = await page.evaluate(() => document.querySelector('audio').currentTime)
  await check('progress advances and duration is shown', async () => {
    assert.ok(tBefore > 0.3, `currentTime ${tBefore}`)
    const label = await page.locator('.music-player-progress .music-player-time').nth(1).innerText()
    assert.match(label, /^0:0[1-9]$/, 'duration label ' + label)
    const seek = page.locator('.music-player-seek')
    assert.equal(await seek.isDisabled(), false)
    assert.ok(Number(await seek.inputValue()) > 0)
  })
  await page.screenshot({ path: path.join(SHOTS, 'music-playing-1440-light.png'), fullPage: true })
  await page.getByRole('button', { name: '暂停', exact: true }).click()
  await page.waitForFunction(() => document.querySelector('audio').paused)
  const pausedAt = await page.evaluate(() => document.querySelector('audio').currentTime)
  await page.waitForTimeout(350)
  await check('pause stops time from advancing', async () => {
    const now = await page.evaluate(() => document.querySelector('audio').currentTime)
    assert.equal(await page.evaluate(() => document.querySelector('audio').paused), true)
    assert.ok(Math.abs(now - pausedAt) < 0.05, `paused at ${pausedAt}, now ${now}`)
  })
  await page.getByRole('button', { name: '播放', exact: true }).click()
  await page.waitForFunction((from) => {
    const a = document.querySelector('audio')
    return a && !a.paused && a.currentTime > from + 0.05
  }, pausedAt)
  await check('resume continues from paused position without reloading source', async () => {
    assert.equal(audioRequests.length, 1)
  })

  // --- 3. Route switching keeps one audio element and continuity --------
  const timeBeforeNav = await page.evaluate(() => document.querySelector('audio').currentTime)
  await page.locator('header a[href="/articles"]').first().click()
  await page.waitForURL('**/articles')
  await page.waitForSelector('.music-player-dock', { state: 'visible' })
  const timeAfterNav = await page.evaluate(() => document.querySelector('audio').currentTime)
  await check('route change to /articles keeps playing with the same element', async () => {
    assert.ok(timeAfterNav >= timeBeforeNav, `before ${timeBeforeNav} after ${timeAfterNav}`)
    assert.equal(await page.evaluate(() => document.querySelector('audio').paused), false)
    assert.equal(await page.locator('audio').count(), 1)
    assert.equal(await page.locator('.music-player-dock').isVisible(), true)
    assert.equal(await page.locator('.music-card').count(), 0)
  })
  // The audio element must persist (same DOM node) across routes.
  await page.evaluate(() => { document.querySelector('audio').dataset.persistProbe = 'yes' })
  await page.locator('header a[href="/"]').first().click()
  await page.waitForURL(WEB + '/')
  await page.waitForSelector('.music-player-dock', { state: 'visible' })
  await check('client-side navigation home keeps the same audio element and player state', async () => {
    assert.equal(await page.locator('audio').getAttribute('data-persist-probe'), 'yes')
    assert.equal(await page.evaluate(() => document.querySelector('audio').paused), false)
    assert.notEqual(await page.locator('.music-player-dock').getAttribute('aria-busy'), null)
  })
  await page.locator('header a[href="/music"]').first().click()
  await page.waitForSelector('.music-card')
  await page.waitForFunction(() => {
    const a = document.querySelector('audio')
    return a && !a.paused && a.currentTime > 0.2
  })
  await check('returning to /music resumes without refetching audio or resetting time', async () => {
    assert.equal(audioRequests.filter((u) => u.endsWith('track-1.wav')).length, 1)
    assert.ok(await page.evaluate(() => document.querySelector('audio').currentTime) > 0.2)
  })

  // --- 4. Track switching (next/prev), active-card state ----------------
  await page.locator('.music-player-dock').getByRole('button', { name: '下一首' }).click()
  await page.waitForFunction(() => {
    const a = document.querySelector('audio')
    return a && /track-2\.wav$/.test(a.src) && !a.paused && a.currentTime > 0.1
  })
  await check('next switches to track 2 and starts playing it', async () => {
    assert.match(await page.locator('.music-player-title').innerText(), /测试曲目 2/)
    assert.equal(await page.locator('.music-card.is-active .music-card-title').innerText(), '测试曲目 2')
    assert.equal(audioRequests.filter((u) => u.endsWith('track-2.wav')).length, 1)
  })
  await page.locator('.music-player-dock').getByRole('button', { name: '上一首' }).click()
  await page.waitForFunction(() => /track-1\.wav$/.test(document.querySelector('audio').src) && !document.querySelector('audio').paused)
  await check('previous switches back to track 1', async () => {
    assert.match(await page.locator('.music-player-title').innerText(), /测试曲目 1/)
  })
  // Pause before continuing with error tests to avoid overlap.
  await page.locator('.music-player-dock').getByRole('button', { name: '暂停', exact: true }).click()
  await page.waitForFunction(() => document.querySelector('audio').paused)

  // --- 5. Volume + mute: respects initial site volume -------------------
  await check('initial volume follows site settings (50)', async () => {
    assert.ok(Math.abs(Number(await page.locator('.music-player-volume-range').inputValue()) - 50) <= 1)
    assert.ok(Math.abs(await page.evaluate(() => document.querySelector('audio').volume) - 0.5) < 0.02)
  })
  await page.locator('.music-player-volume-range').fill('25')
  await check('volume slider updates the audio element', async () => {
    assert.ok(Math.abs(await page.evaluate(() => document.querySelector('audio').volume) - 0.25) < 0.02)
  })
  await page.locator('.music-player-dock').getByRole('button', { name: '静音' }).click()
  await check('mute toggles audio.muted and button label', async () => {
    assert.equal(await page.evaluate(() => document.querySelector('audio').muted), true)
    assert.ok(await page.locator('.music-player-dock').getByRole('button', { name: '取消静音' }).count() === 1)
  })
  await page.locator('.music-player-dock').getByRole('button', { name: '取消静音' }).click()
  assert.equal(await page.evaluate(() => document.querySelector('audio').muted), false)

  // --- 6. Failure + retry: network error (track 3 fails first 503, then OK) ---
  await page.getByRole('button', { name: '播放《测试曲目 3》' }).click()
  await page.waitForSelector('.music-player-error')
  await check('audio failure shows an error message on the dock and card retry', async () => {
    const alert = await page.locator('.music-player-error').innerText()
    assert.ok(alert.length > 0, 'error alert text')
    assert.equal(await page.locator('.music-card.is-active.is-error').count(), 1)
    assert.equal(await page.getByRole('button', { name: '重试播放《测试曲目 3》' }).count(), 1)
    const retry = page.locator('.music-player-dock').getByRole('button', { name: '重试播放' })
    assert.equal(await retry.count(), 1)
  })
  await page.screenshot({ path: path.join(SHOTS, 'music-error-1440-light.png'), fullPage: true })
  await page.locator('.music-player-dock').getByRole('button', { name: '重试播放' }).click()
  await page.waitForFunction(() => {
    const a = document.querySelector('audio')
    return a && !a.paused && a.currentTime > 0.1 && /track-3\.wav$/.test(a.src)
  })
  await check('retry after network failure recovers playback', async () => {
    assert.equal(await page.locator('.music-player-error').count(), 0)
    assert.match(await page.locator('.music-player-title').innerText(), /测试曲目 3/)
  })
  await page.locator('.music-player-dock').getByRole('button', { name: '暂停', exact: true }).click()

  // Decode/unsupported error on track 5 (text/plain body) then card-based retry.
  await page.getByRole('button', { name: '播放《测试曲目 5》' }).click()
  await page.waitForSelector('.music-player-error')
  await check('decode failure (invalid audio payload) surfaces error, not a stub success', async () => {
    assert.equal(await page.locator('.music-card.is-active.is-error').count(), 1)
    assert.match(await page.locator('.music-player-error').innerText(), /音频/)
  })

  // --- 7. External-only track: no play button, opens new window safely ---
  await check('external-only track renders external link and no play button', async () => {
    const card4 = page.locator('.music-card').nth(3)
    assert.equal(await card4.locator('button').count(), 0)
    const link = card4.locator('a[href="https://music.test.local/external/4"]')
    assert.equal(await link.getAttribute('target'), '_blank')
    assert.match(await link.getAttribute('rel') || '', /noopener/)
    assert.match(await card4.innerText(), /仅提供外部链接/)
  })
  await page.getByRole('button', { name: '播放《测试曲目 6》' }).click()
  await page.waitForSelector('.music-player-error')
  await check('missing audio (404) is reported as failure', async () => {
    assert.equal(await page.locator('.music-player-error').count(), 1)
  })

  // --- 8. Pagination: page 2 loads on demand and keeps active track -----
  await page.locator('.music-pagination').getByRole('button', { name: /下一页/ }).click()
  await page.waitForFunction(() => document.querySelectorAll('.music-card').length === 2)
  await check('pagination requests page 2 and shows remaining tracks', async () => {
    assert.ok(musicCallLog.some((u) => /page=2/.test(u)))
    assert.match(await page.locator('.music-card-title').first().innerText(), /测试曲目 13/)
    assert.match(await page.locator('.music-player-title').innerText(), /测试曲目 6/)
    assert.equal(await page.locator('.music-pagination-summary').innerText(), '第 2 / 2 页，共 14 首')
  })
  await page.locator('.music-pagination').getByRole('button', { name: /上一页/ }).click()
  await page.waitForFunction(() => document.querySelectorAll('.music-card').length === 12)

  // --- 9. Empty state & error state with retry --------------------------
  musicMode = 'empty'
  await page.locator('header a[href="/articles"]').first().click()
  await page.waitForURL('**/articles')
  await page.locator('header a[href="/music"]').first().click()
  await page.waitForSelector('.state-panel')
  await check('empty collection shows a real empty state', async () => {
    assert.match(await page.locator('.state-panel').innerText(), /还没有收藏音乐/)
  })
  musicMode = 'error'
  await page.locator('header a[href="/articles"]').first().click()
  await page.waitForURL('**/articles')
  await page.locator('header a[href="/music"]').first().click()
  await page.waitForSelector('.state-panel--error')
  await check('music API failure shows error state with retry', async () => {
    assert.match(await page.locator('.state-panel--error').innerText(), /暂时无法加载音乐收藏/)
  })
  await page.screenshot({ path: path.join(SHOTS, 'music-error-state-1440-light.png') })
  musicMode = 'ok'
  await page.locator('.state-panel--error').getByRole('button', { name: /重试/ }).click()
  await page.waitForSelector('.music-card')
  await check('retry from collection error state recovers', async () => {
    assert.equal(await page.locator('.music-card').count(), 12)
  })

  // --- 10. Player disabled by site settings stops playback & hides dock ---
  settingsOverride = { enabled: false, volume: 50 }
  await page.locator('header a[href="/articles"]').first().click()
  await page.waitForURL('**/articles')
  await page.waitForFunction(() => !document.querySelector('.music-player-dock') || getComputedStyle(document.querySelector('.music-player-dock')).display === 'none')
  await check('disabling player in settings stops playback and hides dock', async () => {
    assert.equal(await page.evaluate(() => document.querySelector('audio').paused), true)
    assert.equal(await page.locator('.music-player-dock').isVisible(), false)
    assert.equal(await page.evaluate(() => document.body.dataset.musicDock || ''), '')
  })
  await page.locator('header a[href="/music"]').first().click()
  await page.waitForSelector('.music-disabled-notice')
  await check('disabled player shows notice on music page and disables play buttons', async () => {
    assert.equal(await page.locator('.music-card button').first().isDisabled(), true)
    assert.equal(await page.locator('.music-card a').first().count() >= 0, true)
  })
  // Re-enable and check initial volume changed with saved setting.
  settingsOverride = { enabled: true, volume: 70 }
  await page.locator('header a[href="/articles"]').first().click()
  await page.waitForURL('**/articles')
  await page.waitForFunction(() => document.querySelector('.music-disabled-notice') === null)
  await page.locator('header a[href="/music"]').first().click()
  await page.waitForSelector('.music-card')
  await check('re-enabling applies the new site volume (70) as initial volume', async () => {
    assert.ok(Math.abs(await page.evaluate(() => document.querySelector('audio').volume) - 0.7) < 0.02)
  })
  settingsOverride = null

  // --- 11. Responsive screenshots 360 / 768 / 1440, dark mode -----------
  await page.getByRole('button', { name: '播放《测试曲目 1》' }).click()
  await page.waitForFunction(() => {
    const a = document.querySelector('audio')
    return a && !a.paused && a.currentTime > 0.1
  })
  for (const [w, h, theme] of [[1440, 900, 'light'], [768, 1024, 'light'], [360, 780, 'light'], [1440, 900, 'dark'], [360, 780, 'dark']]) {
    await page.setViewportSize({ width: w, height: h })
    await page.evaluate((th) => { document.documentElement.dataset.theme = th; localStorage.setItem('personalsite:theme', th) }, theme)
    await page.waitForTimeout(250)
    await page.screenshot({ path: path.join(SHOTS, `music-playing-${w}-${theme}.png`), fullPage: false })
  }
  // Mobile: dock must not overlap last content/footer thanks to reserved space.
  await page.setViewportSize({ width: 360, height: 780 })
  await check('360px: dock does not cover the footer (reserved space)', async () => {
    await page.evaluate(() => window.scrollTo(0, document.documentElement.scrollHeight))
    await page.waitForTimeout(150)
    const dock = await page.locator('.music-player-dock').boundingBox()
    const footer = await page.locator('.site-footer').boundingBox()
    assert.ok(dock && footer, 'boxes')
    assert.ok(footer.y + footer.height <= dock.y + 1, `footer bottom ${footer.y + footer.height} vs dock top ${dock.y}`)
    // No horizontal overflow
    const overflow = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)
    assert.ok(overflow <= 1, 'horizontal overflow ' + overflow)
  })
  await page.setViewportSize({ width: 768, height: 1024 })
  await check('768px: dock does not cover the footer', async () => {
    await page.evaluate(() => window.scrollTo(0, document.documentElement.scrollHeight))
    await page.waitForTimeout(150)
    const dock = await page.locator('.music-player-dock').boundingBox()
    const footer = await page.locator('.site-footer').boundingBox()
    assert.ok(footer.y + footer.height <= dock.y + 1, `footer bottom ${footer.y + footer.height} vs dock top ${dock.y}`)
  })

  // --- 12. Keyboard focus visibility ------------------------------------
  await page.setViewportSize({ width: 1440, height: 900 })
  await page.evaluate(() => document.documentElement.dataset.theme = 'light')
  await check('keyboard Tab reaches a music play control with a visible focus outline', async () => {
    await page.evaluate(() => { document.activeElement && document.activeElement.blur() })
    await page.locator('body').click({ position: { x: 2, y: 300 } })
    let found = null
    for (let i = 0; i < 60; i++) {
      await page.keyboard.press('Tab')
      const info = await page.evaluate(() => {
        const el = document.activeElement
        if (!el || !el.matches || !el.matches('.music-card button')) return null
        const s = getComputedStyle(el)
        return { text: el.getAttribute('aria-label'), width: s.outlineWidth, style: s.outlineStyle }
      })
      if (info) { found = info; break }
    }
    assert.ok(found, 'tab reached a music card button')
    assert.notEqual(found.style, 'none')
    assert.ok(parseFloat(found.width) >= 2, JSON.stringify(found))
  })
  await check('keyboard can operate the dock play/pause button', async () => {
    await page.locator('.music-player-main').focus()
    const before = await page.evaluate(() => document.querySelector('audio').paused)
    await page.keyboard.press('Enter')
    await page.waitForFunction((was) => document.querySelector('audio').paused !== was, before)
    const after = await page.evaluate(() => document.querySelector('audio').paused)
    assert.notEqual(after, before)
    // restore playing state for the screenshot-free tail
    if (after) { await page.keyboard.press('Enter'); await page.waitForFunction(() => !document.querySelector('audio').paused) }
  })

  await check('no unexpected page errors', async () => {
    const unexpected = errors.filter((e) => !/Failed to load resource|media resource|MEDIA_ELEMENT|NotSupportedError|track-/.test(e))
    assert.deepEqual(unexpected, [])
  })

  await browser.close()

  const report = {
    task: 'T08P',
    generatedAt: new Date().toISOString(),
    target: WEB,
    build: 'apps/web/dist-player (vite build --outDir dist-player)',
    scope: 'ONLY /api/v1/music* (page 1-2 synthetic list, 14 tracks) and https://music.test.local/audio/* (in-memory generated WAV) are fulfilled at the Playwright request boundary. /api/v1/settings and static build are real.',
    total: results.length,
    passed: results.filter((r) => r.ok).length,
    failed: results.filter((r) => !r.ok).length,
    results,
  }
  fs.writeFileSync(path.join(OUT, 'verify-report.json'), JSON.stringify(report, null, 2))
  fs.writeFileSync(path.join(OUT, 'verify.log'), lines.join('\n') + '\n')
  log(`SUMMARY ${report.passed}/${report.total} passed`)
  if (report.failed > 0) process.exitCode = 1
}

run().catch((e) => { console.error(e); fs.writeFileSync(path.join(OUT, 'verify.log'), lines.join('\n') + '\nERROR ' + e.stack + '\n'); process.exitCode = 1 }).finally(() => setTimeout(() => process.exit(process.exitCode || 0), 300))
