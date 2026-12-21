import { copyFile, mkdir } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { join } from 'node:path';
import { build, preview } from 'vite';

const here = fileURLToPath(new URL('.', import.meta.url));
const root = join(here, 'studio');
const publicDir = join(here, '.local', 'preview-public');
const outDir = join(here, '.local', 'visitor-preview');
await mkdir(publicDir, { recursive: true });
for (const name of ['mark.svg', 'hill.png', 'desk.png', 'train.png', 'coast.wav']) {
  await copyFile(join(root, name), join(publicDir, name));
}
await build({
  root, publicDir, mode: 'static-preview',
  configFile: join(here, 'vite.config.ts'),
  build: { outDir, emptyOutDir: true },
  plugins: [{
    name: 'local-preview-title',
    transformIndexHtml: html => html.replace('首页评审', '沿海手记 · 本地预览'),
  }],
});
// Serve only the compiled visitor files. No dev middleware or backend proxy.
const server = await preview({
  root, configFile: false, publicDir: false,
  build: { outDir },
  preview: { host: '127.0.0.1', port: 5197, strictPort: true },
});
server.printUrls();
