<template>
  <el-dialog :model-value="true" :title="title" width="min(830px, 95vw)" top="6vh" append-to-body @close="emit('close')">
    <div class="filters">
      <el-date-picker v-model="range" type="datetimerange" value-format="YYYY-MM-DD HH:mm:ss"
        start-placeholder="开始时间" end-placeholder="结束时间" range-separator="至" :shortcuts="shortcuts"
        :default-time="dayBounds" />
      <el-button type="primary" icon="Search" @click="reload">查询</el-button>
      <el-button @click="recent">近 24 小时</el-button>
    </div>
    <div v-loading="loadingChart" class="history">
      <overview-chart v-if="points.length" :option="option" :description="title + '趋势图'" />
      <el-empty v-else :description="series.length ? '该指标为文本或时间，请查看下方明细' : '所选时段内暂无数据'" :image-size="64" />
      <p v-if="total > 1000">图表展示最近 1000 个数据点。可缩短时间范围查看更早的趋势。</p>
    </div>
    <el-table :data="rows" v-loading="loading" max-height="238" empty-text="暂无上报明细">
      <el-table-column label="上报时间" min-width="170">
        <template #default="{ row }">{{ parseTime(row.alarmTime) }}</template>
      </el-table-column>
      <el-table-column label="指标" prop="functionId" min-width="136" show-overflow-tooltip />
      <el-table-column label="数据值" min-width="128" show-overflow-tooltip>
        <template #default="{ row }">{{ displayValue({ ...record, value: row.dataValue }) }}</template>
      </el-table-column>
    </el-table>
    <pagination v-show="total > 0" v-model:page="query.pageNum" v-model:limit="query.pageSize" :total="total" :auto-scroll="false" @pagination="refresh" />
  </el-dialog>
</template>

<script setup>
import { computed, ref } from 'vue'
import { parseTime } from '@/utils/ruoyi'
import { getSeries, listDeviceData } from '@/api/nursing/deviceData'
import OverviewChart from '@/views/dashboard/OverviewChart.vue'
import { displayValue } from '../iot/readings'
import { useMonitorList } from '../iot/useMonitorList'

const props = defineProps({ record: { type: Object, required: true }, initialRange: Array })
const emit = defineEmits(['close'])
const { deviceName, deviceId, bindingVersion, iotId, serviceId, functionId, name, unit } = props.record
const title = deviceName + ' · ' + (name || functionId)
const dayBounds = [new Date(2000, 0, 1, 0, 0, 0), new Date(2000, 0, 1, 23, 59, 59)]
const since = (hours, end = Date.now()) => [new Date(end - hours * 3600000), new Date(end)]
const shortcuts = [1, 24, 168].map(hours => ({
  text: hours === 168 ? '近 7 天' : `近 ${hours} 小时`,
  value: () => since(hours)
}))
// 从旧记录进入时，默认范围包含该条记录。
const at = props.record.alarmTime ? new Date(props.record.alarmTime).getTime() : Date.now()
const end = Date.now() - at > 86400000 ? at : Date.now()
const range = ref(props.initialRange?.length ? [...props.initialRange] : since(24, end).map(d => parseTime(d)))
const series = ref([])
const loadingChart = ref(false)
const { query, rows, total, loading, refresh, search } = useMonitorList(listDeviceData, {
  deviceId, bindingVersion, iotId, serviceId, functionId
})
let version = 0

async function reload() {
  const current = ++version
  query.startTime = range.value?.[0]
  query.endTime = range.value?.[1]
  search()
  loadingChart.value = true
  series.value = []
  try {
    const result = await getSeries({ deviceId, bindingVersion, iotId, serviceId, functionId,
      startTime: query.startTime, endTime: query.endTime })
    if (current === version) series.value = result.data
  } finally {
    if (current === version) loadingChart.value = false
  }
}

function recent() {
  range.value = since(24).map(d => parseTime(d))
  reload()
}

const points = computed(() => series.value.map(item => {
  const value = { true: 1, false: 0 }[item.value] ?? Number(item.value)
  return [new Date(item.eventTime).getTime(), value]
}).filter(([, value]) => Number.isFinite(value)))
const option = computed(() => ({
  color: ['#bb724a'],
  textStyle: { color: '#998575' },
  grid: { top: 34, left: 54, right: 48, bottom: 34 },
  tooltip: { trigger: 'axis', renderMode: 'richText' },
  xAxis: { type: 'time', splitNumber: 5, axisLabel: { hideOverlap: true } },
  yAxis: { type: 'value', name: unit || '', scale: true },
  series: [{ type: 'line', data: points.value, name: name || functionId, showSymbol: points.value.length < 70,
    symbolSize: 6, step: functionId === 'SmokeSensorState' ? 'end' : false, areaStyle: { opacity: 0.07 } }]
}))

reload()
</script>

<style scoped>
.filters { display: flex; align-items: center; flex-wrap: wrap; gap: 10px; }
.filters .el-button { margin-left: 0; }
.history { min-height: 176px; margin: 8px 0; }
.history p { color: var(--el-text-color-secondary); font-size: 13px; }
</style>
