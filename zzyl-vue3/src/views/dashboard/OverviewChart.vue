<template>
  <div ref="host" class="chart" role="img" :aria-label="description" />
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { init, use } from 'echarts/core'
import { LineChart, PieChart } from 'echarts/charts'
import { GridComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

use([LineChart, PieChart, GridComponent, TooltipComponent, CanvasRenderer])
const props = defineProps({
  option: { type: Object, required: true },
  description: { type: String, required: true }
})
const host = ref()
let chart
let observer

function draw() {
  if (!host.value?.clientWidth || !host.value.clientHeight) return
  if (!chart) {
    chart = init(host.value)
    chart.setOption(props.option)
  } else {
    chart.resize()
  }
}

onMounted(() => {
  draw()
  observer = new ResizeObserver(draw)
  observer.observe(host.value)
})

watch(() => props.option, option => chart?.setOption(option, true))

onBeforeUnmount(() => {
  observer?.disconnect()
  chart?.dispose()
})
</script>

<style scoped>
.chart { height: 228px; min-width: 0; }
</style>
