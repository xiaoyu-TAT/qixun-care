import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
import { createSSRApp } from 'vue'
import { renderToString } from 'vue/server-renderer'
import { createServer } from 'vite'
import vue from '@vitejs/plugin-vue'
import { parseTime } from '../src/utils/ruoyi.js'

// 只在进程内加载真实组件，不监听端口或读取本地环境配置。
const vite = await createServer({
  root: fileURLToPath(new URL('..', import.meta.url)),
  configFile: false,
  envFile: false,
  plugins: [vue()],
  server: { middlewareMode: true, ws: false, watch: null },
  optimizeDeps: { noDiscovery: true }
})
after(() => vite.close())
const { default: SensorValues } = await vite.ssrLoadModule('/src/views/nursing/floor/SensorValues.vue')

async function renderSensor(deviceDataVos, alerting = false, now = Date.parse('2026-12-26T00:00:03+08:00'), offlineSample = false) {
  const device = { deviceName: '测试设备', physicalLocationType: 2, alerting, deviceDataVos, offlineSample }
  const app = createSSRApp(SensorValues, { device, now })
  app.config.globalProperties.parseTime = parseTime
  app.component('ElTag', (_, { slots }) => slots.default())
  const html = await renderToString(app)
  // 仅断言用户可读的文字，排除 title 等属性里的时间。
  const text = part => part.replace(/<[^>]+>/g, ' ').trim().replace(/\s+/g, ' ')
  return {
    header: text(html.match(/<header\b.*?<\/header>/s)[0]),
    readings: [...html.matchAll(/<div\b.*?<\/div>/gs)].map(([item]) => text(item))
  }
}

test('同一设备跨日的指标各自显示上海上报时间，设备取最新一项', async () => {
  const { header, readings } = await renderSensor([
    { serviceId: 'a', functionId: 'HeartRate', dataValue: '72', alarmTime: '2026-12-26T00:00:02.1' },
    { serviceId: 'a', functionId: 'BodyTemp', dataValue: '36.5', alarmTime: '2026-12-25T23:59:58.123' }
  ], true)
  assert.match(header, /报警未完成 最后上报 2026-12-26 00:00:02/)
  assert.deepEqual(readings, ['心率 72次/分 上报 2026-12-26 00:00:02', '体温 36.5℃ 上报 2026-12-25 23:59:58'])
})

test('按每个指标的上海时间跨日计时，满五分钟才提示，零值和报警保留', async () => {
  const now = Date.parse('2026-12-25T16:04:00.100Z')
  const { header, readings } = await renderSensor([
    { serviceId: 'a', functionId: 'HeartRate', dataValue: 72, alarmTime: '2026-12-26T00:04:00.10' },
    { serviceId: 'a', functionId: 'BatteryPercentage', dataValue: 0, alarmTime: '2026-12-25T23:59:00.1' },
    { serviceId: 'b', functionId: 'HeartRate', dataValue: 68, alarmTime: '2026-12-25T23:59:00.101' },
    { serviceId: 'a', functionId: 'BodyTemp', dataValue: '36.5', alarmTime: '2026-12-25T22:57:00' }
  ], true, now)
  assert.match(header, /报警未完成 最后上报 2026-12-26 00:04:00/)
  assert.deepEqual(readings, [
    '心率 72次/分 上报 2026-12-26 00:04:00',
    '电量 0% 上报 2026-12-25 23:59:00 5 分钟未更新',
    '心率 68次/分 上报 2026-12-25 23:59:00',
    '体温 36.5℃ 上报 2026-12-25 22:57:00 1 小时 7 分钟未更新'
  ])
})

test('读数不变也会变旧，新上报即恢复，未更新不产生报警或离线判断', async () => {
  const at = Date.parse('2024-02-29T12:00:00.123+08:00')
  const item = { functionId: 'BedExitCount', dataValue: 0, alarmTime: '2024-02-29T12:00:00.123' }
  const before = await renderSensor([item], false, at + 299999)
  assert.deepEqual(before.readings, ['离床次数 0次 上报 2024-02-29 12:00:00'])
  const later = await renderSensor([item], false, at + 12 * 60000)
  assert.deepEqual(later.readings, ['离床次数 0次 上报 2024-02-29 12:00:00 12 分钟未更新'])
  assert.doesNotMatch(later.header, /报警|离线/)
  const recovered = await renderSensor([{ ...item, alarmTime: '2024-02-29T12:12:00' }], false, at + 12 * 60000)
  assert.deepEqual(recovered.readings, ['离床次数 0次 上报 2024-02-29 12:12:00'])
})

