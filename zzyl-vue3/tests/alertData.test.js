import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { setImmediate } from 'node:timers/promises'
import { fileURLToPath } from 'node:url'
import { createRenderer, nextTick, reactive, ssrContextKey } from 'vue'
import { routeLocationKey, routerKey } from 'vue-router'
import { createServer } from 'vite'
import vue from '@vitejs/plugin-vue'

// 加载实际收件页、分页和 API，只替换网络与通知连接。
const src = fileURLToPath(new URL('../src', import.meta.url))
const vite = await createServer({
  root: fileURLToPath(new URL('..', import.meta.url)),
  configFile: false,
  envFile: false,
  resolve: { alias: { '@': src } },
  plugins: [vue(), {
    name: 'alert-test',
    load(id) {
      if (id === src + '/utils/request.js') return 'export default config => window.request(config)'
      if (id === src + '/composables/useAlertSocket.js') return 'export const alertsConnected = false, voiceEnabled = false'
    }
  }],
  server: { middlewareMode: true, ws: false, watch: null },
  optimizeDeps: { noDiscovery: true }
})
after(() => vite.close())
const { default: AlertData } = await vite.ssrLoadModule('/src/views/nursing/alertData/index.vue')
const { createApp } = createRenderer({ createComment: () => ({}), insert() {}, remove() {} })

function inbox(t, id, { save, load } = {}) {
  const route = reactive({ path: '/iot/alertData', query: { id } })
  const writes = [], messages = [], reads = []
  globalThis.window = new EventTarget()
  window.request = async config => {
    if (config.method === 'put') {
      writes.push([config.url, config.data])
      return save?.()
    }
    reads.push(config.params.id)
    return load ? load(config.params.id) : { rows: [], total: 0 }
  }
  // 挂载 setup 和生命周期，表单校验由用例控制。
  const app = createApp({ ...AlertData, render: () => null })
  app.provide(ssrContextKey, {}).provide(routeLocationKey, route).provide(routerKey, {})
  app.config.globalProperties.$modal = { msgSuccess: text => messages.push(text) }
  const page = app.mount({}).$.setupState
  t.after(() => {
    app.unmount()
    delete globalThis.window
  })
  function edit(id, text) {
    page.show({ id, status: 2, claimedByMe: true }, true)
    page.editor = { validate: async () => true }
    page.form.processingResult = text
  }
  function notify(id) {
    route.query = { id: String(id) }
    return nextTick()
  }
  return { page, edit, notify, writes, messages, reads }
}

test('未处理报警只在确认后接单，不传身份、时间和处理结果，重复点击只发一次', async t => {
  const { page, writes, reads, messages } = inbox(t, '43')
  page.show({ id: 43, status: 0 }, true)
  assert.deepEqual(writes, [])
  const first = page.submit()
  await page.submit()
  await first
  assert.deepEqual(writes, [['/alert-data/claim/43', undefined]])
  assert.deepEqual(reads, ['43', '43'])
  assert.equal(page.selected, null)
  assert.deepEqual(messages, ['已接单'])
})

test('他人接单及已完成报警不能打开处理表单或写入', async t => {
  const { page, writes } = inbox(t, '43')
  for (const status of [2, 1]) {
    page.show({ id: 43, status, claimedByMe: false }, true)
    assert.equal(page.selected, null)
    await page.submit()
  }
  assert.deepEqual(writes, [])
})

test('切换通知使旧接单确认失效，已发出的接单回包不能影响新报警', async t => {
  let finish
  const { page, notify, edit, writes, messages } = inbox(t, '43', {
    save: () => new Promise(resolve => { finish = resolve })
  })
  page.show({ id: 43, status: 0 }, true)
  await notify(42)
  await page.submit()
  assert.deepEqual(writes, [])
  page.show({ id: 42, status: 0, alertRuleId: 0 }, true)
  const pending = page.submit()
  assert.deepEqual(writes, [['/alert-data/claim/42', undefined]])
  await notify(43)
  edit(43, '本人处理')
  finish()
  await pending
  assert.deepEqual(messages, [])
  assert.equal(page.selected.id, 43)
  assert.equal(page.form.processingResult, '本人处理')
})

