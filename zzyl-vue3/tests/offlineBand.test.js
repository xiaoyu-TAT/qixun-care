import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { setImmediate } from 'node:timers/promises'
import { fileURLToPath } from 'node:url'
import { createRenderer, ssrContextKey } from 'vue'
import { createServer } from 'vite'
import vue from '@vitejs/plugin-vue'
import { displayValue } from '../src/views/nursing/iot/readings.js'

const src = fileURLToPath(new URL('../src', import.meta.url))
const vite = await createServer({
  root: fileURLToPath(new URL('..', import.meta.url)),
  configFile: false,
  envFile: false,
  resolve: { alias: { '@': src } },
  plugins: [vue(), {
    name: 'offline-band-test',
    load(id) {
      if (id === src + '/utils/request.js') return 'export default config => window.request(config)'
      if (id === src + '/utils/permission.js') return 'export const checkPermi = () => true'
    }
  }],
  server: { middlewareMode: true, ws: false, watch: null },
  optimizeDeps: { noDiscovery: true }
})
after(() => vite.close())
const { default: DeviceDetail } = await vite.ssrLoadModule('/src/views/nursing/device/DeviceDetail.vue')

async function detail(t, device, values) {
  const calls = []
  globalThis.window = {
    request: async ({ url }) => {
      calls.push(url)
      if (url.includes('/queryServiceProperties/')) return { data: values }
      if (url.includes('/queryProduct/')) return { data: [{ service_id: 'watch_services', properties: [
        { property_name: 'HeartRate', description: '手表脉搏', unit: 'bpm' }
      ] }] }
      return { data: { deviceStatus: 'ONLINE' } }
    }
  }
  const { createApp } = createRenderer({ createComment: () => ({}), insert() {}, remove() {} })
  const app = createApp({ ...DeviceDetail, render: () => null }, { device })
  app.provide(ssrContextKey, {})
  const page = app.mount({}).$.setupState
  t.after(() => { app.unmount(); delete globalThis.window })
  await setImmediate()
  return { calls, page }
}

const sample = { id: 12, iotId: 'qx.demo.v1.band0', bindingVersion: 2, productKey: 'qx-demo-band', offlineSample: true }
const pulse = { serviceId: 'watch_services', functionId: 'HeartRate', value: '71', eventTime: '2026-03-02T10:30:00' }

test('离线手表跳过云模型，保留三项本地指标各自的单位、上报时间和历史定位', async t => {
  const { calls, page } = await detail(t, sample, [
    pulse,
    { serviceId: 'watch_services', functionId: 'xueyang', value: '97', eventTime: '2026-03-02T10:29:43' },
    { serviceId: 'watch_services', functionId: 'BodyTemp', value: '36.5', eventTime: '2026-03-02T10:29:00' }
  ])
  await page.load()
  assert.equal(calls.some(url => url.includes('/queryProduct/')), false)
  assert.equal(page.status, 'SAMPLE')
  assert.deepEqual(page.readings.map(row => [row.name, displayValue(row), row.eventTime]), [
    ['心率', '71次/分', pulse.eventTime],
    ['血氧', '97%', '2026-03-02T10:29:43'],
    ['体温', '36.5℃', '2026-03-02T10:29:00']
  ])
  page.showHistory(page.readings[1])
  const { deviceId, bindingVersion, iotId, serviceId, functionId, alarmTime, unit } = page.record
  assert.deepEqual([deviceId, bindingVersion, iotId, serviceId, functionId, alarmTime, unit],
    [12, 2, sample.iotId, 'watch_services', 'xueyang', '2026-03-02T10:29:43', '%'])
})

test('缺失的上报不借用其他指标或服务的数据', async t => {
  const { page } = await detail(t, sample, [{ ...pulse, serviceId: 'sleep_services' }])
  assert.deepEqual(page.readings.map(row => [displayValue(row), row.eventTime]),
    [['—', undefined], ['—', undefined], ['—', undefined]])
})

test('相似编号的正式设备照常使用云端模型和状态', async t => {
  const { page, calls } = await detail(t, { ...sample, iotId: sample.iotId + 'B', offlineSample: false,
    productKey: 'band' }, [pulse])
  assert.equal(calls.includes('/nursing/device/queryProduct/band'), true)
  assert.equal(page.status, 'ONLINE')
  assert.deepEqual(page.readings.map(row => [row.name, displayValue(row)]), [['手表脉搏', '71bpm']])
})
