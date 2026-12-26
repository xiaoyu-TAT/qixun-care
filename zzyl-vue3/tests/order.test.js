import test from 'node:test'
import assert from 'node:assert/strict'
import { mount } from './bookingHarness.js'

const row = { id: 73, status: 0, canComplete: true, amount: 12.5, projectName: '合成护理' }

test('待服务订单默认跨日期查询，完成失败保留记录，重试只传本单记录并刷新', async t => {
  const requests = []
  let writes = 0
  const vm = await mount(t, 'order', async config => {
    requests.push(config)
    if (config.method === 'get') return { rows: [row], total: 1 }
    if (++writes === 1) throw new Error('提交失败')
  })
  assert.equal(requests[0].params.status, 0)
  assert.equal(requests[0].params.date, undefined)
  vm.edit({ ...row, canComplete: false })
  assert.equal(vm.open, false)
  vm.edit(row)
  await vm.finish()
  assert.equal(writes, 0)
  vm.note = '  已完成合成服务  '
  await vm.finish()
  assert.equal(vm.open, true)
  assert.equal(vm.busy, false)
  assert.equal(vm.note.trim(), '已完成合成服务')
  await Promise.all([vm.finish(), vm.finish()])
  assert.equal(vm.open, false)
  assert.equal(writes, 2)
  assert.equal(requests[1].url, '/nursing/order/73/complete')
  assert.deepEqual(requests[1].data, { note: '已完成合成服务' })
  assert.equal(requests.at(-1).method, 'get')
})

test('只允许取消待服务订单，重复点击只提交一次', async t => {
  const writes = []
  const vm = await mount(t, 'order', config => {
    if (config.method === 'put') writes.push(config.url)
    return { rows: [row], total: 1 }
  })
  await vm.cancel({ ...row, status: 1 })
  await vm.cancel({ ...row, status: 2 })
  assert.equal(writes.length, 0)
  await Promise.all([vm.cancel(row), vm.cancel(row)])
  assert.deepEqual(writes, ['/nursing/order/73/cancel'])
})
