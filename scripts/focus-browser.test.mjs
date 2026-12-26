import assert from 'node:assert/strict';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';
import test from 'node:test';

// Run after pnpm --dir apps/web build:pages. Serve the same files as the public site.
const { chromium } = createRequire(new URL('../packages/markdown/package.json', import.meta.url))('playwright-core');
const { preview } = createRequire(new URL('../apps/web/package.json', import.meta.url))('vite');
const root = fileURLToPath(new URL('../apps/web/.local/', import.meta.url));

test('focus desk on the local Pages build', async t => {
  const server = await preview({configFile: false, root, build: {outDir: 'published-pages-site'}, preview: {host: '127.0.0.1', port: 0}});
  t.after(() => server.close());
  const browser = await chromium.launch({channel: 'chrome'});
  t.after(() => browser.close());
  const url = server.resolvedUrls.local[0];
  const errors = [];
  async function openPage(setup) {
    const page = await browser.newPage({colorScheme: 'light', viewport: {width: 1280, height: 720}});
    page.setDefaultTimeout(5000);
    page.on('pageerror', error => errors.push(error.message));
    if (setup) await page.addInitScript(setup);
    await page.goto(url);
    await page.getByRole('button', {name: '打开专注面板'}).click();
    return page;
  }

  await t.test('blocked storage keeps navigation usable and allows retry after access returns', async () => {
    const page = await openPage(() => {
      Object.defineProperty(window, 'localStorage', {get() { throw new DOMException('blocked', 'SecurityError'); }});
      indexedDB.open = () => { throw new DOMException('blocked', 'SecurityError'); };
    });
    await page.getByText(/无法读取或结算/).waitFor();
    await page.getByRole('button', {name: '切换深色'}).click();
    await page.waitForSelector('html[data-theme=dark]');
    await page.evaluate(() => document.addEventListener('click', () => { delete indexedDB.open; }, {once: true, capture: true}));
    await page.getByRole('button', {name: '重试'}).click();
    await page.getByRole('button', {name: '开始专注'}).waitFor();
  });

  await t.test('failed save survives background refresh and a second attempt records exactly once', async () => {
    const page = await openPage();
    const click = name => page.getByRole('button', {name, exact: true}).click();
    await page.locator('[name=study-title]').fill('网络复习');
    await click('开始专注');
    await page.getByRole('timer').waitFor();
    await page.evaluate(() => {
      const put = IDBObjectStore.prototype.put;
      IDBObjectStore.prototype.put = function (...args) {
        if (this.name !== 'focus') return put.apply(this, args);
        IDBObjectStore.prototype.put = put;
        throw new DOMException('full', 'QuotaExceededError');
      };
    });
    await click('结束并记录');
    await page.getByText(/存储空间不足/).waitFor();
    await page.evaluate(() => window.dispatchEvent(new Event('focus')));
    await page.waitForFunction(() => !document.querySelector('.focus-actions button')?.disabled);
    assert.match(await page.getByRole('alert').innerText(), /未保存/);
    assert.equal(await page.locator('.focus-records li').count(), 0);
    await click('结束并记录');
    await page.locator('.focus-chart').waitFor();
    await page.reload();
    await click('打开专注面板');
    await page.locator('.focus-chart').waitFor();
    assert.equal(await page.locator('.focus-records li').count(), 1);
    for (const [width, height] of [[360,740],[390,844],[844,390],[768,1024],[1440,900],[1280,720]]) {
      await page.setViewportSize({width, height});
      await page.waitForFunction(() => {
        const panel = document.querySelector('#focus-panel').getBoundingClientRect();
        return panel.top >= document.querySelector('header').getBoundingClientRect().bottom &&
          panel.left >= 0 && panel.right <= innerWidth && panel.bottom <= innerHeight;
      });
    }
    await click('切换深色');
    await page.waitForSelector('html[data-theme=dark]');
    await page.locator('.focus-chart-legend button').click();
    assert.equal(await page.locator('.focus-chart-legend button').getAttribute('aria-pressed'), 'true');
    await click('切换浅色');
    await page.waitForSelector('html[data-theme=light]');
  });
  assert.deepEqual(errors, []);
});