test('未来时间明确标出，不能掩盖其他指标或变成负时长', async () => {
  const { header, readings } = await renderSensor([
    { functionId: 'xueyang', dataValue: 96, alarmTime: '2026-12-26T00:00:03.001' },
    { functionId: 'HeartRate', dataValue: 76, alarmTime: '2026-12-25T23:54:00' },
    { functionId: 'RespiratoryRate', dataValue: 15, alarmTime: '2026-12-25T24:00:00' }
  ])
  assert.match(header, /最后上报 2026-12-25 23:54:00/)
  assert.deepEqual(readings, [
    '血氧 96% 上报 2026-12-26 00:00:03 上报时间超前',
    '心率 76次/分 上报 2026-12-25 23:54:00 6 分钟未更新',
    '呼吸率 15次/分 上报时间未知'
  ])
})

test('缺失或非法时间不借用其他读数的时间，也不覆盖设备最新时间', async () => {
  const { header, readings } = await renderSensor([
    { functionId: 'BatteryPercentage', dataValue: 0, alarmTime: '2024-02-29T08:00:00' },
    { functionId: 'xueyang', dataValue: null },
    { functionId: 'HeartRate', dataValue: '66', alarmTime: null },
    { functionId: 'BodyTemp', dataValue: '37', alarmTime: '2026-02-29T23:00:00' },
    { functionId: 'SmokeSensorState', dataValue: '0', alarmTime: 'invalid' },
    { functionId: 'CurrentHumidity', dataValue: null, alarmTime: '2023-03-12T02:30:00' }
  ], false, Date.parse('2024-02-29T08:00:00+08:00'))
  assert.match(header, /最后上报 2024-02-29 08:00:00/)
  assert.deepEqual(readings, [
    '电量 0% 上报 2024-02-29 08:00:00', '血氧 — 上报时间未知', '心率 66次/分 上报时间未知',
    '体温 37℃ 上报时间未知', '烟雾状态 正常 上报时间未知',
    '湿度 — 上报 2023-03-12 02:30:00 354 天 5 小时 30 分钟未更新'
  ])
})

test('只有超前时间时不展示虚假的最后上报，时钟追上后恢复', async () => {
  const item = { functionId: 'BodyTemp', dataValue: '36.4', alarmTime: '2026-12-26T00:00:03.500' }
  const future = await renderSensor([item])
  assert.equal(future.header, '床位 测试设备 上报时间超前')
  const current = await renderSensor([item], false, Date.parse('2026-12-25T16:00:03.500Z'))
  assert.match(current.header, /最后上报 2026-12-26 00:00:03/)
  assert.deepEqual(current.readings, ['体温 36.4℃ 上报 2026-12-26 00:00:03'])
})

test('已有读数但时间未知与暂无上报分开显示', async () => {
  const unknown = await renderSensor([{ functionId: 'HeartRate', dataValue: '70', alarmTime: '' }])
  assert.match(unknown.header, /上报时间未知/)
  assert.deepEqual(unknown.readings, ['心率 70次/分 上报时间未知'])

  const { header, readings } = await renderSensor([])
  assert.match(header, /暂无上报/)
  assert.deepEqual(readings, [])
})

test('离线样例标记与历史报警、读数上报时间可同时显示', async () => {
  const item = { functionId: 'HeartRate', dataValue: '75', alarmTime: '2026-12-25T23:54:00' }
  const { header, readings } = await renderSensor([item], true, undefined, true)
  assert.match(header, /离线样例/)
  assert.match(header, /报警未完成 最后上报 2026-12-25 23:54:00/)
  assert.deepEqual(readings, ['心率 75次/分 上报 2026-12-25 23:54:00 6 分钟未更新'])
})
