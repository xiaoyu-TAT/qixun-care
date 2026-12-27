<template>
  <FolioHead title="机构概览" scene="pasture">
    <p>{{ today }}</p>
  </FolioHead>
  <slot />
  <section class="overview" aria-label="机构统计">
    <div v-loading="loading" class="stats">
      <el-alert v-if="failed" type="warning" title="统计数据加载失败，请刷新重试。" :closable="false" />
      <div v-else-if="data" class="metrics">
        <dl v-for="item in metrics" :key="item.label" class="metric" :class="{ figure: item.featured }">
          <dt>{{ item.label }}</dt>
          <dd><strong>{{ item.value }}</strong>{{ item.unit }}</dd>
        </dl>
      </div>
    </div>
    <div class="update">
      <el-button text icon="Refresh" :loading="loading" @click="refresh">刷新</el-button>
      <span v-if="updated">{{ updated }} 更新</span>
    </div>
  </section>
  <div v-if="data?.admissions || data?.floors || data?.levels" class="spread">
    <article v-if="data?.admissions" class="trend">
      <div class="bar">
        <h2>入住办理趋势</h2>
        <el-radio-group v-model="days" aria-label="入住统计周期" size="small">
          <el-radio-button :value="7">近 7 天</el-radio-button>
          <el-radio-button :value="30">近 30 天</el-radio-button>
        </el-radio-group>
      </div>
      <p class="volume">共办理 <b>{{ sum(series, 'total') }}</b> 笔入住</p>
      <OverviewChart :option="trend" :description="'近' + days + '天共办理' + sum(series, 'total') + '笔入住'" />
    </article>
    <article v-if="data?.floors" class="capacity">
      <div class="bar"><h2>床位分布</h2><span>{{ capacity.rooms }} 间房 · {{ capacity.beds }} 张床</span></div>
      <div class="rate"><strong>{{ rate(capacity) }}</strong>入住率</div>
      <div class="occupancy" aria-hidden="true">
        <span v-for="item in slices" :key="item.name" :style="{ flexGrow: item.value }"></span>
      </div>
      <ul>
        <li v-for="item in slices" :key="item.name">
          <i />{{ item.name }}<b>{{ item.value }} 张</b>
        </li>
      </ul>
    </article>
    <article v-if="data?.floors" class="floors">
      <div class="bar">
        <h2>楼层使用情况</h2>
        <router-link to="/liveIn/floor">查看床位 <el-icon><TopRight /></el-icon></router-link>
      </div>
      <el-table :data="data.floors" empty-text="暂无楼层" max-height="280">
        <el-table-column label="楼层" prop="label" min-width="50" show-overflow-tooltip />
        <el-table-column label="床位" prop="beds" min-width="46" align="right" />
        <el-table-column label="可入住" prop="available" min-width="54" align="right" />
        <el-table-column label="已入住" prop="occupied" min-width="54" align="right" />
        <el-table-column label="入住率" min-width="54" align="right">
          <template #default="{ row }">{{ rate(row) }}</template>
        </el-table-column>
      </el-table>
    </article>
    <article v-if="data?.levels" class="levels">
      <h2>在住长者护理等级</h2>
      <el-empty v-if="!data.levels.length" description="暂无在住记录" :image-size="60" />
      <div v-for="row in data.levels" :key="row.label" class="level">
        <span>{{ row.label }}</span>
        <el-progress :show-text="false" :percentage="100 * row.total / active" :stroke-width="6" />
        <b>{{ row.total }} 人</b>
      </div>
    </article>
  </div>
</template>

<script setup>
import FolioHead from '@/components/FolioHead/index.vue'
import { computed, onActivated, ref } from 'vue'
import { getDashboard } from '@/api/nursing/dashboard'
import useSettingsStore from '@/store/modules/settings'
import OverviewChart from './OverviewChart.vue'

