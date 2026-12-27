import test from 'node:test'
import assert from 'node:assert/strict'
import { useArchive, trendDays, orderStatus, billStatus, dutyStatus } from '../src/views/nursing/archive/useArchive.js'

const first = { checkInId: '111', elderName: '合成甲', bedNumber: '甲床', status: 0 }
const other = { ...first, checkInId: '112', bedNumber: '乙床' }
const old = { ...first, checkInId: '101', bedNumber: '旧床', status: 1 }

function fixture(allowed = () => true) {
  const calls = []
  const send = (...args) => new Promise((resolve, reject) => calls.push({ args, resolve, reject }))
  return { page: useArchive({ search: send, load: send }, allowed), calls }
}

test('同名及历次入住均按入住编号选择，切换前只请求目录，翻页不带入编辑中的姓名', async () => {
  const { page, calls } = fixture()
  const search = page.search('  合成甲  ')
  assert.deepEqual(calls[0].args, ['合成甲', { pageNum: 1, pageSize: 6 }])
  calls[0].resolve({ rows: [first, other], total: 2 })
  await search
  assert.equal(page.selected.value, null)
  assert.equal(calls.length, 1)
  const select = page.choose(first)
  assert.equal(calls[1].args[0], '111')
  assert.equal(calls[1].args[1], 'profile')
  calls[1].resolve({ data: { bedNumber: '甲床' } })
  await select
  const history = page.history()
  assert.deepEqual(calls[2].args, ['111', 'stays', { pageNum: 1, pageSize: 6 }])
  calls[2].resolve({ rows: [first, old], total: 2 })
  await history
  const previous = page.choose(old)
  assert.equal(calls[3].args[0], '101')
  assert.equal(page.detail.value, null)
  calls[3].resolve({ data: { bedNumber: '旧床' } })
  await previous
  assert.equal(page.detail.value.bedNumber, '旧床')
})

test('先选甲再选同名乙再选甲，旧成功、旧失败和旧分页都不能改写新档案', async () => {
  const { page, calls } = fixture()
  const a = page.choose(first)
  const b = page.choose(other)
  const back = page.choose(first)
  calls[0].resolve({ data: { bedNumber: '过时' } })
  calls[1].reject(new Error('过时'))
  await Promise.all([a, b])
  assert.equal(page.loading.value, true)
  assert.equal(page.detail.value, null)
  calls[2].resolve({ data: { bedNumber: '甲床' } })
  await back
  const orders = page.open('orders')
  const next = page.choose(other)
  calls[4].resolve({ data: { bedNumber: '乙床' } })
  calls[3].resolve({ rows: [{ id: 5 }], total: 1 })
  await Promise.all([orders, next])
  assert.equal(page.detail.value.bedNumber, '乙床')
  assert.deepEqual(page.rows.value, [])
  assert.equal(page.total.value, 0)
  assert.equal(page.failed.value, false)
})

test('部分权限只加载可读的护理记录，交班与任务各自分页，重新查找及离开时清空所有记录', async () => {
  const { page, calls } = fixture(p => ['nursing:archive:list', 'nursing:checkIn:list', 'nursing:care:list'].includes(p))
  const firstPage = page.choose(first)
  assert.deepEqual(calls[0].args, ['111', 'care', { pageNum: 1, pageSize: 10 }])
  calls[0].resolve({ rows: [], total: 0 })
  await firstPage
  for (const key of ['profile', 'contract', 'changes', 'watch', 'assessments', 'orders', 'alerts', 'personalAlerts']) await page.open(key)
  await page.history()
  assert.equal(calls.length, 1)
  const more = page.refresh(2)
  const transfer = page.open('transfers')
  assert.equal(calls[1].args[2].pageNum, 2)
  assert.deepEqual(calls[2].args, ['111', 'transfers', { pageNum: 1, pageSize: 10 }])
  calls[2].resolve({ rows: [{ id: 2 }], total: 1 })
  calls[1].resolve({ rows: [{ id: 1 }], total: 11 })
  await Promise.all([more, transfer])
  assert.equal(page.rows.value[0].id, 2)
  const before = page.search('合成')
  const after = page.search('无数据')
  assert.equal(page.selected.value, null)
  calls[4].resolve({ rows: [], total: 0 })
  calls[3].resolve({ rows: [first], total: 1 })
  await Promise.all([before, after])
  assert.deepEqual(page.directory.value, [])
  const last = page.choose(first)
  page.clear()
  calls[5].resolve({ rows: [{ id: 9 }], total: 1 })
  await last
  assert.equal(page.selected.value, null)
  assert.deepEqual(page.rows.value, [])
})

