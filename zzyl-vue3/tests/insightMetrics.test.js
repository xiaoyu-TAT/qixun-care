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
    name: 'insight-metrics-test',
    load(id) {
      if (id === src + '/utils/request.js') return 'export default config => window.request(config)'
    }
  }],
  server: { middlewareMode: true, ws: false, watch: null },
  optimizeDeps: { noDiscovery: true }
})
after(() => vite.close())
const { createApp } = createRenderer({ createComment: () => ({}), insert() {}, remove() {} })

async function mount(t, view, request, props = {}) {
  const { default: component } = await vite.ssrLoadModule('/src/views/nursing/insights/' + view + '.vue')
  const calls = []
  globalThis.window = {
    request: async config => {
      calls.push(config)
      return { data: await request(config) }
    }
  }
  const app = createApp({ ...component, render: () => null }, props)
  app.provide(ssrContextKey, {})
  const page = app.mount({}).$.setupState
  t.after(() => {
    app.unmount()
    delete globalThis.window
  })
  await setImmediate()
  return { page, calls }
}

const residents = [{ checkInId: 11, elderName: '甲' }, { checkInId: 12, elderName: '乙' }]
const readings = {
  hasWatch: true, eligibleDays: 7, since: '2027-01-01T00:00:00',
  indicators: [{
    key: 'HeartRate', average: 37, samples: 3, validDays: 3, missingDays: 4,
    days: [null, 0, 50, null, null, 61, null].map((average, i) => ({
      day: '2027-01-0' + (i + 1), samples: average === null ? 0 : 1, average
    }))
  }]
}

test('先列本次入住，未选择前不请求读数，折线断开缺测日并保留零值', async t => {
  const { page, calls } = await mount(t, 'HealthTrends', ({ params }) => params?.checkInId ? readings : residents)
  assert.equal(calls.length, 1)
  assert.equal(calls[0].url, '/nursing/insights/health')
  assert.equal(page.report, null)
  await page.choose(11)
  assert.deepEqual(calls[1].params, { checkInId: 11, days: 7 })
  assert.equal(page.plot.points.length, 3)
  assert.equal(page.plot.lines.length, 1)
  assert.equal(page.plot.points[0].average, 0)
  await page.changeRange(30)
  assert.deepEqual(calls[2].params, { checkInId: 11, days: 30 })
  await page.choose(null)
  assert.equal(page.report, null)
})

test('切换长者清除旧结果，失去授权后不保留旧姓名或读数', async t => {
  const pending = []
  const { page } = await mount(t, 'HealthTrends', ({ params }) => !params?.checkInId ? residents :
    new Promise((resolve, reject) => pending.push({ resolve, reject })))
  const older = page.choose(11)
  const current = page.choose(12)
  pending[1].reject(new Error('拒绝访问'))
  await current
  pending[0].resolve(readings)
  await older
  assert.equal(page.report, null)
  assert.equal(page.residents.length, 0)
  assert.equal(page.selected, null)
  assert.equal(page.failed, true)
  assert.equal(page.loading, false)
  await page.reload()
  assert.equal(page.residents.length, 2)
  assert.equal(page.failed, false)
})

test('无手表、全缺测及只有一个读数时不会补线或计算无效坐标', async t => {
  let data = { ...readings, hasWatch: false }
  const { page } = await mount(t, 'HealthTrends', ({ params }) => params?.checkInId ? data : residents)
  await page.choose(11)
  assert.equal(page.plot.points.length, 0)
  const days = structuredClone(readings.indicators[0].days)
  for (const day of days) Object.assign(day, { average: null, samples: 0 })
  data = { ...readings, indicators: [{ key: 'HeartRate', days }] }
  await page.choose(11)
  assert.equal(page.plot.lines.length, 0)
  Object.assign(days[1], { average: 72, samples: 1 })
  await page.choose(11)
  assert.equal(page.plot.points[0].y, 50)
  assert.equal(page.plot.lines.length, 0)
})

test('加载可选长者时切换周期，仍保留首个授权列表响应', async t => {
  let resolve
  const { page, calls } = await mount(t, 'HealthTrends', () => new Promise(done => { resolve = done }))
  await page.changeRange(30)
  resolve(residents)
  await setImmediate()
  assert.equal(calls.length, 1)
  assert.equal(page.residents.length, 2)
  assert.equal(page.days, 30)
})

