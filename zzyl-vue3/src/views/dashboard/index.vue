<template>
  <section class="overview" aria-label="机构概览">
    <header class="bar heading">
      <div class="bar">
        <h1>机构概览</h1>
        <span class="date"><el-icon><Calendar /></el-icon>{{ today }}</span>
      </div>
      <div class="bar">
        <span v-if="updated" class="updated">{{ updated }} 更新</span>
        <el-button icon="Refresh" :loading="loading" @click="refresh">刷新</el-button>
      </div>
    </header>
    <el-alert v-if="failed" type="warning" title="统计数据加载失败，请刷新重试。" :closable="false" />
    <div v-else v-loading="loading" class="panel metrics" aria-label="机构统计">
      <template v-if="data">
        <div v-for="item in metrics" :key="item.label" class="metric">
          <div>{{ item.label }}</div>
          <strong>{{ item.value }}</strong>{{ item.unit }}
        </div>
      </template>
    </div>

    <slot />

    <template v-if="data">
      <div v-if="data.admissions || data.floors" class="chart-row">
        <article v-if="data.admissions" class="panel">
          <div class="bar">
            <h2>入住办理趋势</h2>
            <el-radio-group v-model="days" aria-label="入住统计周期" size="small">
              <el-radio-button :value="7">近 7 天</el-radio-button>
              <el-radio-button :value="30">近 30 天</el-radio-button>
            </el-radio-group>
          </div>
          <p>按办理时间统计，共 <b>{{ sum(series, 'total') }}</b> 笔</p>
          <OverviewChart :option="trend" :description="'近' + days + '天共办理' + sum(series, 'total') + '笔入住'" />
        </article>
        <article v-if="data.floors" class="panel">
          <div class="bar">
            <h2>床位分布</h2>
            <router-link to="/liveIn/floor">查看床位 <el-icon><ArrowRight /></el-icon></router-link>
          </div>
          <p>共 <b>{{ capacity.rooms }}</b> 间房，<b>{{ capacity.beds }}</b> 张床</p>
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

      <div v-if="data.floors || data.levels" class="chart-row">
        <article v-if="data.floors" class="panel">
          <h2>楼层使用情况</h2>
          <el-table :data="data.floors" empty-text="暂无楼层" max-height="280">
            <el-table-column label="楼层" prop="label" min-width="86" show-overflow-tooltip />
            <el-table-column label="床位" prop="beds" min-width="65" align="right" />
            <el-table-column label="可入住" prop="available" min-width="76" align="right" />
            <el-table-column label="已入住" prop="occupied" min-width="76" align="right" />
            <el-table-column label="入住率" min-width="100" align="right">
              <template #default="{ row }">{{ rate(row) }}</template>
            </el-table-column>
          </el-table>
        </article>
        <article v-if="data.levels" class="panel">
          <h2>在住长者护理等级</h2>
          <el-empty v-if="!data.levels.length" description="暂无在住记录" :image-size="60" />
          <div v-for="row in data.levels" :key="row.label" class="level">
            <div class="bar"><span>{{ row.label }}</span><span>{{ row.total }} 人</span></div>
            <el-progress :show-text="false" :percentage="100 * row.total / active" :stroke-width="7" />
          </div>
        </article>
      </div>
    </template>
  </section>
</template>

