import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { setImmediate } from 'node:timers/promises'
import { fileURLToPath } from 'node:url'
import { createRenderer, createSSRApp, h, KeepAlive, nextTick, ref, ssrContextKey } from 'vue'
import { renderToString } from 'vue/server-renderer'
import { createServer } from 'vite'
import vue from '@vitejs/plugin-vue'
import createAutoImport from '../vite/plugins/auto-import.js'

const src = fileURLToPath(new URL('../src', import.meta.url))
const vite = await createServer({
  root: fileURLToPath(new URL('..', import.meta.url)),
  configFile: false, envFile: false,
  resolve: { alias: { '@': src } },
  plugins: [vue(), createAutoImport(), {
    name: 'nursing-list-test',
    load(id) {
      if (id === src + '/utils/request.js') return 'export default config => window.request(config)'
      if (id === src + '/utils/permission.js') return 'export const checkPermi = () => false'
      if (id === src + '/utils/attachments.js') return 'export const downloadAttachment = () => {}'
    }
  }],
  server: { middlewareMode: true, ws: false, watch: null },
  optimizeDeps: { noDiscovery: true }
})
after(() => vite.close())

// 挂载实际页面的查询和缓存生命周期，不连接后台。
async function mount(t, file, request) {
  const path = file.endsWith('.vue') ? file : file + '/index.vue'
  const { default: Page } = await vite.ssrLoadModule('/src/views/nursing/' + path)
  const { createApp } = createRenderer({
    createComment: () => ({}), createElement: () => ({}),
    insert() {}, remove() {}, parentNode() {}, nextSibling() {}
  })
  const visible = ref(true)
  const component = { ...Page, render: () => null }
  const app = createApp({ render: () => h(KeepAlive, null, () => visible.value ? h(component) : null) })
  app.provide(ssrContextKey, {})
  app.config.globalProperties.useDict = key => ({ [key]: [] })
  globalThis.window = Object.assign(new EventTarget(), { request })
  const vm = app.mount({}).$.subTree.component.subTree.component.setupState
  t.after(() => { app.unmount(); delete globalThis.window })
  await setImmediate()
  return { vm, visible }
}

for (const [file, method] of [
  ['checkIn', 'load'], ['order', 'refresh'], ['reservation', 'refresh'],
  ['device', 'refresh'], ['deviceData', 'refresh'], ['healthAssessment', 'load'],
  ['project', 'getList'], ['plan', 'getList'], ['level', 'getList'], ['roomType', 'getList']
]) {
  test(file + ' 加载失败清除旧行，保留分页重试，迟到的失败不覆盖成功空态', async t => {
    const calls = []
    let failOld
    const { vm } = await mount(t, file, async config => {
      if (config.url.endsWith('/slots') || config.url.endsWith('/allProduct')) return { data: [] }
      calls.push(config)
      if (calls.length === 1) return { rows: [{ id: 10 }], total: 12 }
      if (calls.length === 2) throw new Error('模拟故障')
      if (calls.length === 3) return new Promise((_, reject) => { failOld = reject })
      return { rows: [], total: 0 }
    })
    assert.equal(vm.rows[0].id, 10)
    const query = vm.query || vm.queryParams
    query.pageNum = 2
    await vm[method]()
    assert.equal(vm.failed, true)
    assert.equal(vm.loading, false)
    assert.deepEqual(vm.rows, [])
    assert.equal(vm.total, 0)
    const old = vm[method]()
    assert.equal(vm.loading, true)
    assert.equal(vm.failed, false)
    assert.deepEqual(calls[2], calls[1])
    await vm[method]()
    failOld(new Error('旧请求失败'))
    await old
    assert.equal(vm.failed, false)
    assert.equal(vm.loading, false)
    assert.deepEqual(vm.rows, [])
  })
}

