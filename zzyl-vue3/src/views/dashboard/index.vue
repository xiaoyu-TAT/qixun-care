<template>
  <section v-loading="loading" aria-label="机构概览">
    <div class="bar overview">
      <h2>机构概览</h2>
      <span v-if="updated" class="subtle">更新于 {{ updated }}</span>
      <el-button link type="primary" icon="Refresh" @click="refresh">刷新</el-button>
    </div>
    <el-alert v-if="failed" type="warning" title="暂时无法读取统计数据，请刷新重试" :closable="false" />
    <template v-if="data">
      <div class="metrics">
        <article v-for="item in metrics" :key="item.label" class="block metric">
          <div class="bar">
            <span>{{ item.label }}</span>
            <svg-icon :icon-class="item.icon" />
          </div>
          <strong>{{ item.value }}</strong>
        </article>
      </div>
      <div class="chart-row">
        <article v-if="data.admissions" class="block trend">
          <div class="bar">
            <h2>入住办理趋势</h2>
            <el-radio-group v-model="days" size="small">
              <el-radio-button :value="7">近 7 天</el-radio-button>
              <el-radio-button :value="30">近 30 天</el-radio-button>
            </el-radio-group>
          </div>
          <p class="subtle">按办理时间统计，共 {{ sum(series, 'total') }} 笔</p>
          <OverviewChart :option="trend" :description="'近' + days + '天共办理' + sum(series, 'total') + '笔入住'" />
        </article>
        <article v-if="data.floors" class="block">
          <div class="bar"><h2>床位分布</h2><router-link to="/liveIn/floor">查看床位 →</router-link></div>
          <p class="subtle">{{ capacity.rooms }} 间房 · 共 {{ capacity.beds }} 张床</p>
          <div class="ring">
            <div class="donut">
              <OverviewChart :option="occupancy" :description="'床位入住率' + rate(capacity)" />
              <div class="percent"><b>{{ rate(capacity) }}</b><span>入住率</span></div>
            </div>
            <ul>
              <li v-for="(item, i) in slices" :key="item.name">
                <span class="dot" :style="{ background: colors[i] }" />{{ item.name }} <b>{{ item.value }}</b>
              </li>
            </ul>
          </div>
        </article>
      </div>
      <div class="chart-row">
        <article v-if="data.floors" class="block">
          <h2>楼层使用情况</h2>
          <el-table :data="data.floors" empty-text="暂无楼层" max-height="280">
            <el-table-column label="楼层" prop="label" min-width="86" show-overflow-tooltip />
            <el-table-column label="床位" prop="beds" min-width="65" />
            <el-table-column label="可入住" prop="available" min-width="76" />
            <el-table-column label="已入住" prop="occupied" min-width="76" />
            <el-table-column label="入住率" min-width="100">
              <template #default="{ row }">{{ rate(row) }}</template>
            </el-table-column>
          </el-table>
        </article>
        <article v-if="data.levels" class="block">
          <h2>在住护理等级分布</h2>
          <el-empty v-if="!data.levels.length" description="暂无在住记录" :image-size="60" />
          <div v-for="row in data.levels" :key="row.label" class="level">
            <div class="bar"><span>{{ row.label }}</span><span>{{ row.total }} 人</span></div>
            <el-progress :show-text="false" :percentage="100 * row.total / active" :stroke-width="8" />
          </div>
        </article>
      </div>
    </template>
  </section>
</template>

<script setup>
import { computed, onActivated, ref } from 'vue'
import { getDashboard } from '@/api/nursing/dashboard'
import OverviewChart from './OverviewChart.vue'

const data = ref(null)
const days = ref(7)
const loading = ref(false)
const failed = ref(false)
const updated = ref('')
const colors = ['#08756b', '#8dd5bc', '#eeb568']
const sum = (list, key) => (list || []).reduce((total, row) => total + Number(row[key]), 0)
const rate = row => row.beds ? Math.round(100 * row.occupied / row.beds) + '%' : '—'
const active = computed(() => sum(data.value.levels, 'total'))
const capacity = computed(() => {
  const floors = data.value.floors
  return {
    rooms: sum(floors, 'rooms'), beds: sum(floors, 'beds'),
    occupied: sum(floors, 'occupied'), available: sum(floors, 'available')
  }
})
const metrics = computed(() => {
  const stats = data.value
  return [
    { label: '在住老人', icon: 'peoples', value: stats.levels ? active.value : null },
    { label: '可入住床位', icon: 'tree-table', value: stats.floors ? capacity.value.available : null },
    { label: '启用护理项目', icon: 'list', value: stats.projects },
    { label: '启用护理计划', icon: 'date', value: stats.plans },
    { label: '启用护理等级', icon: 'chart', value: stats.nursingLevels }
  ].filter(item => item.value != null)
})
const slices = computed(() => {
  const { beds, occupied, available } = capacity.value
  return [
    { name: '已入住', value: occupied },
    { name: '可入住', value: available },
    { name: '停用空床', value: beds - occupied - available }
  ]
})
const occupancy = computed(() => ({
  tooltip: { trigger: 'item', formatter: '{b} · {c} 张床' },
  color: colors,
  series: [{
    type: 'pie', radius: ['60%', '80%'], label: { show: false }, stillShowZeroSum: false,
    itemStyle: { borderRadius: 4, borderWidth: 2, borderColor: 'transparent' }, data: slices.value
  }]
}))