test('手表仅加载当前入住，统计时段外、缺测与零值分别展示，未知订单状态不误判为完成', async () => {
  const { page, calls } = fixture()
  const previous = page.choose(old)
  calls[0].resolve({ data: {} })
  await previous
  await page.open('watch')
  assert.equal(calls.length, 1)
  const current = page.choose(first)
  calls[1].resolve({ data: {} })
  await current
  const watch = page.open('watch')
  assert.deepEqual(calls[2].args, ['111', 'watch', { days: 7 }])
  calls[2].reject(new Error('无权访问'))
  await watch
  assert.equal(page.detail.value, null)
  assert.equal(page.failed.value, true)
  const values = trendDays({ since: '2027-01-02T08:00:00', indicators: [{ key: 'HeartRate', days: [
    { day: '2027-01-01', average: null }, { day: '2027-01-02', average: null }, { day: '2027-01-03', average: 0 }
  ] }] })
  assert.deepEqual(values.map(d => d.HeartRate), [0, '缺测', '时段外'])
  assert.equal(orderStatus(1), '已完成')
  assert.equal(orderStatus(99), '请到护理订单核对')
})

test('切换长者后不接受尚未返回的历次入住目录', async () => {
  const { page, calls } = fixture()
  const a = page.choose(first)
  calls[0].resolve({ data: first })
  await a
  const history = page.history()
  const b = page.choose(other)
  calls[2].resolve({ data: other })
  calls[1].resolve({ rows: [first, old], total: 2 })
  await Promise.all([history, b])
  assert.equal(page.selected.value.checkInId, '112')
  assert.deepEqual(page.directory.value, [])
  assert.equal(page.directoryBusy.value, false)
  assert.equal(page.anchor.value, null)
})

test('合同变更按本次入住分页，切换入住时过期变更不会覆盖新档案', async () => {
  const { page, calls } = fixture()
  const select = page.choose(old)
  calls[0].resolve({ data: old })
  await select
  const changes = page.open('changes')
  assert.equal(page.active.value.key, 'contract')
  assert.deepEqual(calls[1].args, ['101', 'changes', { pageNum: 1, pageSize: 10 }])
  calls[1].resolve({ rows: [{ revision: 2, actionType: 'MOVE' }], total: 11 })
  await changes
  const more = page.refresh(2)
  assert.equal(calls[2].args[2].pageNum, 2)
  const current = page.choose(first)
  calls[3].resolve({ data: first })
  calls[2].resolve({ rows: [{ revision: 1, actionType: 'RENEW' }], total: 11 })
  await Promise.all([more, current])
  assert.deepEqual(page.rows.value, [])
  assert.equal(page.detail.value.checkInId, '111')
})

test('仅完成且已成账的订单可显示核对状态', () => {
  assert.equal(orderStatus(3), '服务中')
  assert.equal(orderStatus(4), '已中止')
  for (const status of [0, 1, 2, 3, 4]) assert.equal(billStatus({ status }), '暂无账单')
  assert.equal(billStatus({ status: 4, billId: '8' }), '暂无账单')
  assert.equal(billStatus({ status: 1, billId: '8' }), '待家属核对')
  assert.equal(billStatus({ status: 1, billId: '8', confirmedAt: '2026-04-03 08:10:57' }), '2026-04-03 08:10 已核对')
})

test('报警区分首次接单与当前责任，已完成记录不再提示交接', () => {
  const row = { status: 2, claimedByMe: true, ownedByMe: false, handoverPending: true, awaitingMe: true }
  assert.equal(dutyStatus(row), '其他员工负责 · 待我接班')
  assert.equal(dutyStatus({ ...row, ownedByMe: true, awaitingMe: false }), '本人负责 · 交班中')
  assert.equal(dutyStatus({ ...row, status: 1 }), '')
  assert.equal(dutyStatus({ status: 0 }), '')
})