test('接单冲突后关闭过期确认并重新读取归属', async t => {
  const { page, reads, messages } = inbox(t, '43', { save: () => Promise.reject() })
  page.show({ id: 43, status: 0 }, true)
  await page.submit()
  assert.equal(page.selected, null)
  assert.equal(page.saving, false)
  assert.deepEqual(reads, ['43', '43'])
  assert.deepEqual(messages, [])
})

test('从报警 43 切到 42，旧确认失效，重新处理只能发送新草稿', async t => {
  const { page, edit, notify, writes } = inbox(t, '43')
  edit(43, '旧草稿')
  const oldRow = page.selected
  await notify(42)
  await page.submit()
  assert.deepEqual(writes, [])
  assert.equal(page.selected, null)
  assert.equal(page.form.processingResult, '')
  page.show(oldRow, true)
  assert.equal(page.selected, null)
  edit(42, '新草稿')
  await page.submit()
  assert.deepEqual(writes, [['/alert-data/handleAlertData/42', { processingResult: '新草稿' }]])
  assert.equal(page.selected, null)
})

test('普通列表打开的同一条报警收到通知后仍可继续编辑，详情不能提交', async t => {
  const { page, edit, notify, writes } = inbox(t)
  page.show({ id: 43 }, false)
  await page.submit()
  assert.deepEqual(writes, [])
  edit(43, '保留草稿')
  await notify(43)
  await page.submit()
  assert.deepEqual(writes, [['/alert-data/handleAlertData/43', { processingResult: '保留草稿' }]])
})

test('校验中连续切到 42 再回到 43，旧校验不能提交重开的表单', async t => {
  const { page, edit, notify, writes } = inbox(t, '43')
  edit(43, '旧草稿')
  let finish
  page.editor.validate = () => new Promise(resolve => { finish = resolve })
  const pending = page.submit()
  notify(42)
  await notify(43)
  assert.equal(page.selected, null)
  edit(43, '重新填写')
  finish(true)
  await pending
  assert.deepEqual(writes, [])
  assert.equal(page.form.processingResult, '重新填写')
})

test('逐次切到 42 再回到 43，旧校验结束后只有主动确认才能提交新草稿', async t => {
  const { page, edit, notify, writes, reads } = inbox(t, '43', {
    load: id => ({ rows: [{ id: Number(id), status: 2, claimedByMe: true }], total: 1 })
  })
  edit(43, '旧草稿')
  const oldDialog = page.selected
  let finish
  page.editor.validate = () => new Promise(resolve => { finish = resolve })
  const oldSubmit = page.submit()
  assert.equal(page.saving, true)

  await notify(42)
  assert.equal(page.query.id, '42')
  assert.equal(page.rows[0].id, 42)
  assert.equal(page.selected, null)
  assert.equal(page.saving, false)
  assert.equal(page.form.processingResult, '')

  await notify(43)
  assert.deepEqual(reads, ['43', '42', '43'])
  assert.equal(page.rows[0].id, 43)
  edit(43, '重新填写')
  assert.equal(page.selected.id, 43)
  assert.notEqual(page.selected, oldDialog)

  finish(true)
  await oldSubmit
  assert.deepEqual(writes, [])
  assert.equal(page.form.processingResult, '重新填写')

  await page.submit()
  assert.deepEqual(writes, [['/alert-data/handleAlertData/43', { processingResult: '重新填写' }]])
})

test('连续通知立即清掉旧行，迟到的查询不能恢复旧报警', async t => {
  const pending = new Map()
  const { page, notify } = inbox(t, '43', {
    load: id => new Promise(resolve => pending.set(id, resolve))
  })
  async function respond(id) {
    pending.get(String(id))({ rows: [{ id }], total: 1 })
    await setImmediate()
  }
  await respond(43)
  page.show(page.rows[0], false)
  await notify(42)
  assert.equal(page.selected, null)
  assert.deepEqual(page.rows, [])
  assert.equal(page.total, 0)
  await notify(41)
  await respond(41)
  await respond(42)
  assert.deepEqual(page.rows, [{ id: 41 }])
})