const series = computed(() => {
  const { today, admissions } = data.value
  const totals = new Map(admissions.map(item => [item.day, item.total]))
  const end = Date.parse(today + 'T00:00:00Z')
  return Array.from({ length: days.value }, (_, i) => {
    const date = new Date(end - (days.value - i - 1) * 86400000).toISOString().slice(0, 10)
    return { day: date.slice(5), total: totals.get(date) || 0 }
  })
})
const trend = computed(() => ({
  tooltip: { trigger: 'axis' },
  grid: { top: 20, left: 10, right: 22, bottom: 12, containLabel: true },
  color: [colors[0]],
  xAxis: {
    type: 'category', boundaryGap: false, data: series.value.map(item => item.day),
    axisTick: { show: false }, axisLine: { show: false }, axisLabel: { color: '#7a898f' }
  },
  yAxis: {
    type: 'value', minInterval: 1, min: 0, axisLabel: { color: '#7a898f' },
    splitLine: { lineStyle: { color: 'rgba(132,151,161,.2)', type: 'dashed' } }
  },
  series: [{
    type: 'line', name: '办理笔数', data: series.value.map(item => item.total),
    symbolSize: 7, lineStyle: { width: 3 }, areaStyle: { color: 'rgba(8,117,107,.11)' }
  }]
}))

async function refresh() {
  if (loading.value) return
  loading.value = true
  failed.value = false
  try {
    data.value = (await getDashboard()).data
    updated.value = new Date().toLocaleTimeString('zh-CN', { hour12: false })
  } catch {
    data.value = null
    failed.value = true
    updated.value = ''
  } finally {
    loading.value = false
  }
}

refresh()
onActivated(refresh)
</script>

<style scoped>
.bar, .ring, li { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
.bar { flex-wrap: wrap; }
.overview { justify-content: flex-start; margin: 20px 0 14px; }
.overview h2 { padding-left: 10px; border-left: 3px solid var(--el-color-primary); }
.overview button { margin-left: auto; }
.subtle { color: var(--el-text-color-secondary); font-size: 13px; }
h2 { font-size: 16px; margin: 0; font-weight: 600; }
.metrics, .chart-row { display: grid; gap: 16px; margin-bottom: 16px; }
.metrics { grid-template-columns: repeat(auto-fit, minmax(min(160px, 100%), 1fr)); }
.block {
  min-width: 0; padding: 20px; border: 1px solid var(--el-border-color-lighter); border-radius: 12px;
  background: var(--el-bg-color); font-size: 14px; box-shadow: 0 3px 12px rgba(16,63,61,.025);
}
.block a { color: var(--el-color-primary); }
.metric { color: var(--el-text-color-regular); }
.metric .svg-icon { font-size: 19px; color: var(--el-color-primary); }
.metric strong { display: block; font-size: 30px; font-variant-numeric: tabular-nums; color: var(--el-text-color-primary); padding-top: 12px; }
.metric:first-child { background: linear-gradient(112deg, #0d564f, #087d70); color: white; border: 0; }
.metric:first-child .svg-icon, .metric:first-child strong { color: white; }
.chart-row { grid-template-columns: minmax(0, 1.5fr) minmax(350px, 1fr); }
.chart-row:empty { display: none; }
.chart-row .block:only-child { grid-column: 1 / -1; }
.ring { justify-content: center; }
.donut { flex: 1; max-width: 270px; min-width: 0; position: relative; }
.percent { position: absolute; inset: 0; pointer-events: none; display: grid; align-content: center; text-align: center; gap: 4px; }
.percent b { font-size: 23px; }
.percent span { color: var(--el-text-color-secondary); font-size: 12px; }
ul { padding: 0; min-width: 112px; }
li { justify-content: start; margin: 16px 0; }
li b { margin-left: auto; }
.dot { width: 10px; height: 10px; border-radius: 50%; }
.level, .el-table { margin-top: 16px; }
.level .bar { margin-bottom: 8px; }
@media (max-width: 1070px) {
  .chart-row { grid-template-columns: minmax(0, 1fr); }
}
@media (max-width: 540px) {
  .metrics { grid-template-columns: 1fr 1fr; }
  .block { padding: 14px; }
  .ring { flex-direction: column; }
  .donut, ul { width: 100%; margin: 0; }
  .metric .svg-icon { display: none; }
}
</style>
