import test from 'node:test'
import assert from 'node:assert/strict'
import { abnormalItems, admission, fileError, risks, scores, suggestion, systems } from '../src/views/nursing/healthAssessment/report.js'

test('体检报告仅接受非空 PDF，允许恰好 10 MB', () => {
  const pdf = { name: 'example.PDF', type: 'application/pdf', size: 10 * 1024 * 1024 }
  assert.equal(fileError(pdf), '')
  assert.equal(fileError({ ...pdf, type: '' }), '')
  for (const invalid of [{ size: 0 }, { size: pdf.size + 1 }, { name: 'sample.docx' }, { type: 'image/png' }]) {
    assert.ok(fileError({ ...pdf, ...invalid }))
  }
})

test('入住情况与入住建议独立映射，零值不被当成空值', () => {
  assert.equal(admission[0], '已入住')
  assert.equal(suggestion[0], '建议入住')
  assert.equal(admission[1], '未入住')
  assert.equal(suggestion[1], '不建议入住')
})

test('五档风险和八大系统按配置展示，缺失或无效评分不冒充零分', () => {
  const risk = scores('{"severeDanger":0,"danger":-1,"risk":100.1,"healthy":82.25}', risks)
  assert.deepEqual(risk.map(r => r.value), [82.25, null, null, null, 0])
  const system = scores('{"motionSystem":100,"senseSystem":45}', systems)
  assert.equal(system.length, 8)
  assert.equal(system.find(r => r.label === '运动系统').value, 100)
  assert.equal(system.find(r => r.label === '感官系统').value, 45)
  assert.ok(scores('invalid', systems).every(r => r.value === null))
})

test('区分空异常列表和不能解析的异常列表', () => {
  assert.deepEqual(abnormalItems('[]'), [])
  const items = [{ examinationItem: '示例项目', result: '示例结果' }]
  assert.deepEqual(abnormalItems(JSON.stringify(items)), items)
  for (const invalid of [null, 'bad', '{}', '[null]']) assert.equal(abnormalItems(invalid), null)
})
