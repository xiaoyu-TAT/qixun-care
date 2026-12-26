import assert from 'node:assert/strict'
import test from 'node:test'
import { useTimePicker, timeHint } from '../src/views/nursing/plan/careSchedule.js'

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
