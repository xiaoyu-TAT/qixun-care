<template>
  <section class="health" aria-label="健康趋势">
    <header class="filters">
      <el-select :model-value="selected" filterable clearable aria-label="在住长者" placeholder="选择在住长者"
        :disabled="!residents.length" @change="choose">
        <el-option v-for="person in residents" :key="person.checkInId" :value="person.checkInId"
          :label="person.elderName + ' · ' + person.bedNumber + ' 床'" />
      </el-select>
      <div class="controls">
        <el-radio-group :model-value="days" aria-label="趋势周期" @change="changeRange">
          <el-radio-button :value="7">近 7 天</el-radio-button>
          <el-radio-button :value="30">近 30 天</el-radio-button>
        </el-radio-group>
        <el-button text icon="Refresh" :loading="loading" @click="reload">刷新</el-button>
      </div>
    </header>

    <div v-loading="loading" class="body">
      <el-empty v-if="failed" description="健康趋势加载失败，请重新加载后选择长者。">
        <el-button type="primary" @click="reload">重新加载</el-button>
      </el-empty>
      <el-empty v-else-if="!loading && !residents.length" description="当前没有可查看的在住长者，请核对入住和护理分工。" />
      <el-empty v-else-if="!loading && !selected" description="请选择长者，查看本次入住期间的手表数据。" />
      <el-empty v-else-if="report && !report.hasWatch" description="该长者尚未绑定手表。" />
      <el-empty v-else-if="report && !report.eligibleDays" description="暂无有效的手表绑定时间，请核对设备绑定。" />
      <template v-else-if="report">
        <p class="period">统计时段 {{ dateTime(report.since) }} 至 {{ dateTime(report.asOf) }} · {{ report.eligibleDays }} 天</p>
        <div class="analysis">
          <div class="indicators" aria-label="手表指标">
            <button v-for="item in report.indicators" :key="item.key" :aria-pressed="choice === item.key" @click="selectIndicator(item.key)">
              <span>{{ labels[item.key].name }}均值</span>
              <strong>{{ item.average ?? '—' }} <small>{{ labels[item.key].unit }}</small></strong>
              <span class="sample">{{ item.samples }} 次上报</span>
              <span class="coverage">有数据 {{ item.validDays }} 天 · 缺测 {{ item.missingDays }} 天</span>
            </button>
          </div>
          <div class="trend">
            <div class="caption">
              <h3>{{ labels[choice].name }}日均趋势</h3>
              <span v-if="focus">{{ focus.day }}　{{ focus.average }} {{ labels[choice].unit }} · {{ focus.samples }} 次</span>
            </div>
            <el-empty v-if="!plot.points.length" :image-size="70" description="该时段没有此项数值上报。" />
            <template v-else>
              <div class="chart">
                <div class="axis" aria-hidden="true">
                  <template v-if="plot.top !== plot.bottom">
                    <span>{{ plot.top }}</span>
                    <span>{{ plot.bottom }}</span>
                  </template>
                  <span v-else class="center">{{ plot.top }}</span>
                </div>
                <div class="graph">
                  <svg width="100%" height="100%" aria-hidden="true">
                    <line v-for="y in [10, 50, 90]" :key="y" x1="0%" x2="100%" :y1="y + '%'" :y2="y + '%'" class="grid" />
                    <line v-for="pair in plot.lines" :key="pair[0].day" :x1="pair[0].x + '%'" :y1="pair[0].y + '%'"
                      :x2="pair[1].x + '%'" :y2="pair[1].y + '%'" class="segment" />
                  </svg>
                  <button v-for="point in plot.points" :key="point.day" :style="{ left: point.x + '%', top: point.y + '%' }"
                    :aria-label="point.day + '，均值 ' + point.average + '，上报 ' + point.samples + ' 次'"
                    :aria-pressed="point.day === focus?.day" @mouseenter="focus = point" @focus="focus = point" @click="focus = point" />
                  <div class="dates">
                    <span v-for="i in [0, Math.floor(days / 2), days - 1]" :key="i">{{ current.days[i].day.slice(5) }}</span>
                  </div>
                </div>
              </div>
              <p class="hint">未绑定手表或缺测的日期不连线。期间均值按每次上报计算。</p>
            </template>
          </div>
        </div>

        <details>
          <summary>每日数据 · {{ labels[choice].name }}（{{ labels[choice].unit }}）</summary>
          <table>
            <thead><tr><th>上报日期</th><th>日均值</th><th>样本数</th></tr></thead>
            <tbody>
              <tr v-for="item in recent" :key="item.day">
                <td>{{ item.day }}</td>
                <td v-if="item.day < report.since.slice(0, 10)" colspan="2">统计时段外</td>
                <template v-else>
                  <td>{{ item.average ?? '缺测' }}</td><td>{{ item.samples }}</td>
                </template>
              </tr>
            </tbody>
          </table>
        </details>
      </template>
    </div>
  </section>
