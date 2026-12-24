import { fileURLToPath, URL } from 'node:url'

import tailwindcss from '@tailwindcss/vite'
import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vite'
import { createReleaseHandler } from '../../scripts/admin-release.mjs'
import { importImages, ImportFailure } from '../../scripts/markdown-images.mjs'

export default defineConfig({
  plugins: [vue(), tailwindcss(), {
    name: 'local-markdown-images',
    configureServer(server) {
      server.middlewares.use('/local-release', createReleaseHandler())
      server.middlewares.use('/local-markdown-images', async (req, res) => {
        const token = req.headers.authorization
        if (req.method !== 'POST' || !token?.startsWith('Bearer ') ||
            req.socket.remoteAddress !== '127.0.0.1' ||
            req.headers.origin !== 'http://' + req.headers.host ||
            !/^127\.0\.0\.1:5174$|^localhost:5174$/.test(req.headers.host || '')) {
          res.writeHead(403).end()
          return
        }
        try {
          req.setEncoding('utf8')
          let source = ''
          for await (const chunk of req) {
            source += chunk
            if (source.length > 1000000) throw Error('Markdown too large')
          }
          const folder = req.headers['x-media-folder']
          const result = await importImages(source, token, undefined, typeof folder === 'string' ? folder : 'ARTICLE')
          res.writeHead(200, { 'Content-Type':'text/plain; charset=utf-8', 'Cache-Control':'no-store' }).end(result)
        } catch (error) {
          res.writeHead(422, { 'Content-Type':'application/json' }).end(JSON.stringify({
            detail: error instanceof ImportFailure ? error.message : '',
          }))
        }
      })
    },
  }],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    host: '127.0.0.1',
    port: 5174,
    strictPort: true,
    cors: false,
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true,
      },
    },
  },
  preview: {
    host: '127.0.0.1',
    port: 4174,
    strictPort: true,
    cors: false,
  },
})
