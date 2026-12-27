import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { setImmediate, setTimeout as wait } from 'node:timers/promises'
import { fileURLToPath } from 'node:url'
import { createRenderer, reactive, ssrContextKey } from 'vue'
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
  app.config.globalProperties.useDict = () => ({ nursing_plan_status: [] })
  app.config.globalProperties.$modal = { confirm: async () => true, msgSuccess: text => messages.push(text) }
  const page = app.mount({}).$.setupState
  t.after(() => {
    app.unmount()
    delete globalThis.window
    delete globalThis.document
  })
  return { page, calls, messages }
}

test('列表启用仅提交编号和状态，禁用草稿编辑保留原自由文本', async t => {
  const Plan = (await vite.ssrLoadModule('/src/views/nursing/plan/index.vue')).default
  const row = { id: 12, planName: '合成计划', status: 0, remark: '列表旧备注' }
  const detail = { ...row, projectPlans: [{ executeCycle: '0', executeFrequency: 2, executeTime: '  餐后  ' }] }
  const { page, calls } = mount(t, Plan, 'manage', async ({ url }) => {
    if (url.endsWith('/12')) return { data: detail }
    if (url.endsWith('/all')) return { data: [] }
    return { rows: [row], total: 1 }
  })
  await page.toggleStatus(row)
  assert.deepEqual(calls.find(call => call.method === 'put').data, { id: 12, status: 1 })
  await page.showEditor(12)
  assert.equal(page.form.projectPlans[0].executeTime, '  餐后  ')
  assert.equal(page.form.projectPlans[0].legacyTime, true)
})

test('预览合并连续输入，只发排期字段，清空时间后撤下旧结果', async t => {
  const Preview = (await vite.ssrLoadModule('/src/views/nursing/plan/SchedulePreview.vue')).default
  const item = reactive({ projectId: 12, remark: '不参与预览', executeCycle: 2, executeFrequency: 1, executeTime: '08:00' })
  const { page, calls } = mount(t, Preview, 'manage', async () => ({ data: { next: '2027-02-28 10:00' } }),
    { item, referenceDay: '2027-01-31' })
  item.executeTime = '09:00'
  item.executeTime = '10:00'
  await wait(350)
  assert.equal(calls.length, 1)
  assert.equal(calls[0].url, '/nursing/plan/preview')
  assert.equal(calls[0].headers.repeatSubmit, false)
  assert.deepEqual(calls[0].data, { referenceDay: '2027-01-31', executeCycle: 2, executeFrequency: 1, executeTime: '10:00' })
  assert.equal(page.state.data.next, '2027-02-28 10:00')
  item.executeTime = ''
  assert.deepEqual(page.state, {})
})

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

test('自动排期只供主管查看，失败清空旧结果，再次刷新可恢复', async t => {
  const result = { scannedAt: '2027-01-12 10:00:00', result: { failedStayIds: [45], skipped: [{ projectId: 17 }] } }
  let fail = false
  const { page, calls } = mount(t, Board, 'manage', async ({ url }) => {
    if (url !== '/nursing/care/schedule') return { rows: [], total: 0 }
    if (fail) throw Error('合成错误')
    return { data: result }
  })
  await setImmediate()
  assert.deepEqual(page.automatic, result)
  assert.equal(calls.filter(call => call.method === 'post').length, 0)
  fail = true
  window.tick()
  await setImmediate()
  assert.equal(page.automatic, null)
  assert.equal(page.scheduleFailed, true)
  fail = false
  window.tick()
  await setImmediate()
  assert.deepEqual(page.automatic, result)
  assert.equal(page.scheduleFailed, false)
})