const data = ref(null)
const days = ref(7)
const loading = ref(false)
const failed = ref(false)
const updated = ref('')
const settings = useSettingsStore()
const today = computed(() => {
  const day = data.value?.today
  const date = day ? new Date(day + 'T00:00:00') : new Date()
  return date.toLocaleDateString('zh-CN', { dateStyle: 'long' }) + '　' + date.toLocaleDateString('zh-CN', { weekday: 'long' })
})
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
    { label: '在住长者', unit: '人', featured: true, value: stats.levels ? active.value : null },
    { label: '可入住床位', unit: '张', featured: true, value: stats.floors ? capacity.value.available : null },
    { label: '启用护理项目', unit: '项', value: stats.projects },
    { label: '启用护理计划', unit: '个', value: stats.plans },
    { label: '启用护理等级', unit: '个', value: stats.nursingLevels }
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
const series = computed(() => {
  const { today, admissions } = data.value
  const totals = new Map(admissions.map(item => [item.day, item.total]))
  const end = Date.parse(today + 'T00:00:00Z')
  return Array.from({ length: days.value }, (_, i) => {
    const date = new Date(end - (days.value - i - 1) * 86400000).toISOString().slice(0, 10)
    return { day: date.slice(5), total: totals.get(date) || 0 }
  })
})
const trend = computed(() => {
  const ink = settings.isDark ? '#eaa880' : '#aa5c3a'
  const label = settings.isDark ? '#c4b9ac' : '#73685e'
  return {
    tooltip: { trigger: 'axis' },
    grid: { top: 26, left: 4, right: 18, bottom: 4, containLabel: true },
    xAxis: {
      type: 'category', boundaryGap: false, data: series.value.map(item => item.day),
      axisTick: { show: false }, axisLine: { show: false },
      axisLabel: { color: label, hideOverlap: true, margin: 16 }
    },
    yAxis: {
      type: 'value', minInterval: 1, min: 0, splitNumber: 4, axisLabel: { color: label, hideOverlap: true, margin: 14 },
      splitLine: { lineStyle: { color: 'rgba(143,122,102,.15)', type: 'dashed' } }
    },
    series: [{
      type: 'line', name: '办理笔数', data: series.value.map(item => item.total),
      smooth: .32, smoothMonotone: 'x', lineStyle: { width: 2.3, color: ink },
      showSymbol: days.value === 7, symbolSize: 7, itemStyle: { color: ink },
      areaStyle: { color: {
        type: 'linear', x: 0, y: 0, x2: 0, y2: 1,
        colorStops: [{ offset: 0, color: '#e0945e88' }, { offset: 1, color: '#df9f6c04' }]
      } },
      label: { show: days.value === 7, position: 'top', color: label, fontSize: 14 }
    }]
  }
})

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
.overview, .metrics, .bar, .level, a {
  display: flex;
  align-items: center;
}
.overview {
  gap: 3cqi;
  flex-wrap: wrap;
  padding: clamp(24px, 2.45cqi, 42px) 0;
  border-bottom: 1px solid var(--rule);
}
.stats { flex: 1; min-width: 0; min-height: 78px; display: grid; align-items: center; }
.metrics { align-items: baseline; flex-wrap: wrap; gap: 22px 3cqi; }
.metric { flex: 1; margin: 0; color: var(--secondary); }
dt { font-size: 14px; letter-spacing: .06em; }
dd, .rate { margin: 9px 0 0; display: flex; gap: 8px; align-items: baseline; font-size: 14px; }
strong { color: var(--ink); font: 400 clamp(36px, 3.75cqi, 64px)/1.1 var(--numerals); font-variant-numeric: lining-nums tabular-nums; }
.figure strong { color: var(--brand); font-size: clamp(42px, 4.6cqi, 76px); }
.figure dt { color: var(--ink); font-size: 15px; }
.update {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 4px;
  font-size: 13px;
  color: var(--secondary);
}
.update .el-button { color: var(--brand); padding: 8px 4px; }
.spread {
  display: grid;
  grid-template-columns: minmax(0, 1.5fr) minmax(310px, 1fr);
  column-gap: 6cqi;
}
article { min-width: 0; padding: 2.3cqi 0; }
article:only-child { grid-column: 1 / -1; }
article:nth-child(n+3) { border-top: 1px solid var(--rule); }
.bar { justify-content: space-between; flex-wrap: wrap; gap: 6px; }
.bar span, .volume { color: var(--secondary); font-size: 14px; }
a { color: var(--brand); gap: 5px; }
a:hover { text-decoration: underline; }
h2 { font: 700 21px/1.4 var(--serif); letter-spacing: .05em; margin: 0; }
.volume { margin: 8px 0 0; }
.volume b { font-weight: 550; color: var(--ink); }
.trend .chart { height: 183px; }
.trend :deep(.el-radio-button__inner) {
  padding: 6px 12px;
  color: var(--secondary);
  border: 0;
  background: transparent;
  font-size: 14px;
  box-shadow: none;
}
.trend :deep(.el-radio-button + .el-radio-button) { border-left: 1px solid var(--rule); }
.trend :deep(.el-radio-button.is-active .el-radio-button__inner) { color: var(--brand); font-weight: 600; }
.trend :deep(.el-radio-button:hover .el-radio-button__inner) { color: var(--brand); }
.el-table { margin-top: 14px; }
.el-table :deep(.cell) { padding-inline: 6px; }
.el-table :deep(.el-table__inner-wrapper::before) { display: none; }
.capacity { --filled: #ad5938; --free: #d6a35d; --disabled: #ccbfaf; }
html.dark .capacity { --filled: #e18e63; --free: #edc488; --disabled: #74665c; }
.rate { margin-block: 36px 16px; gap: 12px; color: var(--secondary); }
.rate strong { font-size: clamp(50px, 5.4cqi, 72px); }
.occupancy { display: flex; height: 12px; background: var(--rule); }
.occupancy span + span { box-shadow: inset 2px 0 var(--paper); }
.occupancy span, li i { background: var(--filled); }
.occupancy span:nth-child(2), li:nth-child(2) i { background: var(--free); }
.occupancy span:last-child, li:last-child i { background: var(--disabled); }
ul { list-style: none; margin: 0; padding: 23px 0 0; display: flex; justify-content: space-between; }
li { display: grid; grid-template-columns: auto 1fr; align-items: center; gap: 8px; color: var(--secondary); }
li i { width: 8px; height: 8px; border-radius: 50%; }
li b { grid-column: 2; color: var(--ink); font-size: 16px; font-weight: 500; }
.level { margin-top: 24px; gap: 12px; justify-content: space-between; }
.level span { width: 6em; overflow-wrap: anywhere; }
.level b { min-width: 48px; text-align: right; font-weight: 500; }
.el-progress { flex: 1; }
.level :deep(.el-progress-bar__inner) { background: #af7352; border-radius: 0; }
.level :deep(.el-progress-bar__outer) { background: var(--rule); border-radius: 0; }
@container (max-width: 810px) {
  .spread { grid-template-columns: minmax(0, 1fr); }
  article { padding: 25px 0; }
  article + article { border-top: 1px solid var(--rule); }
  .rate { margin-block: 18px 12px; }
  .update { width: 100%; flex-direction: row-reverse; justify-content: space-between; align-items: center; }
  .overview { padding-block: 18px 8px; gap: 4px; }
}
@container (max-width: 580px) {
  .metrics { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px 6px; }
  .metric.figure { grid-row: 1; }
  .metrics:has(.figure) .metric:not(.figure) { grid-row: 2; }
  dt { font-size: 13px; letter-spacing: 0; }
  .figure dt { font-size: 14px; }
  dd { gap: 4px; margin-top: 5px; }
  .metric:not(.figure) strong { font-size: 26px; }
  .el-table :deep(.cell) { padding-inline: 3px; font-size: 13px; }
  h2 { font-size: 18px; }
  .trend :deep(.el-radio-button__inner) { padding-inline: 7px; font-size: 13px; }
}
</style>
