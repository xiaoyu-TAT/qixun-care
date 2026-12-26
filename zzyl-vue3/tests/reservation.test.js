import test from 'node:test'
import assert from 'node:assert/strict'
import { setImmediate } from 'node:timers/promises'
import { mount } from './bookingHarness.js'

test('时段容量修改保留版本，提交失败保留输入，重试成功后刷新', async t => {
  const writes = []
  let reads = 0
  const vm = await mount(t, 'reservation', async config => {
    if (config.method === 'put') {
      writes.push(config)
      if (writes.length === 1) throw new Error('版本已更新')
    } else if (config.url.endsWith('/slots')) {
      reads++
      return { data: [{ type: 1, time: '2035-06-01 10:30:00', capacity: 4, booked: 1, revision: 6, enabled: 1 }] }
    } else return { rows: [], total: 0 }
  })
  vm.openSlot(vm.slots[0])
  vm.form.capacity = 2
  await vm.saveSlot()
  assert.equal(vm.form.capacity, 2)
  assert.equal(vm.saving, false)
  assert.equal(vm.open, true)
  await vm.saveSlot()
  assert.equal(vm.open, false)
  assert.equal(reads, 2)
  assert.equal(writes[0].url, '/nursing/reservation/slots')
  assert.deepEqual(writes[0].data, { type: 1, time: '2035-06-01 10:30:00', capacity: 2, revision: 6, enabled: 1 })
})

test('切换到访日期后只显示最近一次查询的时段', async t => {
  let first
  const vm = await mount(t, 'reservation', config => {
    if (!config.url.endsWith('/slots')) return { rows: [], total: 0 }
    if (!first) return new Promise(resolve => { first = resolve })
    return { data: [{ time: '2035-06-02 09:00:00' }] }
  })
  vm.query.date = '2035-06-02'
  await vm.reload()
  first({ data: [{ time: '2035-06-01 08:00:00' }] })
  await setImmediate()
  assert.deepEqual(vm.slots.map(s => s.time), ['2035-06-02 09:00:00'])
})
