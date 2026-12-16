import { fileURLToPath, URL } from 'node:url';
import vue from '@vitejs/plugin-vue';
import { defineConfig } from 'vite';

/**
 * Standalone demo for @blog/markdown. Run from the package directory:
 *   pnpm exec vite --config examples/demo/vite.config.ts
 * The alias lets the demo consume the package source without workspace links.
 */
export default defineConfig({
  root: fileURLToPath(new URL('.', import.meta.url)),
  base: './',
  plugins: [vue()],
  resolve: {
    alias: {
      '@blog/markdown': fileURLToPath(new URL('../../src/index.ts', import.meta.url)),
      '@blog/theme/tokens.css': fileURLToPath(
        new URL('../../../../packages/theme/tokens.css', import.meta.url),
      ),
    },
  },
  server: {
    host: '127.0.0.1',
    port: 4178,
    strictPort: true,
    cors: false,
  },
  preview: {
    host: '127.0.0.1',
    port: 4179,
    strictPort: true,
    cors: false,
  },
  build: {
    manifest: true,
    outDir: 'dist',
    emptyOutDir: true,
  },
});
