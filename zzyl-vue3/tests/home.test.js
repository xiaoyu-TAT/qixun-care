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
  configFile: false, envFile: false,
  resolve: { alias: { '@': src } },
  plugins: [vue(), {
    name: 'home-test',
    load(id) {
      if (id === src + '/store/modules/user.js') return 'export default () => window.user'
      if (id === src + '/store/modules/settings.js') return 'export default () => ({ isDark: false })'
      if (id === src + '/utils/request.js') return 'export default config => window.request(config)'
    }
  }],
  server: { middlewareMode: true, ws: false, watch: null },
  optimizeDeps: { noDiscovery: true }
})
after(() => vite.close())

async function mount(t, file, { permissions = [], request } = {}) {
  const { default: page } = await vite.ssrLoadModule('/src/views/' + file + '.vue')
  globalThis.window = { user: { permissions }, request }
  const { createApp } = createRenderer({ createComment: () => ({}), insert() {}, remove() {} })
  const app = createApp({ ...page, render: () => null })
  app.provide(ssrContextKey, {})
  const vm = app.mount({}).$.setupState
  t.after(() => { app.unmount(); delete globalThis.window })
  await setImmediate()
  return vm
}

test('常用办理优先展示护理工作台、入住、床位、健康评估与报警，保留其余入口', async t => {
  const page = await mount(t, 'index', { permissions: ['*:*:*'] })
  assert.equal(page.canView, true)
  assert.deepEqual(page.visibleLinks.map(link => link.to), [
    '/nursing/arrange', '/enterQuit/checkIn', '/liveIn/floor', '/enterQuit/healthAssessment', '/iot/alertData', '/nursing/plan',
    '/nursing/project', '/nursing/level', '/liveIn/houseSet', '/system/user', '/monitor/server', '/tool/gen'
  ])
})

test('只有报警和用户管理权限时不显示机构统计，只列授权入口', async t => {
  const page = await mount(t, 'index', { permissions: ['nursing:alertData:list', 'system:user:list'] })
  assert.equal(page.canView, false)
  assert.deepEqual(page.visibleLinks.map(link => link.to), ['/iot/alertData', '/system/user'])
})

test('仅楼层权限保留零空床，入住率以全部床位为分母，刷新失败不保留旧数据', async t => {
  let count = 0
  const page = await mount(t, 'dashboard/index', { request: async config => {
    assert.equal(config.url, '/nursing/dashboard')
    if (++count > 1) throw new Error('模拟加载失败')
    return { data: { today: '2026-01-02', floors: [
      { rooms: 1, beds: 4, occupied: 3, available: 0 }
    ] } }
  } })
  assert.equal(count, 1)
  assert.deepEqual(page.metrics.map(item => item.value), [0])
  assert.equal(page.rate(page.capacity), '75%')
  assert.deepEqual(page.slices.map(item => item.value), [3, 0, 1])
  await page.refresh()
  assert.equal(page.failed, true)
  assert.equal(page.data, null)
  assert.equal(page.loading, false)
})

test('按服务端日期补齐跨年办理量，切换 7 天与 30 天不重复请求', async t => {
  let count = 0
  const page = await mount(t, 'dashboard/index', { request: async () => {
    count++
    return { data: {
      today: '2026-01-02', levels: [{ total: 2 }, { total: 1 }], projects: 0,
      admissions: [{ day: '2025-12-24', total: 3 }, { day: '2026-01-01', total: 2 }]
    } }
  } })
  assert.deepEqual(page.metrics.map(item => item.value), [3, 0])
  assert.deepEqual(page.trend.series[0].data, [0, 0, 0, 0, 0, 2, 0])
  page.days = 30
  assert.equal(page.series.length, 30)
  assert.equal(page.sum(page.series, 'total'), 5)
  assert.equal(count, 1)
})

test('只有护理任务权限时可进入工作台，无权查看机构统计', async t => {
  const page = await mount(t, 'index', { permissions: ['nursing:care:list'] })
  assert.equal(page.canView, false)
  assert.deepEqual(page.visibleLinks.map(link => link.to), ['/nursing/arrange'])
})