test('楼层列表失败后可刷新，单层房间失败不阻断另一个楼层', async t => {
  let fail = 'floors'
  const { vm } = await mount(t, 'floor', async config => {
    if (config.url.endsWith('/list')) {
      if (fail === 'floors') throw new Error('模拟楼层加载失败')
      return { data: [{ id: 1 }, { id: 2 }] }
    }
    if (config.url.endsWith('/2') && fail === 'rooms') throw new Error('模拟房间加载失败')
    return { data: config.url.endsWith('/1') ? [{ id: 101 }] : [] }
  })
  assert.equal(vm.floorsFailed, true)
  assert.equal(vm.roomsReady, false)
  fail = 'rooms'
  await vm.loadFloors()
  assert.equal(vm.roomsReady, true)
  vm.active = 2
  await vm.loadRooms()
  assert.equal(vm.floorsFailed, false)
  assert.equal(vm.roomsFailed, true)
  assert.equal(vm.roomsReady, false)
  assert.deepEqual(vm.rooms, [])
  assert.equal(vm.floors.length, 2)
  vm.active = 1
  await vm.loadRooms()
  assert.equal(vm.roomsReady, true)
  assert.equal(vm.rooms[0].id, 101)
  vm.active = 2
  await vm.loadRooms()
  fail = null
  await vm.loadRooms()
  assert.equal(vm.active, 2)
  assert.equal(vm.roomsReady, true)
  assert.deepEqual(vm.rooms, [])
})

test('智能床位加载失败时区分无设备与请求失败，迟到的失败不覆盖新结果', async t => {
  globalThis.document = new EventTarget()
  let calls = 0
  let rejectOld
  const { vm } = await mount(t, 'floor/SmartBeds.vue', async () => {
    if (++calls === 1) throw new Error('模拟失败')
    if (calls === 2) return new Promise((_, reject) => { rejectOld = reject })
    return { data: [] }
  })
  t.after(() => { delete globalThis.document })
  assert.equal(vm.failed, true)
  const old = vm.load(false)
  await vm.load(true)
  rejectOld(new Error('迟到的失败'))
  await old
  assert.equal(vm.failed, false)
  assert.deepEqual(vm.floors, [])
})

test('隐藏入住页后再返回，丢弃旧证件条件的迟到结果，重新加载当前条件', async t => {
  const calls = []
  let finishOld
  const { vm, visible } = await mount(t, 'checkIn', config => {
    calls.push(config.data)
    if (calls.length === 2) return new Promise(resolve => { finishOld = resolve })
    return { rows: [{ id: calls.length }], total: 1 }
  })
  vm.query.idNumber = '合成条件'
  const old = vm.load()
  visible.value = false
  await nextTick()
  assert.equal(vm.query.idNumber, '')
  assert.equal(vm.loading, false)
  assert.deepEqual(vm.rows, [])
  visible.value = true
  await setImmediate()
  assert.equal(calls.length, 3)
  assert.equal(calls[2].idNumber, '')
  finishOld({ rows: [{ id: 2 }], total: 2 })
  await old
  assert.deepEqual(vm.rows, [{ id: 3 }])
  assert.equal(vm.total, 1)
})

test('时段失败不清空预约名单，单独重试时段保留同一天及类型', async t => {
  const dates = []
  let reads = 0
  const { vm } = await mount(t, 'reservation', async config => {
    if (!config.url.endsWith('/slots')) {
      reads++
      return { rows: [{ id: 13 }], total: 1 }
    }
    dates.push(config.params.date)
    if (dates.length === 1) throw new Error('模拟故障')
    return { data: [{ type: 1 }, { type: 0 }] }
  })
  assert.equal(vm.slotFailed, true)
  assert.equal(vm.slotLoading, false)
  assert.equal(vm.rows[0].id, 13)
  vm.query.type = 1
  await vm.loadSlots()
  assert.equal(vm.slotFailed, false)
  assert.equal(reads, 1)
  assert.deepEqual(dates, [vm.query.date, vm.query.date])
  assert.deepEqual(vm.visibleSlots, [{ type: 1 }])
})

test('空态仅在查询成功时显示，失败时提供重试，加载时不显示两者', async () => {
  const { default: ListEmpty } = await vite.ssrLoadModule('/src/views/nursing/ListEmpty.vue')
  const render = props => {
    const app = createSSRApp(ListEmpty, { ...props, description: '暂无符合条件的记录' })
    app.component('ElButton', (_, { slots }) => h('button', slots.default()))
    return renderToString(app)
  }
  const failed = await render({ failed: true })
  assert.match(failed, /加载失败.*重新加载/s)
  assert.doesNotMatch(failed, /暂无/)
  assert.match(await render({}), /暂无符合条件的记录/)
  assert.doesNotMatch(await render({ loading: true, failed: true }), /暂无|加载失败|重新加载/)
})
