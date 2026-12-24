<template>
  <section class="sensor" :class="{ alerting: device.alerting }">
    <header>
      <el-tag size="small" :type="device.locationType ? 'info' : 'success'">{{ scope }}</el-tag>
      <strong>{{ device.deviceName }}</strong>
      <el-tag v-if="device.alerting" type="danger" size="small">报警待处理</el-tag>
      <span>{{ lastTime ? '最后上报 ' + parseTime(lastTime) : '暂无上报' }}</span>
    </header>
    <dl v-if="device.deviceDataVos.length">
      <div v-for="item in device.deviceDataVos" :key="item.serviceId + ':' + item.functionId">
        <dt>{{ readingLabel(item.functionId) }}</dt>
        <dd :title="'上报时间 ' + parseTime(item.alarmTime)">{{ displayValue({ functionId: item.functionId, value: item.dataValue }) }}</dd>
      </div>
    </dl>
  </section>
</template>

<script setup>
import { computed } from 'vue'
import { readingLabel, displayValue } from '../iot/readings'

const props = defineProps({ device: { type: Object, required: true } })
const scope = computed(() => ['随身', '楼层', '房间', '床位'][props.device.physicalLocationType + 1])
const lastTime = computed(() => props.device.deviceDataVos.map(v => v.alarmTime).sort().at(-1))
</script>

<style scoped>
.sensor { margin: 8px; padding: 10px; border-radius: 6px; }
.sensor.alerting { background: var(--el-color-danger-light-9); }
.sensor.alerting strong { color: var(--el-color-danger); }
.sensor header { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; font-size: 14px; }
.sensor header strong { font-weight: 500; overflow-wrap: anywhere; }
.sensor header > span:last-child { color: var(--el-text-color-secondary); margin-left: auto; font-size: 12px; }
dl { display: grid; grid-template-columns: repeat(auto-fit, minmax(115px, 1fr)); gap: 10px; margin: 12px 0 0; }
dl div { background: var(--el-fill-color-lighter); padding: 12px; border-radius: 8px; }
dt { color: var(--el-text-color-regular); font-size: 13px; }
dd { margin: 6px 0 0; color: var(--el-text-color-primary); font-size: 18px; font-weight: 600; line-height: 1.4; overflow-wrap: anywhere; font-variant-numeric: tabular-nums; }
@media (max-width: 560px) {
  dl { grid-template-columns: repeat(auto-fit, minmax(84px, 1fr)); gap: 6px; }
  dl div { padding: 9px 7px; }
  dd { font-size: 15px; }
}
</style>
