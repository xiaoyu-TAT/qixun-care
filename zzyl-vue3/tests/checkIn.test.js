import test from 'node:test'
import assert from 'node:assert/strict'
import { changeIdCard } from '../src/views/nursing/checkIn/fields.js'

const card = date => '000000' + date + '000X'

test('更正证件后重新推导自动生日，其他字段和原数据保持不变', () => {
  const before = changeIdCard({ name: '模拟住户' }, card('19580102'), false)
  const after = changeIdCard(before, card('19600229'), false)
  assert.equal(before.birthday, '1958-01-02')
  assert.equal(after.birthday, '1960-02-29')
  assert.equal(after.name, before.name)
})

test('不完整、无效或未来的日期不会沿用上一个生日', () => {
  for (const value of ['', '000000', card('19590229'), card('99991231')]) {
    assert.equal(changeIdCard({ birthday: '1958-01-02' }, value, false).birthday, null)
  }
})

test('用户指定的生日优先，清除手工选择后恢复自动回填', () => {
  const manual = { birthday: '1955-12-31' }
  const next = changeIdCard(manual, card('19600229'), true)
  assert.equal(next.birthday, manual.birthday)
  assert.equal(changeIdCard({ ...next, birthday: null }, next.idCardNo, false).birthday, '1960-02-29')
})
