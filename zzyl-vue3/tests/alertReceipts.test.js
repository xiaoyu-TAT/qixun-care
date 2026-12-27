import test from 'node:test'
import assert from 'node:assert/strict'
import { createReceipts } from '../src/composables/alertReceipts.js'

const one = { id: 1, notifyType: 1, alertId: 76 }
const two = { id: 2, notifyType: 4, alertId: 76 }

test('回执失败后重连不重复弹窗，升级提醒单独显示', async () => {
  const shown = [], receipts = []
  let connected = true
  const flush = createReceipts({
    pending: async () => ({ data: receipts.length ? [one, two] : [one] }),
    acknowledge: async ids => {
      receipts.push(ids)
      if (receipts.length === 1) throw new Error('暂时断开')
    },
    display: notices => shown.push(...notices),
    active: () => connected
  })
  await flush()
  await flush()
  connected = false
  await flush()
  assert.deepEqual(shown, [one, two])
  assert.deepEqual(receipts, [[1], [1, 2]])
})

test('接到并发通知时只补查一次，退出页面后不再发送回执', async () => {
  let complete, count = 0, live = true
  const receipts = [], shown = []
  const flush = createReceipts({
    pending: () => {
      count++
      return count === 1 ? new Promise(resolve => { complete = resolve }) : { data: [two] }
    },
    acknowledge: async ids => receipts.push(ids),
    display: notices => shown.push(...notices),
    active: () => live
  })
  const first = flush()
  flush()
  flush()
  complete({ data: [one] })
  await first
  assert.equal(count, 2)
  assert.deepEqual(receipts, [[1], [2]])
  count = 0
  const last = flush()
  live = false
  complete({ data: [{ id: 3 }] })
  await last
  assert.deepEqual(shown, [one, two])
  assert.equal(receipts.length, 2)
})

test('20 条报警和交班提醒逐条展示并回执，列表刷新合并不影响收件', async () => {
  const shown = [], confirmed = []
  const items = Array.from({ length: 20 }, (_, i) => ({ id: i + 1, alertId: i + 100, notifyType: [1, 4, 5, 6, 7][i % 5] }))
  let release
  let requests = 0
  const flush = createReceipts({
    pending: () => ++requests === 1 ? new Promise(resolve => { release = resolve }) : { data: items.slice(1) },
    acknowledge: async ids => confirmed.push(...ids),
    display: notices => shown.push(...notices),
    active: () => true
  })
  const first = flush()
  for (let i = 0; i < 20; i++) flush()
  release({ data: items.slice(0, 1) })
  await first
  assert.equal(requests, 2)
  assert.deepEqual(shown, items)
  assert.deepEqual(confirmed, items.map(item => item.id))
})
