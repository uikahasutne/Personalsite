import assert from 'node:assert/strict';
import test from 'node:test';
import { pagesBrowser } from './pages-browser.mjs';

// The local publication currently has long notes. Exercise both readers on the same text.
const slug = encodeURIComponent(process.env.READING_TEST_SLUG || 'network');
const note = 'd/notes?note=' + slug;
const article = 'd/articles?post=' + slug;

test('reading memory across visits', async t => {
  const { browser, url } = await pagesBrowser(t);
  await t.test('legacy progress is automatic and an explicit chapter overrides it', async () => {
    const page = await browser.newPage({reducedMotion: 'reduce'});
    await page.goto(url);
    await page.evaluate(id => localStorage.setItem('studio:reading:' + id, '2600'), decodeURIComponent(slug));
    await page.goto(url + note);
    await page.waitForFunction(() => document.querySelector('.reading-surface')?.scrollTop > 2500, null, {timeout: 5000});
    const heading = page.locator('#prose :is(h1,h2,h3)[id]').first();
    const id = await heading.getAttribute('id');
    await page.goto(url);
    await page.goto(url + note + '#' + encodeURIComponent(id));
    await heading.waitFor();
    await page.waitForFunction(id => {
      const distance = document.getElementById(id).getBoundingClientRect().top -
        document.querySelector('.reading-surface').getBoundingClientRect().top;
      return distance >= 0 && distance < 100;
    }, id, {timeout: 3500});
    await page.close();
  });
  await t.test('blocked storage keeps the text readable and explains why progress is unavailable', async () => {
    const page = await browser.newPage();
    await page.addInitScript(() => Object.defineProperty(window, 'localStorage', {
      get() { throw new DOMException('blocked', 'SecurityError'); },
    }));
    await page.goto(url + note);
    await page.locator('#prose .md-content').waitFor({timeout: 6000});
    await page.getByRole('button', {name: '阅读工具', exact: true}).click();
    await page.getByText(/无法保存阅读位置/).waitFor({timeout: 3000});
    await page.close();
  });
  await t.test('a late layout change preserves the section until the user scrolls', async () => {
    const page = await browser.newPage({ reducedMotion: 'reduce' });
    await page.goto(url + note);
    const heading = page.locator('#prose :is(h1,h2,h3)[id]').nth(4);
    await heading.evaluate(el => el.scrollIntoView());
    await page.getByRole('button', {name: '返回顶部'}).waitFor();
    const y = () => heading.evaluate(el => el.getBoundingClientRect().top);
    const original = await y();
    await page.reload();
    await heading.waitFor();
    // Simulate a block above the section gaining height after the old 1.2s cutoff.
    await page.waitForTimeout(1500);
    await page.locator('#prose .md-content').evaluate(el => el.style.paddingTop = '380px');
    await page.waitForFunction(({id, top}) => Math.abs(document.getElementById(id).getBoundingClientRect().top - top) < 5,
      {id: await heading.getAttribute('id'), top: original}, {timeout: 3000});
    await page.locator('.reading-surface').evaluate(el => new Promise(resolve => {
      el.addEventListener('scroll', () => resolve(), {once: true});
      el.scrollBy({top: 500, behavior: 'instant'});
    }));
    await page.locator('#prose .md-content').evaluate(el => el.style.paddingTop = '450px');
    await page.evaluate(() => new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(() => resolve()))));
    assert.ok(await y() < original - 350);
    await page.close();
  });
  for (const width of [1280, 390]) {
    await t.test('close, reopen, update and reset at width ' + width, async () => {
      const context = await browser.newContext({viewport: {width, height: 800}, reducedMotion: 'reduce'});
      const errors = [];
      async function open(path) {
        const page = await context.newPage();
        page.on('pageerror', error => errors.push(error.message));
        await page.goto(url + path);
        await page.locator('#prose .md-content').waitFor({timeout: 6000});
        return page;
      }
      const scroll = (page, top) => page.evaluate(y => {
        const surface = document.querySelector('.reading-surface');
        const target = getComputedStyle(surface).overflowY === 'auto' ? surface : window;
        target.scrollTo({top: y, behavior: 'instant'});
      }, top);
      const position = page => page.evaluate(() => document.querySelector('.reading-surface').scrollTop + scrollY);
      const check = async (page, top) => {
        // Check the settled position, after the header and browser scroll anchoring have run.
        await page.waitForFunction(y => Math.abs(document.querySelector('.reading-surface').scrollTop + scrollY - y) < 5, top, {timeout: 3500});
        await page.evaluate(() => new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(() => resolve()))));
        assert.ok(Math.abs(await position(page) - top) < 5);
      };
      let page = await open(note);
      await scroll(page, 3200);
      await page.getByRole('button', {name: '返回顶部'}).waitFor();
      const first = await position(page);
      assert.ok(first > 2000);
      await page.close({runBeforeUnload: true});
      page = await open(article);
      assert.equal(await position(page), 0);
      await scroll(page, 1500);
      await page.getByRole('button', {name: '返回顶部'}).waitFor();
      const other = await position(page);
      await page.reload();
      await page.locator('#prose').waitFor();
      await check(page, other);
      await page.close();
      page = await open(note);
      await check(page, first);
      await scroll(page, 4800);
      await page.reload();
      await page.locator('#prose').waitFor();
      await check(page, 4800);
      await page.getByRole('button', {name: '返回顶部'}).click();
      await check(page, 0);
      await page.reload();
      await page.locator('#prose').waitFor();
      assert.equal(await position(page), 0);
      assert.deepEqual(errors, []);
      await context.close();
    });
  }
});
