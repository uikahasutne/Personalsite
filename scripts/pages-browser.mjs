import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';
// Run after pnpm --dir apps/web build:pages. Serve the same files as the public site.
const { chromium } = createRequire(new URL('../packages/markdown/package.json', import.meta.url))('playwright-core');
const { preview } = createRequire(new URL('../apps/web/package.json', import.meta.url))('vite');
const root = fileURLToPath(new URL('../apps/web/.local/', import.meta.url));

export async function pagesBrowser(t) {
  const server = await preview({configFile: false, root, build: {outDir: 'published-pages-site'}, preview: {host: '127.0.0.1', port: 0}});
  t.after(() => server.close());
  const browser = await chromium.launch({channel: 'chrome'});
  t.after(() => browser.close());
  return { browser, url: server.resolvedUrls.local[0] };
}
