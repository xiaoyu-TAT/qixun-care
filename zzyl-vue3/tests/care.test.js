import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { setImmediate } from 'node:timers/promises'
import { fileURLToPath } from 'node:url'
import { createRenderer, ssrContextKey } from 'vue'
import { createServer } from 'vite'
import vue from '@vitejs/plugin-vue'

const src = fileURLToPath(new URL('../src', import.meta.url))
const vite = await createServer({
  root: fileURLToPath(new URL('..', import.meta.url)),
  configFile: false,
  envFile: false,
  resolve: { alias: { '@': src } },
  plugins: [vue(), {
    name: 'care-test',
    load(id) {
      if (id === src + '/utils/request.js') return 'export default config => window.request(config)'
      if (id === src + '/utils/permission.js') return 'export const checkPermi = values => values.some(p => window.perms.includes(p))'
    }
  }],
  server: { middlewareMode: true, ws: false, watch: null },
  optimizeDeps: { noDiscovery: true }
})
after(() => vite.close())
const { default: Board } = await vite.ssrLoadModule('/src/views/nursing/arrange/index.vue')
const { createApp } = createRenderer({ createComment: () => ({}), insert() {}, remove() {} })

function mount(t, component, role, request, props) {
  const calls = [], messages = []
  globalThis.window = new EventTarget()
  window.perms = ['nursing:care:list', 'nursing:care:' + role]
  window.request = async config => {
    calls.push(config)
    return request ? request(config) : { rows: [], total: 0 }
  }
  window.setInterval = fn => { window.tick = fn; return 1 }
  window.clearInterval = () => { window.tick = null }
  globalThis.document = { hidden: false }
  const app = createApp({ ...component, render: () => null }, props)
  app.provide(ssrContextKey, {})
  app.config.globalProperties.$modal = { confirm: async () => true, msgSuccess: text => messages.push(text) }
  const page = app.mount({}).$.setupState
  t.after(() => {
    app.unmount()
    delete globalThis.window
    delete globalThis.document
  })
  return { page, calls, messages }
}

test('跨班待办清除日期，筛选回第一页，护理员不能补排或查看未分配入口', async t => {
  const { page, calls } = mount(t, Board, 'execute', async () => ({ rows: [{ id: 42 }], total: 11 }))
  await setImmediate()
  assert.match(calls[0].params.day, /^\d{4}-\d{2}-\d{2}$/)
  assert.equal(calls[0].url, '/nursing/care/list')
  assert.equal(page.tabs.some(tab => tab.key === 'unassigned'), false)
  await page.generate()
  assert.equal(calls.length, 1)
  await page.changeTab('pending')
  assert.equal(calls[1].params.view, 'pending')
  assert.ok(!calls[1].params.day)
  await page.load(2)
  assert.equal(calls[2].params.pageNum, 2)
  Object.assign(page.filters, { elderName: '甲', shift: 0 })
  await page.search()
  assert.equal(calls[3].params.pageNum, 1)
  assert.equal(calls[3].params.shift, 0)
  assert.equal(calls[3].params.elderName, '甲')
  await page.changeTab('incoming')
  assert.equal(calls[4].params.view, 'incoming')
  assert.ok(!calls[4].params.elderName)
})

test('主管补排防连点并展示未排期项目，刷新保留筛选', async t => {
  const result = { created: 5, closed: 1, failed: 0, invalid: ['计划甲 · 项目乙'] }
  const { page, calls } = mount(t, Board, 'manage', async ({ method }) =>
    method === 'post' ? { data: result } : { rows: [], total: 0 })
  assert.ok(page.tabs.some(tab => tab.key === 'unassigned'))
  await page.changeTab('unassigned')
  await Promise.all([page.generate(), page.generate()])
  const writes = calls.filter(call => call.method === 'post')
  assert.equal(writes.length, 1)
  assert.equal(writes[0].url, '/nursing/care/generate')
  assert.equal(calls.at(-1).params.view, 'unassigned')
  assert.deepEqual(page.summary, result)
})

test('迟到列表、加载失败和后台定时器不会带回旧任务', async t => {
  const delayed = []
  const { page, calls } = mount(t, Board, 'execute', () => new Promise((resolve, reject) => delayed.push({ resolve, reject })))
  const active = page.changeTab('reminders')
  delayed[1].resolve({ rows: [{ id: 2 }], total: 1 })
  delayed[0].resolve({ rows: [{ id: 1 }], total: 1 })
  await active
  await setImmediate()
  assert.equal(page.rows[0].id, 2)
  document.hidden = true
  window.tick()
  assert.equal(calls.length, 2)
  const latest = page.search()
  delayed[2].reject(Error('合成错误'))
  await latest
  assert.equal(page.rows.length, 0)
  assert.equal(page.failed, true)
  assert.equal(page.loading, false)
})
