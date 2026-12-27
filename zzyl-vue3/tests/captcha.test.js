import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { setImmediate } from 'node:timers/promises'
import { fileURLToPath } from 'node:url'
import { createRenderer, reactive, ssrContextKey } from 'vue'
import { routeLocationKey, routerKey } from 'vue-router'
import { createServer } from 'vite'
import vue from '@vitejs/plugin-vue'
import createAutoImport from '../vite/plugins/auto-import.js'

// 挂载实际登录和注册页面，替换网络请求与用户存储。
const src = fileURLToPath(new URL('../src', import.meta.url))
const vite = await createServer({
  root: fileURLToPath(new URL('..', import.meta.url)),
  configFile: false, envFile: false,
  resolve: { alias: { '@': src } },
  plugins: [vue(), createAutoImport(), {
    name: 'captcha-test',
    load(id) {
      if (id === src + '/utils/request.js') return 'export default config => globalThis.captchaRequest(config)'
      if (id === src + '/store/modules/user.js') return 'export default () => ({ login: () => globalThis.captchaRequest({url: "/login"}) })'
    }
  }],
  server: { middlewareMode: true, ws: false, watch: null },
  optimizeDeps: { noDiscovery: true }
})
after(() => vite.close())
const { createApp } = createRenderer({ createComment: () => ({}), insert() {}, remove() {} })

async function mount(t, view, request) {
  const { default: Page } = await vite.ssrLoadModule('/src/views/' + view + '.vue')
  const app = createApp({ ...Page, render: () => null })
  app.provide(ssrContextKey, {}).provide(routeLocationKey, reactive({ query: {} })).provide(routerKey, {})
  globalThis.captchaRequest = request
  const vm = app.mount({}).$
  t.after(() => { app.unmount(); delete globalThis.captchaRequest })
  await setImmediate()
  return vm
}

for (const view of ['login', 'register']) {
  test(view + ' 打开页面后才启用验证码，提交失败时显示验证码并保留输入', async t => {
    let calls = 0
    const vm = await mount(t, view, async config => {
      if (config.url === '/' + view) throw Object.assign(new Error('需要验证码'), { captchaEnabled: true })
      if (++calls === 1) return { captchaEnabled: false }
      if (calls === 2) throw new Error('获取验证码失败')
      return { captchaEnabled: true, img: 'fresh', uuid: 'fresh' }
    })
    const page = vm.setupState
    assert.equal(page.captchaEnabled, false)
    const form = page[view + 'Form']
    form.username = '合成账号'
    vm.refs = { [view + 'Ref']: { validate: callback => callback(true) } }
    if (view === 'login') page.handleLogin()
    else page.handleRegister()
    await setImmediate()
    assert.equal(page.captchaEnabled, true)
    assert.equal(page.codeUrl, '')
    assert.equal(calls, 2)
    await page.getCode()
    assert.equal(form.uuid, 'fresh')
    assert.equal(form.username, '合成账号')
  })

  test(view + ' 刷新失败只清除旧验证码，重试成功后保留其他输入', async t => {
    let calls = 0
    const { setupState: page } = await mount(t, view, async () => {
      if (++calls === 2) throw new Error('模拟图片生成失败')
      return { img: 'image' + calls, uuid: 'id' + calls }
    })
    const form = page[view + 'Form']
    const fields = { username: '测试账号', password: 'sample' }
    if (view === 'register') fields.confirmPassword = fields.password
    else fields.rememberMe = true
    Object.assign(form, fields, { code: '1234' })
    assert.equal(form.uuid, 'id1')
    await page.getCode()
    assert.equal(page.captchaEnabled, true)
    assert.equal(page.codeUrl, '')
    assert.deepEqual(form, { ...fields, code: '', uuid: '' })
    await page.getCode()
    assert.equal(page.codeUrl, 'data:image/jpeg;base64,image3')
    assert.deepEqual(form, { ...fields, code: '', uuid: 'id3' })
  })

  test(view + ' 迟到的成功和失败都不能覆盖新验证码及用户输入', async t => {
    let resolveOld, rejectOld, calls = 0
    const { setupState: page } = await mount(t, view, async () => {
      if (++calls === 1) return new Promise(resolve => { resolveOld = resolve })
      if (calls === 2) return new Promise((_, reject) => { rejectOld = reject })
      return { captchaEnabled: true, uuid: 'latest', img: 'latest' }
    })
    const old = page.getCode()
    await page.getCode()
    const form = page[view + 'Form']
    form.code = '5678'
    resolveOld({ captchaEnabled: false })
    rejectOld(new Error('模拟旧请求失败'))
    await old
    await setImmediate()
    assert.equal(page.captchaEnabled, true)
    assert.ok(page.codeUrl.endsWith(',latest'))
    assert.equal(form.uuid, 'latest')
    assert.equal(form.code, '5678')
  })
}

test('验证码关闭时注册失败不重新请求图片', async t => {
  const requests = []
  const vm = await mount(t, 'register', async config => {
    requests.push(config.url)
    if (config.url === '/register') throw new Error('模拟注册失败')
    return { captchaEnabled: false }
  })
  assert.equal(vm.setupState.captchaEnabled, false)
  vm.refs = { registerRef: { validate: callback => callback(true) } }
  vm.setupState.handleRegister()
  await setImmediate()
  assert.equal(vm.setupState.loading, false)
  assert.deepEqual(requests, ['/captchaImage', '/register'])
})
