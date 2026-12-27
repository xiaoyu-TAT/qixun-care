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

const rotation = async () => (await vite.ssrLoadModule('/src/views/nursing/arrange/RotationDialog.vue')).default
const rotationUrl = '/nursing/care/rotation'
const template = () => ({
  revision: 'v1',
  staff: ['原岗甲', '原岗乙', '替班丙', '替班丁'].map((name, i) => ({ id: i + 1, name })),
  rows: [
    { shiftNo: 0, baseUserId: 1, days: [1, 1, 1, 1, 3, 1, 1] },
    { shiftNo: 2, baseUserId: 2, days: [2, 2, 2, 2, 2, 2, 4] }
  ]
})

test('护理员不能打开轮班，工作台不会预取轮班人员', async t => {
  const { page, calls } = mount(t, Board, 'execute')
  page.openRotation()
  assert.equal(page.rotationOpen, false)
  assert.equal(calls.some(c => c.url === rotationUrl), false)
})

test('主管打开轮班后，暂停后台轮询并保留任务筛选', async t => {
  const { page, calls } = mount(t, Board, 'manage')
  await setImmediate()
  page.filters.day = '2027-01-01'
  await page.search()
  const before = calls.length
  page.openRotation()
  window.tick()
  assert.equal(page.rotationOpen, true)
  assert.equal(page.applied.day, '2027-01-01')
  assert.equal(calls.length, before)
})

test('跨年周从周一开始，按当日原岗或值班人搜索，周模板搜索涵盖七天', async t => {
  const { page, calls } = mount(t, await rotation(), 'manage', () => ({ data: template() }), { initialDay: '2027-01-01' })
  await setImmediate()
  assert.equal(calls[0].url, rotationUrl)
  assert.equal(calls[0].method, 'get')
  assert.deepEqual(page.week, ['2026-12-28', '2026-12-29', '2026-12-30', '2026-12-31', '2027-01-01', '2027-01-02', '2027-01-03'])
  assert.equal(page.dayIndex, 4)
  page.keyword = '替班丙'
  assert.equal(page.filtered.length, 1)
  page.day = page.week[6]
  assert.equal(page.dayIndex, 6)
  assert.equal(page.filtered.length, 0)
  page.keyword = '原岗乙'
  assert.equal(page.filtered[0].days[page.dayIndex], 4)
  page.view = 'week'
  page.keyword = '替班丙'
  page.shift = 0
  assert.equal(page.filtered.length, 1)
  page.shift = 2
  assert.equal(page.filtered.length, 0)
  page.day = '2027-01-04'
  assert.equal(page.dayIndex, 0)
  assert.equal(calls.length, 1)
})

test('编辑副本不污染模板，跨班次同日冲突同时标记两岗，筛选后仍阻止提交', async t => {
  const { page, calls } = mount(t, await rotation(), 'manage', () => ({ data: template() }))
  await setImmediate()
  page.view = 'week'
  page.edit(page.rows[1])
  page.editing.days[4] = 3
  assert.equal(page.rows[1].days[4], 2)
  page.apply()
  page.shift = 0
  assert.equal(page.issues.size, 2)
  assert.match(page.issues.get(1), /周五/)
  await page.save()
  assert.equal(calls.length, 1)
  page.edit(page.rows[0])
  page.editing.days[4] = 2
  page.apply()
  assert.equal(page.issues.size, 0)
})

test('空模板能新增原岗，默认七天本人值班，禁止重复原岗及不完整排班', async t => {
  const { page, calls } = mount(t, await rotation(), 'manage', () => ({ data: { ...template(), rows: [] } }))
  await setImmediate()
  page.edit()
  page.selectBase(3)
  assert.deepEqual(page.editing.days, Array(7).fill(3))
  page.apply()
  page.edit()
  assert.ok(!page.available.some(n => n.id === 3))
  page.selectBase(3)
  page.apply()
  assert.equal(page.rows.length, 1)
  page.rows[0].days.pop()
  assert.equal(page.issues.size, 1)
  await page.save()
  assert.equal(calls.length, 1)
})

test('历史停用人员以编号显示，修正后才能提交；移除最后一岗必须确认清空', async t => {
  const data = template()
  data.rows[0].days[0] = 90
  data.rows[1].baseUserId = 91
  const { page, calls } = mount(t, await rotation(), 'manage', ({ method }) => method === 'get' ? { data } : { code: 200 })
  await setImmediate()
  assert.equal(page.issues.size, 2)
  assert.match(page.name(90), /90/)
  await page.remove(page.rows[1])
  assert.equal(page.issues.size, 1)
  await page.save()
  assert.equal(calls.length, 1)
  await page.remove(page.rows[0])
  const confirmations = []
  page.proxy.$modal.confirm = async message => { confirmations.push(message); throw Error('取消') }
  await page.save()
  assert.match(confirmations[0], /清空/)
  assert.equal(calls.length, 1)
  assert.equal(page.dirty, true)
  page.proxy.$modal.confirm = async () => true
  await page.save()
  assert.deepEqual(calls[1].data, { revision: 'v1', rows: [] })
})

