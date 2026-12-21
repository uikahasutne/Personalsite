import { copyFile, writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { publishedPosts } from './published-posts.mjs';
import { join, resolve } from 'node:path';
import { build, preview } from 'vite';

const here = fileURLToPath(new URL('.', import.meta.url));
const root = join(here, 'studio');
const pages = process.argv.includes('--pages');
const posts = await publishedPosts();
const outDir = join(here, '.local', pages ? 'published-pages-site' : 'published-visitor-preview');
let injected = false;
await build({
  root, publicDir: false, mode: 'static-preview', envDir: false,
  define: { 'import.meta.env.VITE_PUBLISHED_POSTS': JSON.stringify('yes') },
  configFile: join(here, 'vite.config.ts'),
  build: { outDir, emptyOutDir: true },
  plugins: [{
    name: 'visitor-content',
    enforce: 'pre',
    load(id) {
      if (resolve(id) === join(root, 'posts.ts')) {
        injected = true;
        return 'export const posts = ' + JSON.stringify(posts) + ';';
      }
    },
    buildEnd(error) {
      if (!error && !injected) throw Error('未能替换演示文章，已停止构建。');
    },
    transformIndexHtml: html => html.replace('沿海手记', pages ? '沿海手记' : '沿海手记 · 本地预览'),
  }],
});
for (const name of ['mark.svg', 'hill.png', 'desk.png', 'train.png', 'coast.wav']) {
  await copyFile(join(root, name), join(outDir, name));
}
if (pages) {
  await writeFile(join(outDir, '_headers'), [
    '/*',
    '  X-Content-Type-Options: nosniff',
    '  Referrer-Policy: strict-origin-when-cross-origin',
    '  X-Robots-Tag: noindex',
    '/assets/*',
    '  Cache-Control: public, max-age=31536000, immutable',
    '',
  ].join('\n'));
  console.log('Pages output:', outDir);
} else {
  // Serve only the compiled visitor files. No dev middleware or backend proxy.
  const server = await preview({
    root, configFile: false, publicDir: false,
    build: { outDir },
    preview: { host: '127.0.0.1', port: 5198, strictPort: true },
  });
  server.printUrls();
}