</template>

<script setup>
import { computed, onActivated, onBeforeUnmount, onDeactivated, onMounted, ref } from 'vue'
import { getHealthTrend, listHealthResidents } from '@/api/nursing/metrics'

const labels = {
  HeartRate: { name: '心率', unit: '次/分' },
  xueyang: { name: '血氧', unit: '%' },
  BodyTemp: { name: '体温', unit: '℃' }
}
const selected = ref(null)
const residents = ref([])
const days = ref(7)
const choice = ref('HeartRate')
const focus = ref(null)
const report = ref(null)
const loading = ref(false)
const failed = ref(false)
const current = computed(() => report.value?.indicators.find(item => item.key === choice.value))
const recent = computed(() => [...current.value.days].reverse())
const dateTime = value => value.replace('T', ' ').slice(0, 16)
let requestId = 0
let active = false

const plot = computed(() => {
  const list = report.value?.hasWatch && current.value ? current.value.days : []
  const points = list.map((item, index) => ({ ...item, index })).filter(item => item.average != null)
  if (!points.length) return { points, lines: [] }
  const top = Math.max(...points.map(item => item.average))
  const bottom = Math.min(...points.map(item => item.average))
  const lines = []
  points.forEach((item, i) => {
    item.x = 100 * item.index / (list.length - 1)
    item.y = top === bottom ? 50 : 10 + 80 * (top - item.average) / (top - bottom)
    if (i && points[i - 1].index + 1 === item.index) lines.push([points[i - 1], item])
  })
  return { points, lines, top, bottom }
})

function selectIndicator(key) {
  choice.value = key
  const points = plot.value.points
  focus.value = points[points.length - 1] || null
}

function changeRange(value) {
  days.value = value
  if (selected.value) return choose(selected.value)
}

function choose(id) {
  selected.value = id || null
  return load(false)
}

function reload() {
  return load(true)
}

async function load(refreshResidents) {
  const token = ++requestId
  report.value = null
  focus.value = null
  loading.value = true
  failed.value = false
  try {
    if (refreshResidents) {
      const { data } = await listHealthResidents()
      if (token !== requestId) return
      residents.value = data
      if (!data.some(r => r.checkInId === selected.value)) selected.value = null
    }
    if (!selected.value) return
    const { data } = await getHealthTrend(selected.value, days.value)
    if (token !== requestId) return
    report.value = data
    selectIndicator(choice.value)
  } catch {
    if (token !== requestId) return
    clear()
    failed.value = true
  } finally {
    if (token === requestId) loading.value = false
  }
}

// 切换长者、离开页面或失去授权时不沿用旧的健康读数。
function clear() {
  residents.value = []
  selected.value = null
  report.value = null
  focus.value = null
}

function start() {
  if (active) return
  active = true
  reload()
}

function stop() {
  requestId++
  active = false
  clear()
}

