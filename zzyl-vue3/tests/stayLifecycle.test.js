import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { setImmediate } from 'node:timers/promises'
import { fileURLToPath } from 'node:url'
import { createRenderer, ssrContextKey } from 'vue'
import { createServer } from 'vite'
import vue from '@vitejs/plugin-vue'

const src = fileURLToPath(new URL('../src', import.meta.url))
const vite = await createServer({
  root: fileURLToPath(new URL('..', import.meta.url)), configFile: false, envFile: false,
  resolve: { alias: { '@': src } },
  plugins: [vue(), {
    name: 'stay-test',
    load(id) {
      if (id === src + '/utils/request.js') return 'export default config => window.request(config)'
      if (id === src + '/utils/permission.js') return 'export const checkPermi = ([p]) => window.permissions.includes(p)'
    }
  }],
  server: { middlewareMode: true, ws: false, watch: null }, optimizeDeps: { noDiscovery: true }
})
after(() => vite.close())

async function mount(t, permissions, reply) {
  const { default: component } = await vite.ssrLoadModule('/src/views/nursing/checkIn/StayActions.vue')
  const calls = []
  globalThis.window = {
    permissions: permissions.map(p => 'nursing:checkIn:' + p),
    async request(config) {
      calls.push(config)
      if (config.url.endsWith('/timeline')) return { data: { checkInId: 12, version: 4, stayState: 'ACTIVE', changes: [] } }
      return { data: await reply(config) }
    }
  }
  const { createApp } = createRenderer({ createComment: () => ({}), insert() {}, remove() {} })
  let saved = 0
  const app = createApp({ ...component, render: () => null }, {
    row: { id: 12, elderName: '合成甲' }, onSaved: () => saved++
  })
  app.provide(ssrContextKey, {})
  app.config.globalProperties.$modal = { msgSuccess() {}, msgWarning() {} }
  const vm = app.mount({}).$.setupState
  t.after(() => { app.unmount(); delete globalThis.window })
  await setImmediate()
  return { vm, calls, saved: () => saved }
}

test('详情权限只读，合同上传权限和续签权限必须同时具备', async t => {
  const { vm, calls } = await mount(t, ['query','renew'], () => {})
  assert.deepEqual(vm.actions, [])
  await vm.choose('checkout')
  assert.equal(calls.length, 1)
})

test('退住前核对版本和待办，明确确认后仅提交本次任务版本', async t => {
  let blocked = true
  const { vm, calls, saved } = await mount(t, ['query','checkout'], () => ({
    version: 4, tasks: [{ taskVersion: '32:1' }], orders: [], alerts: blocked ? [{ id: 2 }] : []
  }))
  await vm.choose('checkout')
  vm.confirmed = true
  await vm.submit()
  assert.equal(calls.length, 2)
  blocked = false
  await vm.choose('checkout')
  assert.equal(vm.confirmed, false)
  await vm.submit()
  assert.equal(calls.length, 3)
  vm.confirmed = true
  await vm.submit()
  assert.equal(calls.at(-1).url, '/nursing/checkIn/12/checkout')
  assert.deepEqual(calls.at(-1).data, { version: 4, confirmed: true, taskVersions: ['32:1'] })
  assert.equal(saved(), 1)
})

test('换床旧房价晚到不会覆盖新价，保存冲突后保留选择', async t => {
  let slow
  const { vm, calls, saved } = await mount(t, ['query','move'], config => {
    if (config.url.includes('getRoomAndBed')) return []
    if (config.url.endsWith('/one/2')) return new Promise(resolve => { slow = resolve })
    if (config.url.endsWith('/one/3')) return { id: 3, price: 280 }
    throw new Error('模拟其他员工已占床')
  })
  await vm.choose('move')
  const old = vm.selectBed(['1', '2', '5'])
  await vm.selectBed(['1', '3', '6'])
  slow({ id: 2, price: 120 })
  await old
  await vm.submit()
  assert.deepEqual(calls.at(-1).data, { version: 4, roomId: '3', bedId: '6', bedFee: 280 })
  assert.deepEqual(vm.bed, ['1', '3', '6'])
  assert.equal(vm.saving, false)
  assert.equal(saved(), 0)
})
