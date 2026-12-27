import { fileURLToPath, URL } from 'node:url'
import process from 'node:process'

import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import tailwindcss from '@tailwindcss/vite'
import { VitePWA } from 'vite-plugin-pwa'
import vueDevTools from 'vite-plugin-vue-devtools'

// Backend for the dev server proxy. Proxying keeps the session cookie same-origin (no CORS in dev).
const apiTarget = process.env.API_PROXY_TARGET ?? 'http://localhost:8080'

const root = fileURLToPath(new URL('.', import.meta.url))
const appName = loadEnv('production', root).VITE_APP_NAME

// https://vite.dev/config/
export default defineConfig({
  plugins: [
    vue(),
    tailwindcss(),
    vueDevTools(),
    VitePWA({
      // Our own worker (src/sw.ts), registered in src/pwa/worker.ts.
      strategies: 'injectManifest',
      srcDir: 'src',
      filename: 'sw.ts',
      injectRegister: false,
      injectManifest: { globPatterns: ['**/*.{js,css,html,woff2,svg}'] },
      manifest: {
        id: '/',
        name: appName,
        short_name: appName,
        description: 'Listy życzeń dla rodziny i znajomych. Prezenty zostają niespodzianką.',
        lang: 'pl',
        start_url: '/?source=pwa',
        scope: '/',
        display: 'standalone',
        theme_color: '#FAF8F6',
        background_color: '#FAF8F6',
        icons: [
          { src: '/icons/icon-192.png', sizes: '192x192', type: 'image/png' },
          { src: '/icons/icon-512.png', sizes: '512x512', type: 'image/png' },
          {
            src: '/icons/maskable-512.png',
            sizes: '512x512',
            type: 'image/png',
            purpose: 'maskable',
          },
          {
            src: '/icons/monochrome-512.png',
            sizes: '512x512',
            type: 'image/png',
            purpose: 'monochrome',
          },
        ],
        share_target: {
          action: '/share',
          method: 'GET',
          params: { title: 'title', text: 'text', url: 'url' },
        },
      },
    }),
  ],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    // A phone reaches the dev machine through a Cloudflare tunnel (iOS push needs HTTPS, README). The name changes on
    // every start; the leading dot allows all of them. `vite preview` inherits this and the proxy.
    allowedHosts: ['.trycloudflare.com'],
    proxy: {
      '/api': apiTarget,
      '/oauth2': apiTarget,
      '/login/oauth2': apiTarget,
    },
  },
})
