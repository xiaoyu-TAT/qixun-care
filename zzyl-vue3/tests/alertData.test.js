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
