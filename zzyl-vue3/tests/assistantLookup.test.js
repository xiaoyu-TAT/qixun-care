import test from 'node:test'
import assert from 'node:assert/strict'
import { useLookup, availableTools } from '../src/views/nursing/assistant/useLookup.js'

test('工具要求聊天、独立权限和原业务权限同时存在', () => {
  const perms = new Set(['nursing:assistant:alerts', 'nursing:assistant:tasks', 'nursing:alertData:list'])
  const visible = () => availableTools(p => perms.has(p)).map(item => item.key)
  assert.deepEqual(visible(), [])
  perms.add('nursing:assistant:chat')
  assert.deepEqual(visible(), ['alerts'])
  perms.add('nursing:care:list')
  perms.add('nursing:care:execute')
  assert.deepEqual(visible(), ['tasks', 'alerts'])
})

test('同名只列候选，明确选择后跨工具复用编号，换人或查无结果不能带回旧对象', async () => {
  const sent = []
  const lookup = useLookup(async (action, data) => {
    sent.push([action, data])
    if (data.keyword === '测试同名') return { data: { candidates: [{ id: 7 }, { id: 9 }] } }
    if (data.keyword === '查无') return { data: {} }
    return { data: { id: Number(data.keyword) } }
  })
  lookup.edit('测试同名')
  await lookup.run('basic')
  assert.equal(lookup.keyword.value, '')
  await lookup.run('health')
  await lookup.run('tasks')
  assert.equal(sent.length, 1)
  await lookup.choose(9)
  await lookup.run('health')
  await lookup.run('contracts')
  assert.deepEqual(sent.slice(-3), [['basic', { keyword: '9' }], ['health', { keyword: '9' }], ['contracts', { keyword: '9' }]])
  lookup.edit('查无')
  await lookup.run('basic')
  await lookup.run('health')
  assert.equal(sent.length, 5)
  lookup.edit('7')
  await lookup.run('health')
  assert.equal(lookup.keyword.value, '7')
  lookup.clear()
  assert.equal(lookup.keyword.value, '')
  assert.equal(lookup.result.value, null)
})

test('仅能明确选择全部，迟到的结果不得覆盖换人后的新查询，失败清空旧数据', async () => {
  let finish
  const lookup = useLookup((key, { keyword }) => {
    if (keyword === '7') return new Promise(resolve => { finish = resolve })
    if (keyword === '9') return Promise.reject(new Error('测试'))
    return Promise.resolve({ data: { items: [{ id: 1 }] } })
  })
  lookup.edit('7')
  const old = lookup.run('alerts')
  lookup.edit('全部')
  await lookup.run('tasks')
  finish({ data: { items: [{ id: 2 }] } })
  await old
  assert.equal(lookup.result.value.data.items[0].id, 1)
  lookup.edit('9')
  await lookup.run('alerts')
  assert.equal(lookup.result.value, null)
  assert.equal(lookup.loading.value, false)
})
