<template>
  <section class="sensor" :class="{ alerting: device.alerting }">
    <header>
      <el-tag size="small" :type="device.locationType ? 'info' : 'success'">{{ scope }}</el-tag>
      <strong>{{ device.deviceName }}</strong>
      <el-tag v-if="device.offlineSample" type="info" size="small">离线样例</el-tag>
      <el-tag v-if="device.alerting" type="danger" size="small">报警未完成</el-tag>
      <span>{{ lastReport }}</span>
    </header>
    <dl v-if="readings.length">
      <div v-for="item in readings" :key="item.serviceId + ':' + item.functionId">
        <dt>{{ readingLabel(item.functionId) }}</dt>
        <dd>
          {{ displayValue({ functionId: item.functionId, value: item.dataValue }) }}
          <small v-if="item.reportTime">上报 <time>{{ item.reportTime }}</time></small>
          <small v-else>上报时间未知</small>
          <small v-if="item.minutes < 0" class="report-note">上报时间超前</small>
          <small v-else-if="item.minutes >= STALE_MINUTES" class="report-note">{{ duration(item.minutes) }}未更新</small>
        </dd>
      </div>
    </dl>
  </section>
</template>

<script setup>
import { computed } from 'vue'
import { readingLabel, displayValue } from '../iot/readings'

// 仅用于巡看时提示读数时效，报警状态仍由服务端提供。
const STALE_MINUTES = 5
const props = defineProps({
  device: { type: Object, required: true },
  now: { type: Number, required: true }
})
const scope = computed(() => ['随身', '楼层', '房间', '床位'][props.device.physicalLocationType + 1])
const readings = computed(() => props.device.deviceDataVos.map(item => {
  const reportTime = formatReportTime(item.alarmTime)
  // 用原始上海时间计算，保留毫秒，避免展示时舍去的小数使提示提前。
  const minutes = reportTime ? Math.floor((props.now - Date.parse(item.alarmTime + '+08:00')) / 60000) : null
  return { ...item, reportTime, minutes }
}))
const lastReport = computed(() => {
  if (!readings.value.length) return '暂无上报'
  const valid = readings.value.filter(item => item.reportTime && item.minutes >= 0)
  if (valid.length) return '最后上报 ' + valid.map(item => item.reportTime).sort().at(-1)
  return readings.value.some(item => item.minutes < 0) ? '上报时间超前' : '上报时间未知'
})

function duration(minutes) {
  const days = Math.floor(minutes / 1440)
  const hours = Math.floor(minutes / 60) % 24
  const rest = minutes % 60
  return [days && `${days} 天`, hours && `${hours} 小时`, rest && `${rest} 分钟`].filter(Boolean).join(' ')
}

function formatReportTime(value) {
  if (typeof value !== 'string' || !/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d{1,3})?$/.test(value)) return ''
  // 接口已是上海时间。仅用 UTC 校验日期是否发生进位，避免浏览器时区改变读数时间。
  const time = value.slice(0, 19)
  const date = new Date(time + 'Z')
  if (Number.isNaN(date.getTime()) || !date.toISOString().startsWith(time)) return ''
  return time.replace('T', ' ')
}
</script>

<style scoped>
.sensor { margin: 8px; padding: 10px; border-radius: 6px; }
.sensor.alerting { background: var(--el-color-danger-light-9); }
.sensor.alerting strong { color: var(--el-color-danger); }
.sensor header { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; font-size: 14px; }
.sensor header strong { font-weight: 500; overflow-wrap: anywhere; }
.sensor header > span:last-child { color: var(--el-text-color-secondary); margin-left: auto; font-size: 12px; }
dl { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 124px), 1fr)); gap: 10px; margin: 12px 0 0; }
dl div { background: var(--el-fill-color-lighter); padding: 12px; border-radius: 8px; }
dt { color: var(--el-text-color-regular); font-size: 13px; }
dd { margin: 6px 0 0; color: var(--el-text-color-primary); font-size: 18px; font-weight: 600; line-height: 1.4; overflow-wrap: anywhere; font-variant-numeric: tabular-nums; }
dd small { display: block; margin-top: 4px; color: var(--el-text-color-regular); font-size: 12px; font-weight: 400; }
.report-note { color: #895000; font-weight: 600; }
html.dark .report-note { color: #f3bf72; }
@media (max-width: 560px) {
  dl { grid-template-columns: repeat(auto-fit, minmax(min(100%, 114px), 1fr)); gap: 6px; }
  dl div { padding: 9px 7px; }
  dd { font-size: 15px; }
}
</style>
