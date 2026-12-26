import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createSubmissionGuard } from '../src/utils/submission.js'

test('表单防重在一秒内生效，过期立即释放并允许再次发送', () => {
  let expire
  const repeated = createSubmissionGuard((fn, ms) => {
    assert.equal(ms, 1000)
    expire = fn
  })
  const form = { method: 'post', url: '/nursing/checkIn/apply', data: { name: '合成资料' } }
  assert.equal(repeated(form), false)
  assert.equal(repeated({ ...form, data: { name: '合成资料' } }), true)
  expire()
  assert.equal(repeated(form), false)
  assert.equal(repeated({ ...form, method: 'put' }), false)
  assert.equal(repeated({ ...form, url: '/another' }), false)
  assert.equal(repeated({ ...form, data: { name: '另一份合成资料' } }), false)
})

test('前一次过期不能清除当前提交，超长请求跳过防重', () => {
  const timers = []
  const repeated = createSubmissionGuard(fn => timers.push(fn))
  const first = { url: '/test', data: '甲' }
  const next = { ...first, data: '乙' }
  assert.equal(repeated(first), false)
  assert.equal(repeated(next), false)
  timers[0]()
  assert.equal(repeated(next), true)
  const large = { ...first, data: 'a'.repeat(5 * 1024 * 1024) }
  assert.equal(repeated(large), false)
  assert.equal(repeated(large), false)
})

test('请求层不再把表单和登录信息写入浏览器缓存，也不打印原始异常', () => {
  const source = readFileSync(new URL('../src/utils/request.js', import.meta.url), 'utf8')
  assert.doesNotMatch(source, /cache\.session\.set|sessionStorage\.setItem|console\.(log|warn|error)\(/)
  assert.match(source, /removeItem\('sessionObj'\)/)
  assert.match(source, /repeatSubmit === false/)
})
