import { after } from 'node:test'
import { setImmediate } from 'node:timers/promises'
import { fileURLToPath } from 'node:url'
import { createRenderer, ssrContextKey } from 'vue'
import { createServer } from 'vite'
import vue from '@vitejs/plugin-vue'

const src = fileURLToPath(new URL('../src', import.meta.url))
const vite = await createServer({
  root: fileURLToPath(new URL('..', import.meta.url)),
  configFile: false, envFile: false,
  resolve: { alias: { '@': src } },
  plugins: [vue(), {
    name: 'booking-test',
    load(id) {
      if (id === src + '/utils/request.js') return 'export default config => window.request(config)'
    }
  }],
  server: { middlewareMode: true, ws: false, watch: null },
  optimizeDeps: { noDiscovery: true }
})
after(() => vite.close())

export async function mount(t, file, request) {
  const { default: page } = await vite.ssrLoadModule('/src/views/nursing/' + file + '/index.vue')
  globalThis.window = { request }
  const { createApp } = createRenderer({ createComment: () => ({}), insert() {}, remove() {} })
  const app = createApp({ ...page, render: () => null })
  app.provide(ssrContextKey, {})
  app.config.globalProperties.$modal = { msgSuccess() {}, msgWarning() {}, confirm: async () => true }
  const vm = app.mount({}).$.setupState
  t.after(() => { app.unmount(); delete globalThis.window })
  await setImmediate()
  return vm
}