test('保存提交整周和原始版本，失败保留修改，连点仅一次，成功回读最新版本', async t => {
  let data = template()
  let fail = true
  const { page, calls, messages } = mount(t, await rotation(), 'manage', config => {
    if (config.method === 'get') return { data }
    if (fail) throw Error('版本冲突')
    data = { ...data, revision: 'v2', rows: config.data.rows }
    return { code: 200 }
  })
  await setImmediate()
  await page.save()
  assert.equal(calls.length, 1)
  page.edit(page.rows[0])
  page.editing.days[1] = 3
  page.apply()
  await Promise.all([page.save(), page.save()])
  assert.equal(page.rows[0].days[1], 3)
  assert.equal(page.dirty, true)
  assert.equal(page.saving, false)
  assert.equal(messages.length, 0)
  assert.equal(calls.length, 2)
  assert.equal(calls[1].url, rotationUrl)
  assert.equal(calls[1].method, 'put')
  assert.deepEqual(calls[1].data, { revision: 'v1', rows: page.rows })
  fail = false
  await page.save()
  assert.deepEqual(calls.map(c => c.method), ['get', 'put', 'put', 'get'])
  assert.equal(page.dirty, false)
  assert.equal(page.revision, 'v2')
  assert.equal(messages.length, 1)
})

test('编辑原岗返回后保留筛选，取消编辑不改动草稿，同名人员以编号区分', async t => {
  const data = template()
  data.staff[1].name = data.staff[0].name
  const { page } = mount(t, await rotation(), 'manage', () => ({ data }))
  await setImmediate()
  page.view = 'week'
  page.shift = 0
  page.keyword = '原岗甲'
  assert.notEqual(page.name(1), page.name(2))
  page.edit(page.rows[0])
  page.editing.days[1] = 3
  page.cancelEdit()
  assert.equal(page.dirty, false)
  page.edit(page.rows[0])
  page.editing.days[1] = 3
  page.apply()
  assert.equal(page.shift, 0)
  assert.equal(page.keyword, '原岗甲')
  assert.equal(page.filtered.length, 1)
  assert.equal(page.filtered[0].days[1], 3)
})

test('初次读取失败可重试；保存成功但回读失败时，禁止用旧版本再次写入', async t => {
  let reads = 0
  const { page, calls } = mount(t, await rotation(), 'manage', ({ method }) => {
    if (method === 'put') return { code: 200 }
    if (++reads % 2) throw Error('合成读取失败')
    return { data: { ...template(), revision: 'v' + reads } }
  })
  await setImmediate()
  assert.match(page.failure, /读取失败/)
  await page.reload()
  assert.equal(page.failure, '')
  await page.remove(page.rows[0])
  await page.save()
  assert.equal(page.revision, null)
  assert.match(page.failure, /已保存/)
  await page.save()
  await page.reload()
  assert.equal(calls.filter(c => c.method === 'put').length, 1)
  assert.equal(page.revision, 'v4')
  assert.equal(page.loading, false)
})

test('取消关闭和重新加载时保留草稿；提交未完成时不允许关闭、编辑或重复提交', async t => {
  let resolveSave
  let closed = 0
  const { page, calls } = mount(t, await rotation(), 'manage', ({ method }) => method === 'get' ?
    { data: template() } : new Promise(resolve => { resolveSave = resolve }), { onClose: () => closed++ })
  await setImmediate()
  await page.remove(page.rows[0])
  page.proxy.$modal.confirm = async () => { throw Error('取消') }
  await page.reload()
  await page.close()
  assert.equal(calls.length, 1)
  assert.equal(closed, 0)
  assert.equal(page.rows.length, 1)
  page.proxy.$modal.confirm = async () => true
  const pending = page.save()
  await setImmediate()
  assert.equal(page.saving, true)
  await page.close()
  page.edit(page.rows[0])
  await page.remove(page.rows[0])
  await page.save()
  assert.equal(closed, 0)
  assert.equal(page.editing, null)
  assert.equal(page.rows.length, 1)
  assert.equal(calls.length, 2)
  resolveSave({ code: 200 })
  await pending
  await page.close()
  assert.equal(closed, 1)
})

test('上海午夜和跨年周周日按上海日期计算', async () => {
  const { today } = await vite.ssrLoadModule('/src/views/nursing/arrange/task.js')
  const { weekOf } = await vite.ssrLoadModule('/src/views/nursing/arrange/rotation.js')
  const now = Date.now
  try {
    Date.now = () => Date.parse('2026-12-31T15:59:59Z')
    assert.equal(today(), '2026-12-31')
    Date.now = () => Date.parse('2026-12-31T16:00:00Z')
    assert.equal(today(), '2027-01-01')
    assert.deepEqual(weekOf(today()), weekOf('2027-01-03'))
  } finally {
    Date.now = now
  }
})

test('移除原岗时提示仍参与替班的人员只在当班时接单', async t => {
  const data = template()
  data.rows[0].days[6] = 2
  const { page } = mount(t, await rotation(), 'manage', () => ({ data }))
  await setImmediate()
  let message
  page.proxy.$modal.confirm = async text => { message = text }
  await page.remove(page.rows[1])
  assert.match(message, /替班/)
  assert.match(message, /待分配/)
  assert.equal(page.rows.length, 1)
  await page.remove(page.rows[0])
  assert.match(message, /默认分工/)
  assert.doesNotMatch(message, /仍在其他原岗替班/)
})