test('当天没有排期时能查看全部日期并保留其他筛选', async t => {
  const { page, calls } = mount(t, Board, 'manage', async () => ({ rows: [], total: 0 }))
  await setImmediate()
  Object.assign(page.filters, { shift: 1, elderName: '甲' })
  await page.search()
  await page.allDays()
  const lists = calls.filter(call => call.url === '/nursing/care/list')
  assert.ok(!lists[2].params.day)
  assert.equal(lists[2].params.shift, 1)
  assert.equal(lists[2].params.elderName, '甲')
  assert.equal(lists[2].params.pageNum, 1)
  await page.changeTab('all')
  assert.match(calls.filter(call => call.url === '/nursing/care/list')[3].params.day, /^\d{4}-\d{2}-\d{2}$/)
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

const task = { id: 74, status: 0, version: 5, assigneeId: 7, mine: true, elderName: '合成长者' }
const dialog = async () => (await vite.ssrLoadModule('/src/views/nursing/arrange/CareDialog.vue')).default

test('按责任和状态显示分工、交班与接班，不向无关人员开放执行入口', async t => {
  const { page } = mount(t, Board, 'execute')
  assert.deepEqual(page.actions(task), ['execute', 'handover'])
  assert.deepEqual(page.actions({ ...task, pendingToId: 8 }), ['execute', 'withdraw'])
  assert.deepEqual(page.actions({ ...task, mine: false, incoming: true }), ['confirm'])
  assert.deepEqual(page.actions({ ...task, mine: false }), [])
  assert.deepEqual(page.actions({ ...task, status: 1 }), [])
  page.openTask({ ...task, mine: false }, 'execute')
  assert.equal(page.selected, null)
})

test('执行异常必填说明，失败保留草稿，连点只写入一次并避免缓存备注', async t => {
  let reject = true
  let saved = 0
  const { page, calls } = mount(t, await dialog(), 'execute', async () => {
    if (reject) throw Error('合成错误')
  }, { row: task, mode: 'execute', onSaved: () => saved++ })
  await page.submit()
  page.form.abnormal = true
  page.form.note = '   '
  await page.submit()
  assert.equal(calls.length, 0)
  assert.match(page.error, /请填写异常情况/)
  page.form.note = ' 合成备注 '
  assert.equal(page.error, '')
  await page.submit()
  assert.equal(page.form.note, ' 合成备注 ')
  assert.equal(saved, 0)
  reject = false
  await Promise.all([page.submit(), page.submit()])
  assert.equal(calls.length, 2)
  assert.equal(saved, 1)
  assert.equal(calls[1].headers.repeatSubmit, false)
  assert.equal(calls[1].url, '/nursing/care/74/execute')
  assert.deepEqual(calls[1].data, { version: 5, abnormal: true, note: '合成备注' })
})

test('分配可保存当前入住班次默认人，选择后只提交人员和版本', async t => {
  const { page, calls } = mount(t, await dialog(), 'manage', async () => ({ data: [{ id: 8 }] }),
    { row: task, mode: 'assign' })
  await setImmediate()
  assert.equal(calls[0].url, '/nursing/care/74/nurses')
  await page.submit()
  assert.equal(calls.length, 1)
  Object.assign(page.form, { userId: 8, saveDuty: true })
  await page.submit()
  assert.equal(calls[1].url, '/nursing/care/74/assign')
  assert.deepEqual(calls[1].data, { version: 5, userId: 8, saveDuty: true })
})

test('交班候选人排除本人且不会更改默认分工', async t => {
  const { page, calls } = mount(t, await dialog(), 'execute', async () => ({ data: [{ id: 7 }, { id: 8 }] }),
    { row: task, mode: 'handover' })
  await setImmediate()
  assert.deepEqual(page.nurses.map(n => n.id), [8])
  Object.assign(page.form, { userId: 8, saveDuty: true })
  await page.submit()
  assert.equal(calls[1].url, '/nursing/care/74/handover')
  assert.deepEqual(calls[1].data, { version: 5, userId: 8 })
})

for (const mode of ['confirm', 'withdraw']) {
  test('交接班 ' + mode + ' 只传任务版本', async t => {
    const row = { ...task, mine: mode === 'withdraw', incoming: mode === 'confirm', pendingToId: 9 }
    const { page, calls } = mount(t, await dialog(), 'execute', undefined, { row, mode })
    await page.submit()
    assert.equal(calls[0].url, '/nursing/care/74/' + mode)
    assert.deepEqual(calls[0].data, { version: 5 })
  })
}

test('详情只读加载分工与交班历史', async t => {
  const { page, calls } = mount(t, await dialog(), 'execute', async () => ({ data: [{ id: 77 }] }),
    { row: task, mode: 'detail' })
  await setImmediate()
  assert.equal(calls[0].url, '/nursing/care/74/history')
  assert.equal(page.history[0].id, 77)
  await page.submit()
  assert.equal(calls.length, 1)
})
