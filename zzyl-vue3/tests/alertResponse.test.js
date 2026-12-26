import test from 'node:test'
import assert from 'node:assert/strict'
import { summarize, duration, timeoutRate } from '../src/views/nursing/alertData/response.js'

test('首次响应、接单后处理和办结分别加权，历史完成记录不虚构接单时间', () => {
  const stats = summarize([
    { total: 4, responseCount: 3, responseSeconds: 570, handlingCount: 2, handlingSeconds: 120,
      completedCount: 3, completionSeconds: 911, overdueCount: 1, timedCount: 3 },
    { total: 2, responseCount: 1, responseSeconds: 30, waitingCount: 1, timedCount: 2, overdueCount: 1 }
  ])
  assert.equal(stats.total, 6)
  assert.equal(stats.waitingCount, 1)
  assert.equal(duration(stats.responseSeconds, stats.responseCount), '2分30秒')
  assert.equal(duration(stats.handlingSeconds, stats.handlingCount), '1分')
  assert.equal(duration(stats.completionSeconds, stats.completedCount), '5分4秒')
  assert.equal(timeoutRate(stats), '40%')
})

test('无有效样本和即时响应能够区分，跨日时长不会被时钟截断', () => {
  assert.equal(timeoutRate(summarize([])), '—')
  assert.equal(duration(0, 0), '—')
  assert.equal(duration(0, 1), '0秒')
  assert.equal(duration(90001, 1), '25时1秒')
  assert.equal(timeoutRate({ timedCount: 3, overdueCount: 1 }), '33.3%')
})