test('旧处理回包不能关闭、解锁或刷新正在提交的新报警，新报警失败保留草稿', async t => {
  const pending = []
  const { page, edit, notify, writes, reads, messages } = inbox(t, '43', {
    save: () => new Promise((resolve, reject) => pending.push({ resolve, reject }))
  })
  edit(43, '切换前已确认')
  const first = page.submit()
  await setImmediate()
  assert.deepEqual(writes, [['/alert-data/handleAlertData/43', { processingResult: '切换前已确认' }]])
  await notify(42)
  edit(42, '新草稿')
  const second = page.submit()
  await setImmediate()
  assert.deepEqual(writes, [
    ['/alert-data/handleAlertData/43', { processingResult: '切换前已确认' }],
    ['/alert-data/handleAlertData/42', { processingResult: '新草稿' }]
  ])
  pending[0].resolve()
  await first
  assert.equal(page.selected.id, 42)
  assert.equal(page.saving, true)
  assert.deepEqual(reads, ['43', '42'])
  assert.deepEqual(messages, [])
  pending[1].reject()
  await second
  assert.equal(page.saving, false)
  assert.equal(page.form.processingResult, '新草稿')
  assert.deepEqual(reads, ['43', '42', '42'])
})

test('首次失败保持错误，重试成功才允许显示空列表，同条件失败保留上次成功时间和记录', async t => {
  let result
  const { page } = inbox(t, undefined, { load: () => result ?? Promise.reject(new Error('内部异常')) })
  await setImmediate()
  assert.equal(page.loadFailed, true)
  assert.equal(page.lastSuccess, null)
  assert.equal(page.loading, false)
  result = { rows: [], total: 0 }
  await page.refresh()
  assert.equal(page.loadFailed, false)
  assert.ok(page.lastSuccess)
  result = { rows: [{ id: 42 }], total: 1 }
  await page.refresh()
  const stamp = page.lastSuccess
  result = undefined
  await page.refresh()
  assert.equal(page.loadFailed, true)
  assert.equal(page.lastSuccess, stamp)
  assert.deepEqual(page.rows, [{ id: 42 }])
  assert.equal(page.total, 1)
  page.query.status = 2
  const pending = page.search()
  assert.deepEqual(page.rows, [])
  assert.equal(page.total, 0)
  assert.equal(page.lastSuccess, null)
  await pending
  assert.equal(page.loadFailed, true)
})

test('同条件在途 20 条刷新只补查一次，返回的每条报警都保留', async t => {
  const pending = []
  const { page, reads } = inbox(t, '43', { load: () => new Promise(resolve => pending.push(resolve)) })
  for (let i = 0; i < 20; i++) window.dispatchEvent(new Event('zzyl:alert-change'))
  assert.deepEqual(reads, ['43'])
  pending.shift()({ rows: [], total: 0 })
  await setImmediate()
  assert.deepEqual(reads, ['43', '43'])
  const rows = Array.from({ length: 20 }, (_, id) => ({ id }))
  pending.shift()({ rows, total: rows.length })
  await setImmediate()
  assert.deepEqual(page.rows, rows)
  assert.equal(page.loading, false)
  assert.equal(reads.length, 2)
})

test('换条件立即请求，过期失败和补查不能覆盖新结果，翻页及日期改变清除旧记录', async t => {
  const pending = []
  const { page, reads, notify } = inbox(t, '43', { load: () => new Promise((resolve, reject) => pending.push({ resolve, reject })) })
  window.dispatchEvent(new Event('zzyl:alert-change'))
  await notify(42)
  assert.deepEqual(reads, ['43', '42'])
  pending[1].resolve({ rows: [{ id: 42 }], total: 1 })
  await setImmediate()
  pending[0].reject()
  await setImmediate()
  assert.deepEqual(page.rows, [{ id: 42 }])
  assert.equal(page.loadFailed, false)
  assert.equal(reads.length, 2)
  page.query.pageNum++
  page.refresh()
  assert.deepEqual(page.rows, [])
  pending[2].resolve({ rows: [{ id: 42 }], total: 1 })
  await setImmediate()
  page.range = ['2026-09-01 00:00:00', '2026-09-02 00:00:00']
  page.refresh()
  assert.equal(page.lastSuccess, null)
  assert.deepEqual(page.rows, [])
  pending[3].resolve({ rows: [], total: 0 })
})