onMounted(start)
onActivated(start)
onDeactivated(stop)
onBeforeUnmount(stop)
</script>

<style scoped>
.health { font-size: 14px; color: var(--qx-ink); }
header, .controls, .caption { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
header, .caption { justify-content: space-between; }
header :deep(.el-select) { width: min(100%, 280px); }
.body { min-height: 140px; }
.period, .hint, .caption span { color: var(--qx-muted); font-size: 13px; line-height: 1.6; }
.period { margin: 18px 0 12px; }
.analysis { display: grid; grid-template-columns: minmax(205px, 23%) minmax(0, 1fr); gap: 24px; }
.indicators { display: grid; align-content: start; border-top: 1px solid var(--rule); }
.indicators button {
  padding: 14px;
  text-align: left;
  color: var(--ink);
  font-size: 14px;
  background: transparent;
  border: 0;
  border-bottom: 1px solid var(--rule);
  cursor: pointer;
}
.indicators button:hover { background: var(--soft); }
.indicators button[aria-pressed="true"] { background: var(--soft); box-shadow: inset 2px 0 var(--brand); color: var(--brand); }
strong { display: block; font: 400 29px/1.25 var(--numerals); margin: 7px 0; overflow-wrap: anywhere; }
small, .sample, .coverage { color: var(--qx-muted); font-weight: 400; font-size: 13px; }
.coverage { display: block; margin-top: 5px; }
.trend { padding-top: 8px; }
.caption span { color: var(--qx-accent); font-weight: 600; }
h3 { margin: 0; font: 600 20px/1.45 var(--serif); }
.chart { display: flex; min-width: 0; padding: 14px 14px 26px 0; font-size: 12px; color: var(--qx-muted); }
.axis { display: flex; flex-direction: column; justify-content: space-between; text-align: right; padding: 14px 14px 14px 0; min-width: 50px; }
.center { margin: auto 0; }
.graph { height: 250px; flex: 1; position: relative; }
.grid { stroke: var(--qx-border); stroke-dasharray: 4; }
.segment { stroke: var(--brand); stroke-width: 2; }
.graph button { border: 0; padding: 0; background: none; position: absolute; transform: translate(-50%, -50%); width: 14px; height: 22px; cursor: pointer; }
.graph button::after { content: ''; display: inline-block; width: 8px; height: 8px; background: var(--qx-accent); border-radius: 50%; }
.graph button[aria-pressed="true"]::after { background: var(--qx-surface); box-shadow: 0 0 0 3px var(--qx-accent), 0 0 0 7px var(--qx-tint); }
.dates { display: flex; justify-content: space-between; }
.hint { margin: 4px 0 0; }
summary { cursor: pointer; padding: 18px 0; font-weight: 600; }
table { width: 100%; font-size: 13px; border-collapse: collapse; }
td, th { padding: 10px 6px; text-align: right; border-bottom: 1px solid var(--qx-border); }
td:first-child, th:first-child { text-align: left; }
@container (max-width: 900px) {
  .analysis { grid-template-columns: minmax(0, 1fr); gap: 12px; }
  .indicators { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .indicators button { padding: 10px; }
  .sample, .coverage { display: block; margin: 4px 0; line-height: 1.5; }
}
@container (max-width: 580px) {
  header :deep(.el-select), .controls { width: 100%; }
  .controls { justify-content: space-between; gap: 6px; }
  .controls :deep(.el-radio-button__inner), .controls :deep(.el-button) { padding: 0 10px; height: 40px; line-height: 38px; }
  header :deep(.el-select__wrapper) { min-height: 40px; }
  .indicators { grid-template-columns: 1fr; }
  .indicators button { display: grid; align-items: center; grid-template-columns: 1fr auto; gap: 4px; padding: 10px; }
  .sample, .coverage { margin: 0; font-size: 12px; }
  strong { margin: 0; font-size: 23px; text-align: right; }
  .caption { gap: 4px; }
  .graph { height: 180px; }
}
</style>
