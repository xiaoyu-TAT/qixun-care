<template>
  <el-dialog :model-value="true" title="报警响应统计" append-to-body width="min(760px, 96vw)"
    @closed="$emit('closed')">
    <div class="range">
      <span>本人收到的报警 · 按创建日期统计</span>
      <el-radio-group v-model="days" size="small">
        <el-radio-button :value="7">近 7 天</el-radio-button>
        <el-radio-button :value="30">近 30 天</el-radio-button>
      </el-radio-group>
    </div>
    <section v-loading="loading" class="report">
      <el-result v-if="failed" icon="warning" title="暂时无法读取统计">
        <template #extra><el-button @click="load">重试</el-button></template>
      </el-result>
      <el-empty v-else-if="!loading && !rows.length" description="这段时间没有收到报警" />
      <template v-else-if="rows.length">
        <dl class="metrics">
          <div v-for="item in metrics" :key="item.label">
            <dt>{{ item.label }}</dt>
            <dd>{{ item.value }}</dd>
            <small>{{ item.detail }}</small>
          </div>
        </dl>
        <el-table :data="rows" size="small" max-height="320" row-key="statDate">
          <el-table-column prop="statDate" label="日期" width="106" fixed />
          <el-table-column label="收到 / 待接单" min-width="135">
            <template #default="{ row }">
              <div class="volume">
                <span>{{ row.total }} / {{ row.waitingCount }}</span>
                <i :style="{ width: row.total / maximum * 100 + '%' }" />
              </div>
            </template>
          </el-table-column>
          <el-table-column label="平均首次响应" min-width="118">
            <template #default="{ row }">{{ duration(row.responseSeconds, row.responseCount) }}</template>
          </el-table-column>
          <el-table-column label="平均办结" min-width="108">
            <template #default="{ row }">{{ duration(row.completionSeconds, row.completedCount) }}</template>
          </el-table-column>
          <el-table-column label="接单超时率" min-width="100">
            <template #default="{ row }">{{ timeoutRate(row) }}</template>
          </el-table-column>
        </el-table>
        <p>仅列有报警的日期。超时率按已接单或已到期且设有时限的报警计算。“—”表示没有可用样本。</p>
      </template>
    </section>
  </el-dialog>
</template>

<script setup>
import { ref, computed, watch, onBeforeUnmount } from 'vue'
import { alertResponse } from '@/api/nursing/alert'
import { duration, summarize, timeoutRate } from './response'

defineEmits(['closed'])
const days = ref(7)
const rows = ref([])
const loading = ref(false)
const failed = ref(false)
const maximum = computed(() => Math.max(1, ...rows.value.map(row => row.total)))
const metrics = computed(() => {
  const s = summarize(rows.value)
  return [
    { label: '平均首次响应', value: duration(s.responseSeconds, s.responseCount), detail: s.responseCount + ' 条已接单' },
    { label: '平均处理用时', value: duration(s.handlingSeconds, s.handlingCount), detail: s.handlingCount + ' 条有计时记录' },
    { label: '平均办结', value: duration(s.completionSeconds, s.completedCount), detail: s.completedCount + ' 条已办结' },
    { label: '接单超时率', value: timeoutRate(s), detail: s.overdueCount + ' 条超时，共 ' + s.timedCount + ' 条可判定' }
  ]
})

let version = 0
async function load() {
  const current = ++version
  loading.value = true
  failed.value = false
  rows.value = []
  try {
    const { data } = await alertResponse(days.value)
    if (current === version) rows.value = data
  } catch {
    if (current === version) failed.value = true
  } finally {
    if (current === version) loading.value = false
  }
}
watch(days, load, { immediate: true })
onBeforeUnmount(() => { version++ })
</script>

<style scoped>
.range { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; }
.report { min-height: 140px; }
.metrics { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); border-block: 1px solid var(--rule); }
.metrics div { padding: 16px 10px 16px 0; overflow-wrap: anywhere; }
.metrics dt { color: var(--secondary); font-size: 13px; }
.metrics dd { margin: 6px 0; font: 400 22px/1.3 var(--numerals); color: var(--ink); font-variant-numeric: tabular-nums; }
.metrics small, .report p { color: var(--qx-muted); font-size: 12px; line-height: 1.6; }
.volume { display: flex; align-items: center; gap: 6px; }
.volume span { flex-shrink: 0; }
.volume i { height: 4px; border-radius: 2px; background: color-mix(in srgb, var(--brand) 65%, var(--paper)); }
@media (max-width: 660px) { .metrics { grid-template-columns: repeat(2,minmax(0,1fr)); } }
</style>
