import { fileURLToPath, URL } from 'node:url';
import vue from '@vitejs/plugin-vue';
import { defineConfig } from 'vite';

export default defineConfig({
  plugins: [vue()],
  build: {
    lib: {
      entry: fileURLToPath(new URL('./src/index.ts', import.meta.url)),
      formats: ['es'],
      fileName: 'index',
      cssFileName: 'style',
    },
    sourcemap: true,
    emptyOutDir: true,
    rollupOptions: {
      external: (id: string) =>
        ['vue', 'markdown-it', 'highlight.js', 'katex', 'mermaid'].some(
          (pkg) => id === pkg || id.startsWith(`${pkg}/`),
        ),
    },
  },
});
