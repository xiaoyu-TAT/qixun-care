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
