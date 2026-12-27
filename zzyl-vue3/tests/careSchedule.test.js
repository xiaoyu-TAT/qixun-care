import assert from 'node:assert/strict'
import test from 'node:test'
import { previewLoader, useTimePicker, timeHint } from '../src/views/nursing/plan/careSchedule.js'

test('同一个项目重新输入，旧结果、迟到失败与关窗回包均不覆盖新预览', async () => {
  const pending = []
  let state
  const loader = previewLoader(data => new Promise((resolve, reject) => pending.push({ data, resolve, reject })),
    next => { state = next })
  const first = loader.load({ executeTime: '08:00' })
  const second = loader.load({ executeTime: '09:00' })
  const third = loader.load({ executeTime: '08:00' })
  pending[2].resolve({ data: { next: '2027-01-12 08:00' } })
  await third
  pending[0].resolve({ data: { next: '2027-01-11 08:00' } })
  pending[1].reject(Error('请求失败'))
  await Promise.all([first, second])
  assert.equal(state.data.next, '2027-01-12 08:00')
  const failed = loader.load({})
  assert.equal(state.data, undefined)
  pending[3].reject(Error('请求失败'))
  await failed
  assert.equal(state.failed, true)
  const closed = loader.load({})
  loader.clear()
  pending[4].resolve({ data: { next: '已关闭' } })
  await closed
  assert.deepEqual(state, {})
})

test('每天一次保留时间选择器，添加时点后可以填写完整排期', () => {
  const item = { executeCycle: 0, executeFrequency: 1 }
  assert.equal(useTimePicker(item), true)
  item.executeTime = '08:00:00'
  assert.equal(useTimePicker(item), true)
  item.executeFrequency = 2
  assert.equal(useTimePicker(item), false)
  assert.match(timeHint(item), /08:00、18:00/)
})

test('切换周期与频次不把旧排期强转为单个时刻', () => {
  const item = { executeCycle: 0, executeFrequency: 1, executeTime: '08:00、18:00' }
  assert.equal(useTimePicker(item), false)
  item.executeTime = '历史自由文本'
  assert.equal(useTimePicker(item), false)
  item.executeTime = '08:00:00'
  item.executeCycle = 1
  assert.equal(useTimePicker(item), false)
  assert.match(timeHint(item), /周一/)
  item.executeCycle = 2
  assert.equal(useTimePicker(item), false)
  assert.match(timeHint(item), /15@/)
})
