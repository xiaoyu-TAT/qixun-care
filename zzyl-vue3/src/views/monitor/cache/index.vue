<template>
  <div class="app-container monitor-sheet">
    <div v-if="cache.info" class="sections">
      <section class="wide">
        <h2>基本信息</h2>
        <dl class="redis">
          <div><dt>Redis 版本</dt><dd>{{ cache.info.redis_version }}</dd></div>
          <div><dt>运行模式</dt><dd>{{ cache.info.redis_mode == "standalone" ? "单机" : "集群" }}</dd></div>
          <div><dt>端口</dt><dd>{{ cache.info.tcp_port }}</dd></div>
          <div><dt>客户端数</dt><dd>{{ cache.info.connected_clients }}</dd></div>
          <div><dt>运行天数</dt><dd>{{ cache.info.uptime_in_days }}</dd></div>
          <div><dt>使用内存</dt><dd>{{ cache.info.used_memory_human }}</dd></div>
          <div><dt>使用 CPU</dt><dd>{{ parseFloat(cache.info.used_cpu_user_children).toFixed(2) }}</dd></div>
          <div><dt>内存配置</dt><dd>{{ cache.info.maxmemory_human }}</dd></div>
          <div><dt>AOF 是否开启</dt><dd>{{ cache.info.aof_enabled == "0" ? "否" : "是" }}</dd></div>
          <div><dt>RDB 是否成功</dt><dd>{{ cache.info.rdb_last_bgsave_status }}</dd></div>
          <div><dt>Key 数量</dt><dd>{{ cache.dbSize }}</dd></div>
          <div><dt>网络入口 / 出口</dt><dd>{{ cache.info.instantaneous_input_kbps }} / {{ cache.info.instantaneous_output_kbps }} KB/s</dd></div>
        </dl>
      </section>
      <section>
        <h2>命令统计</h2>
        <OverviewChart class="cache-chart" :option="commands" description="Redis 各命令调用次数分布" />
      </section>
      <section>
        <h2>内存信息</h2>
        <OverviewChart class="cache-chart" :option="memory" :description="'内存消耗 ' + cache.info.used_memory_human" />
      </section>
    </div>
  </div>
</template>

<script setup name="Cache">
import { use } from 'echarts/core'
import { GaugeChart } from 'echarts/charts'
import { getCache } from '@/api/monitor/cache'
import useSettingsStore from '@/store/modules/settings'
import OverviewChart from '@/views/dashboard/OverviewChart.vue'

use([GaugeChart])

const { proxy } = getCurrentInstance()
const settings = useSettingsStore()
const cache = ref({})
const palette = computed(() => settings.isDark
  ? { ink: '#f9f0e5', muted: '#c4b9ac', line: '#584a3e', accent: '#f1b18f', paper: '#2b2824' }
  : { ink: '#382c26', muted: '#756557', line: '#e9e1d7', accent: '#914328', paper: '#fffcf7' })
const tooltip = computed(() => ({
  backgroundColor: palette.value.paper,
  borderColor: palette.value.line,
  textStyle: { color: palette.value.ink }
}))
const commands = computed(() => ({
  color: [palette.value.accent, '#849887', '#cd945c', '#b77760', '#778e99', '#bfab87', '#9b8080'],
  tooltip: { ...tooltip.value, trigger: 'item', formatter: '{b}<br/>{c} 次（{d}%）' },
  series: [{
    name: '命令',
    type: 'pie',
    roseType: 'radius',
    radius: ['18%', '62%'],
    label: { color: palette.value.muted },
    labelLine: { length: 10, length2: 8 },
    labelLayout: { hideOverlap: true },
    data: cache.value.commandStats,
    animationEasing: 'cubicInOut',
    animationDuration: 600
  }]
}))
const memory = computed(() => {
  const { ink, accent, muted, line } = palette.value
  const used = cache.value.info.used_memory_human
  return {
    tooltip: { ...tooltip.value, formatter: '{b}<br/>' + used },
    series: [{
      name: '内存',
      type: 'gauge',
      min: 0,
      max: 1000,
      radius: '82%',
      axisLine: { lineStyle: { width: 8, color: [[1, line]] } },
      axisLabel: { color: muted, distance: 15 },
      axisTick: { show: false },
      splitLine: { length: 6, lineStyle: { width: 1, color: muted } },
      pointer: { width: 4, length: '52%' },
      itemStyle: { color: accent },
      title: { color: muted, fontSize: 14, offsetCenter: [0, '40%'] },
      detail: { color: ink, fontSize: 27, fontWeight: 500, offsetCenter: [0, '68%'], formatter: used },
      data: [{ value: parseFloat(used), name: '内存消耗' }]
    }]
  }
})

function getList() {
  proxy.$modal.loading("正在加载缓存监控数据，请稍候！")
  getCache().then(response => {
    proxy.$modal.closeLoading()
    cache.value = response.data
  })
}

getList()
</script>

<style scoped lang="scss">
@use '../panels';

.redis > div { justify-content: space-between; }
.redis dd { text-align: right; font-variant-numeric: tabular-nums; }
.cache-chart { height: clamp(270px, 34cqi, 370px); }
@container monitor (min-width: 1040px) {
  .monitor-sheet .redis { grid-template-columns: repeat(4, minmax(0, 1fr)); column-gap: 2.8cqi; }
}
</style>
