import { copyFile, writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { join } from 'node:path';
import { build, preview } from 'vite';

const here = fileURLToPath(new URL('.', import.meta.url));
const root = join(here, 'studio');
const pages = process.argv.includes('--pages');
const outDir = join(here, '.local', pages ? 'pages-site' : 'visitor-preview');
await build({
  root, publicDir: false, mode: 'static-preview', envDir: false,
  define: { 'import.meta.env.VITE_PUBLIC_PAGES': JSON.stringify(pages ? 'yes' : 'no') },
  configFile: join(here, 'vite.config.ts'),
  build: { outDir, emptyOutDir: true },
  plugins: [{
    name: 'visitor-title',
    transformIndexHtml: html => html.replace('首页评审', pages ? '沿海手记' : '沿海手记 · 本地预览'),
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
    preview: { host: '127.0.0.1', port: 5197, strictPort: true },
  });
  server.printUrls();
}