<script setup>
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
const colors = computed(() => settings.isDark ? ['#5fcbb9', '#355d59', '#e7ae67'] : ['#08756b', '#a0dcc9', '#edb16c'])
const labelColor = computed(() => settings.isDark ? '#a4bdb9' : '#647d79')
const today = computed(() => {
  const day = data.value?.today
  const date = day ? new Date(day + 'T00:00:00') : new Date()
  return date.toLocaleDateString('zh-CN', { year: 'numeric', month: 'long', day: 'numeric', weekday: 'long' })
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
    { label: '在住长者', unit: '人', value: stats.levels ? active.value : null },
    { label: '可入住床位', unit: '张', value: stats.floors ? capacity.value.available : null },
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
const occupancy = computed(() => ({
  tooltip: { trigger: 'item', formatter: '{b} · {c} 张床' },
  color: colors.value,
  series: [{
    type: 'pie', radius: ['65%', '88%'], label: { show: false }, stillShowZeroSum: false,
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
  grid: { top: 20, left: 3, right: 20, bottom: 6, containLabel: true },
  color: [colors.value[0]],
  xAxis: {
    type: 'category', boundaryGap: false, data: series.value.map(item => item.day),
    axisTick: { show: false }, axisLine: { show: false }, axisLabel: { color: labelColor.value, hideOverlap: true }
  },
  yAxis: {
    type: 'value', minInterval: 1, min: 0, axisLabel: { color: labelColor.value, hideOverlap: true },
    splitLine: { lineStyle: { color: 'rgba(132,151,161,.2)', type: 'dashed' } }
  },
  series: [{
    type: 'line', name: '办理笔数', data: series.value.map(item => item.total),
    showSymbol: days.value === 7, symbolSize: 8, lineStyle: { width: 3 },
    areaStyle: { color: settings.isDark ? 'rgba(95,203,185,.18)' : 'rgba(8,117,107,.12)' }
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
.overview { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--panel-gap); }
.bar, .ring, li, .date, a { display: flex; align-items: center; gap: 10px; }
.bar { flex-wrap: wrap; justify-content: space-between; min-height: 24px; }
.heading > .bar { gap: 14px; justify-content: flex-start; }
h1, h2 { margin: 0; font-weight: 650; line-height: 1.4; }
h1 { font-size: 24px; }
h2 { font-size: 16px; }
p, .date, .updated { color: var(--qx-muted); font-size: 13px; }
.date { gap: 6px; }
.date .el-icon { font-size: 15px; }
p { margin: 8px 0; line-height: 1.5; }
b { color: var(--qx-ink); font-weight: 600; }
a { gap: 4px; font-size: 13px; color: var(--qx-accent); }
a:hover { text-decoration: underline; }
a:focus-visible { outline: 2px solid currentColor; outline-offset: 3px; }
.panel {
  min-width: 0;
  padding: var(--panel-padding);
  border: 1px solid var(--qx-border);
  border-radius: 14px;
  background: var(--qx-surface);
  box-shadow: var(--qx-shadow);
}
.metrics {
  padding: 0;
  display: flex;
  min-height: 108px;
  overflow: hidden;
}
.metric {
  position: relative;
  flex: 1;
  padding: 20px var(--panel-padding);
  color: var(--qx-muted);
  font-size: 13px;
  line-height: 1.45;
}
.metric + .metric::before {
  content: '';
  position: absolute;
  left: 0;
  inset-block: 24px;
  border-left: 1px solid var(--qx-border);
}
.metric:nth-child(2)::before { display: none; }
.metric strong {
  display: inline-block;
  margin: 9px 6px 0 0;
  color: var(--qx-ink);
  font-size: 32px;
  font-weight: 600;
  line-height: 1.15;
}
.metric:first-child {
  --wash: #e7f5ed;
  flex: 1.55;
  color: #23584e;
  background:
    linear-gradient(90deg, var(--wash) max(34%, 100% - 177px), transparent max(72%, 100% - 68px)),
    url('@/assets/images/qixun-garden.webp') right 78% / 196px auto no-repeat var(--wash);
}
.metric:first-child strong { color: #075d53; }
html.dark .metric:first-child {
  --wash: #193b37;
  color: #d7eae5;
  background-blend-mode: normal, soft-light;
}
html.dark .metric:first-child strong { color: #fff; }
.chart-row {
  display: grid;
  grid-template-columns: minmax(0, 1.45fr) minmax(352px, 1fr);
  gap: var(--panel-gap);
}
.panel:only-child { grid-column: 1 / -1; }
.ring { justify-content: center; gap: clamp(14px, 1.5vw, 28px); }
.donut { flex: 1; max-width: 230px; min-width: 0; position: relative; }
.percent { position: absolute; inset: 0; pointer-events: none; display: grid; align-content: center; text-align: center; gap: 4px; }
.percent b { font-size: 24px; }
.percent span { color: var(--qx-muted); font-size: 12px; }
ul { padding: 0; min-width: 112px; }
li { color: var(--qx-muted); margin: 22px 0; font-size: 13px; }
li b { margin-left: auto; font-size: 16px; }
.dot { width: 10px; height: 10px; border-radius: 50%; }
.level, .el-table { margin-top: 16px; }
.level .bar { margin-bottom: 6px; }

@media (max-width: 1110px) {
  .chart-row { grid-template-columns: minmax(0, 1fr); }
  .metric { padding-inline: 14px; }
}
@media (max-width: 980px) {
  .metrics { flex-wrap: wrap; }
  .metric:first-child { flex-basis: 100%; }
}
@media (max-width: 680px) {
  .heading { align-items: flex-start; }
  .heading > .bar:first-child { flex-direction: column; align-items: flex-start; gap: 6px; }
  .updated { display: none; }
  h1 { font-size: 21px; }
  .metrics { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .metric:first-child, .metric:nth-child(even):last-child { grid-column: 1 / -1; }
  .metric { padding-block: 15px; }
  .metric:nth-child(even)::before { display: none; }
  .metric strong { font-size: 27px; margin-top: 5px; }
}
@media (max-width: 430px) {
  .ring { flex-direction: column; gap: 4px; }
  .donut, ul { width: 100%; margin: 0; }
  .donut :deep(.chart) { height: 185px; }
  li { margin: 10px 0; }
}
</style>