test('交班后只允许当前负责人完成，首次接单人仍可看时间线', async t => {
  const { page, writes } = inbox(t)
  page.show({ id: 43, status: 2, claimedByMe: true, ownedByMe: false }, true)
  assert.equal(page.selected, null)
  page.show({ id: 43, status: 2, claimedByMe: false, ownedByMe: true }, true)
  assert.equal(page.handling, true)
  page.editor = { validate: async () => true }
  page.form.processingResult = '接班后已核实'
  await page.submit()
  assert.deepEqual(writes, [['/alert-data/handleAlertData/43', { processingResult: '接班后已核实' }]])
})

test('我的处理中、待接班和同设备分组可切换，通知定位不带入旧条件', async t => {
  const { page, notify } = inbox(t)
  page.query.deviceName = '测试设备'
  page.query.status = 1
  page.filterDuty('mine')
  assert.equal(page.query.mine, true)
  assert.equal(page.query.status, 2)
  page.filterDuty('awaitingMe')
  assert.equal(page.query.mine, undefined)
  assert.equal(page.query.awaitingMe, true)
  page.series(43)
  assert.equal(page.query.seriesOf, 43)
  assert.equal(page.query.awaitingMe, undefined)
  assert.equal(page.query.status, undefined)
  assert.equal(page.query.deviceName, '')
  await notify(44)
  assert.equal(page.query.id, '44')
  assert.equal(page.query.seriesOf, undefined)
})

const { default: DutyPanel } = await vite.ssrLoadModule('/src/views/nursing/alertData/DutyPanel.vue')

async function panel(t, record, state, write) {
  const writes = [], changes = []
  globalThis.window = new EventTarget()
  window.request = async config => {
    if (config.method !== 'put') return { data: state }
    writes.push([config.url, config.data])
    return write?.()
  }
  const app = createApp({ ...DutyPanel, render: () => null }, {
    record, onChanged: (...args) => changes.push(args)
  })
  app.provide(ssrContextKey, {})
  const page = app.mount({}).$.setupState
  let active = true
  function close() {
    if (active) app.unmount()
    active = false
  }
  t.after(() => {
    close()
    delete globalThis.window
  })
  await setImmediate()
  return { page, writes, changes, close }
}

test('交接草稿在失败后保留，重复点击只发送一次，关闭后的响应不触发成功操作', async t => {
  let complete
  const record = { id: 43, status: 2, dutyVersion: 4 }
  const state = { version: 4, status: 2, ownerValid: true, ownedByMe: true }
  const { page, writes, changes, close } = await panel(t, record, state, () => {
    if (writes.length === 1) return Promise.reject()
    return new Promise(resolve => { complete = resolve })
  })
  assert.equal(page.transfer, 'offer')
  page.targetId = 8
  page.reason = '   '
  await page.submit('offer')
  assert.deepEqual(writes, [])
  page.reason = '合成巡检交接'
  await page.submit('offer')
  assert.equal(page.saving, false)
  assert.equal(page.reason, '合成巡检交接')
  assert.deepEqual(writes, [['/alert-data/duty/43/offer', { version: 4, targetId: 8, reason: '合成巡检交接' }]])
  const saving = page.submit('offer')
  await page.submit('offer')
  assert.equal(writes.length, 2)
  close()
  complete()
  await saving
  assert.deepEqual(changes, [])
})

test('同一报警撤回后又发起交班，旧列表不能确认新版交班', async t => {
  const { page, writes } = await panel(t, { id: 43, status: 2, dutyVersion: 1 },
    { status: 2, version: 3, awaitingMe: true })
  assert.equal(page.stale, true)
  await page.submit('accept')
  assert.deepEqual(writes, [])
})

test('负责人失效后转派请求带原因、接班人和版本，成功事件绑定当前实例', async t => {
  const record = { id: 43, status: 2, dutyVersion: 1 }
  const { page, writes, changes } = await panel(t, record, { version: 1, status: 2, ownerValid: false })
  assert.equal(page.transfer, 'reassign')
  page.targetId = 8
  page.reason = '原负责人已停用'
  await page.submit(page.transfer)
  assert.deepEqual(writes, [['/alert-data/duty/43/reassign', { version: 1, targetId: 8, reason: '原负责人已停用' }]])
  assert.equal(changes[0][0], record)
  assert.equal(changes[0][1], '已转派报警')
})
