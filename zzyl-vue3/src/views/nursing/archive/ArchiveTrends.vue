<template>
  <el-empty v-if="!report.hasWatch" description="本次入住尚未绑定手表，请核对设备绑定。" />
  <el-empty v-else-if="!report.eligibleDays" description="暂无有效统计时段，请核对手表绑定时间。" />
  <section v-else aria-label="手表趋势">
    <p>有效时段 {{ time(report.since) }} 至 {{ time(report.asOf) }} · 共 {{ report.eligibleDays }} 天</p>
    <div class="metrics">
      <article v-for="item in report.indicators" :key="item.key">
        <span>{{ labels[item.key] }}均值</span>
        <strong>{{ item.average ?? '—' }} <small>{{ units[item.key] }}</small></strong>
        <svg v-if="item.samples" viewBox="0 0 180 52" aria-hidden="true">
          <line v-for="y in [6, 26, 46]" :key="y" x1="4" x2="176" :y1="y" :y2="y" stroke="var(--el-border-color-light)" />
          <g v-for="point in plots[item.key]" :key="point.x">
            <line v-if="point.prev" :x1="point.prev.x" :y1="point.prev.y" :x2="point.x" :y2="point.y"
              stroke="currentColor" stroke-width="2" />
            <circle :cx="point.x" :cy="point.y" r="2.5" fill="currentColor"><title>{{ point.caption }}</title></circle>
          </g>
        </svg>
        <p v-else class="empty">未收到数值上报</p>
        <span>{{ item.samples }} 次上报 · 缺测 {{ item.missingDays }} 天</span>
      </article>
    </div>
    <p>折线从左至右展示日均值。缺测日期不补零，绑定前的日期不计入缺测。</p>
    <el-table :data="daily" row-key="day" max-height="330" size="small">
      <el-table-column label="日期" prop="day" min-width="106" />
      <el-table-column v-for="(label, key) in labels" :key="key" :label="label + '（' + units[key] + '）'"
        :prop="key" min-width="114" align="right" />
    </el-table>
  </section>
</template>

<script setup>
import { computed } from 'vue'
import { time, trendDays } from './useArchive'

const props = defineProps({ report: { type: Object, required: true } })
const labels = { HeartRate: '心率', xueyang: '血氧', BodyTemp: '体温' }
const units = { HeartRate: '次/分', xueyang: '%', BodyTemp: '℃' }
const daily = computed(() => trendDays(props.report))
const plots = computed(() => Object.fromEntries(props.report.indicators.map(item => [item.key, plot(item.days)])))

function plot(days) {
  const values = days.map(day => day.average).filter(n => n != null)
  if (!values.length) return []
  const low = Math.min(...values)
  const high = Math.max(...values)
  const points = []
  days.forEach(({ day, average, samples }, index) => {
    if (average == null) return
    const last = points[points.length - 1]
    points.push({
      index, x: 4 + 172 * index / (days.length - 1), y: high === low ? 26 : 6 + 40 * (high - average) / (high - low),
      prev: last?.index === index - 1 ? last : null, caption: day + ' · 均值 ' + average + ' · ' + samples + ' 次上报'
    })
  })
  return points
}
</script>

<style scoped>
.metrics { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
article { min-width: 0; border-top: 1px solid var(--rule); padding: 14px 4px; }
strong { display: block; margin-top: 6px; font: 400 27px/1.25 var(--numerals); overflow-wrap: anywhere; }
svg, .empty { display: block; width: 100%; height: 58px; margin: 6px 0; color: var(--el-color-primary); }
.empty { line-height: 58px; }
span, p, small { font-size: 13px; font-weight: normal; color: var(--el-text-color-regular); line-height: 1.6; }
@container (max-width: 700px) {
  .metrics { grid-template-columns: 1fr; }
  article { display: grid; grid-template-columns: 1fr 1fr; align-items: center; }
  svg, .empty { grid-area: 1 / 2 / span 3; }
  strong { font-size: 19px; }
}
</style>