function operations(size = 7) {
  const sample = {
    admissions: 1, dueTasks: 3, completedTasks: 2, abnormalTasks: 1, completionRate: 66.67,
    alerts: 3, responseCount: 1, averageResponseSeconds: 0, visits: 0, completedVisits: 0,
    expiredVisits: 0, cancelledVisits: 0, orders: 4, completedOrders: 1, cancelledOrders: 0,
    inServiceOrders: 1, stoppedOrders: 2,
    orderAmount: '12.30', bills: 1, confirmedBills: 1, billedAmount: '12.30', confirmedAmount: '12.30'
  }
  return {
    asOf: '2027-01-30T13:00:00', beds: { total: 4, occupied: 2, occupancyRate: 50 },
    total: sample, careDays: 1, billDays: 1, completedPerCareDay: 2, billedPerBillDay: '12.30',
    days: Array.from({ length: size }, (_, i) => ({
      ...sample, day: '2027-01-' + String(31 - size + i).padStart(2, '0'),
      completionRate: i === 0 ? null : 66.67
    }))
  }
}

test('切换运营类别不重发请求，区分无样本、零秒和账单的两位小数', async t => {
  const { page, calls } = await mount(t, 'OperationsOverview', ({ params }) => operations(params.days))
  assert.equal(calls[0].url, '/nursing/insights/operations')
  assert.equal(calls[0].method, 'get')
  assert.deepEqual(calls[0].params, { days: 7 })
  assert.equal(page.cards.length, 6)
  assert.equal(page.bars[0].label, '—')
  page.selectCategory('alerts')
  assert.equal(page.bars[0].label, '0 秒')
  assert.match(page.current.rule, /全院/)
  page.selectCategory('orders')
  assert.match(page.current.extra, /服务中 1 笔/)
  assert.match(page.current.extra, /中止 2 笔/)
  assert.match(page.current.rule, /服务中/)
  assert.equal(page.current.fields.filter(([key]) => ['inServiceOrders', 'stoppedOrders'].includes(key)).length, 2)
  page.selectCategory('bills')
  assert.equal(page.bars[0].label, '12.30 元')
  assert.equal(calls.length, 1)
  await page.load(30)
  assert.equal(page.bars.length, 30)
  assert.equal(page.recent[0].day, '2027-01-30')
})

test('运营查询失败和切换周期时立即清空旧统计，过期响应不能复原', async t => {
  const pending = []
  const { page } = await mount(t, 'OperationsOverview', () => new Promise((resolve, reject) => pending.push({ resolve, reject })))
  const newer = page.load(30)
  pending[1].resolve(operations(30))
  pending[0].resolve(operations())
  await newer
  await setImmediate()
  assert.equal(page.bars.length, 30)
  const retry = page.load(7)
  assert.equal(page.report, null)
  pending[2].reject(new Error('合成错误'))
  await retry
  assert.equal(page.failed, true)
  assert.equal(page.report, null)
  assert.equal(page.loading, false)
})

const brief = (source = 'SYSTEM') => ({
  summary: { source, overview: '合成概览', focus: ['done'] },
  snapshot: { counts: { done: 3, waiting: 0 }, sources: [{ id: 15 }], residents, window: {} }
})

test('切换护理记录周期立即收起旧信息，迟到的摘要不能覆盖新结果', async t => {
  const pending = []
  const { page, calls } = await mount(t, 'BriefPanel', () =>
    new Promise((resolve, reject) => pending.push({ resolve, reject })), { records: true, canGenerate: true })
  assert.deepEqual(calls[0].params, { period: 'week' })
  assert.equal(calls[0].method, 'get')
  pending[0].resolve(brief())
  await setImmediate()
  const old = page.generate()
  page.generate()
  assert.equal(calls.length, 2)
  assert.equal(calls[1].method, 'post')
  assert.equal(calls[1].data, 'period=week')
  assert.equal(calls[1].headers['Content-Type'], 'application/x-www-form-urlencoded')
  const current = page.changePeriod('month')
  assert.equal(page.report, null)
  pending[2].resolve(brief())
  pending[1].resolve(brief('AI'))
  await Promise.all([current, old])
  assert.equal(page.report.summary.source, 'SYSTEM')
  assert.equal(page.generating, false)
  assert.deepEqual(calls[2].params, { period: 'month' })
})

test('只读岗位与空数据不请求生成，长者范围失效后不残留姓名或旧任务', async t => {
  const { page, calls } = await mount(t, 'BriefPanel', ({ params }) => {
    if (params.checkInId) throw new Error('模拟退住')
    return brief()
  })
  await page.generate()
  assert.equal(calls.length, 1)
  await page.choose(12)
  assert.deepEqual(calls[1].params, { period: 'shift', checkInId: 12 })
  assert.equal(page.report, null)
  assert.equal(page.selected, null)
  assert.equal(page.failed, true)
  assert.deepEqual(page.residents, [])
  assert.equal(page.loading, false)
})
test('无任务时不调用模型', async t => {
  const { page, calls } = await mount(t, 'BriefPanel', () => {
    const empty = brief()
    empty.snapshot.counts.done = 0
    empty.snapshot.sources = []
    return empty
  }, { canGenerate: true })
  await page.generate()
  assert.equal(calls.length, 1)
})
