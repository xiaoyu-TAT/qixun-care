<template>
  <section class="panel" :aria-label="records ? '护理记录' : '交接班摘要'">
    <header class="tools">
      <el-select :model-value="selected" filterable clearable aria-label="按长者筛选" placeholder="全部可见长者"
        :disabled="!residents.length" @change="choose">
        <el-option v-for="person in residents" :key="person.checkInId" :value="person.checkInId"
          :label="person.elderName + ' · ' + person.bedNumber + ' 床'" />
      </el-select>
      <div class="controls">
        <el-radio-group :model-value="period" aria-label="汇总周期" @change="changePeriod">
          <el-radio-button v-for="option in periods" :key="option[0]" :value="option[0]">{{ option[1] }}</el-radio-button>
        </el-radio-group>
        <el-button icon="Refresh" :loading="loading" @click="load()">刷新</el-button>
      </div>
    </header>
    <div v-loading="loading" class="result">
      <el-empty v-if="failed" description="汇总加载失败，请重新加载后选择长者。">
        <el-button type="primary" @click="load()">重新加载</el-button>
      </el-empty>
      <template v-else-if="report">
        <p class="period">统计范围 {{ dateTime(snapshot.window.start) }} 至 {{ dateTime(records ? snapshot.window.now : snapshot.window.end) }}
          <span v-if="!records"> · 含此前遗留的待办</span>
        </p>
        <el-empty v-if="!total" :description="summary.overview" />
        <template v-else>
          <div class="overview" aria-live="polite">
            <div class="summary-heading">
              <div class="title">
                <h2>{{ records ? '执行回顾' : '交班要点' }}</h2>
                <el-tag :type="summary.source === 'AI' ? 'primary' : 'info'" effect="plain" round>
                  {{ summary.source === 'AI' ? 'AI 整理' : '系统汇总' }}
                </el-tag>
              </div>
              <el-button v-if="canGenerate" type="primary" :loading="generating" @click="generate">
                AI 整理重点
              </el-button>
            </div>
            <p class="subtle" v-if="canGenerate">仅向 AI 发送分类和数量。请核对原始任务，整理摘要不会交班或更改执行状态。</p>
            <p v-if="summary.source === 'FALLBACK'" class="notice">AI 整理失败，已显示系统汇总。请稍后重试，或联系管理员检查助手配置。</p>
            <p v-if="summary.source === 'UPDATED'" class="notice">记录已更新，当前显示最新汇总。如需 AI 整理，请重试。</p>
            <div class="stats" :class="{ records }">
              <div v-for="key in stats" :key="key" :class="{ warn: isWarning(key) }">
                <div>{{ labels[key] }}</div>
                <strong>{{ counts[key] }}</strong><small>项</small>
              </div>
            </div>
            <ol v-if="focus.length" class="focus">
              <li v-for="key in focus" :key="key">
                <strong :class="{ warning: isWarning(key) }">{{ labels[key] }} {{ counts[key] }} 项</strong>
                <span>{{ action[key] }}</span>
              </li>
            </ol>
            <details v-if="!records" class="breakdown">
              <summary>执行情况汇总</summary>
              <p>{{ summary.overview }}</p>
            </details>
          </div>
          <div class="evidence-heading">
            <h2>任务明细</h2>
            <span>共 {{ total }} 项{{ total > snapshot.sources.length ? '，展示前 ' + snapshot.sources.length + ' 项' : '' }} · 截至 {{ dateTime(snapshot.window.now) }}</span>
          </div>
          <p class="subtle">优先列出{{ records ? '异常记录' : '超时任务和异常记录' }}。同一任务可能有多个状态。</p>
          <table>
            <thead><tr><th>长者与床位</th><th>护理项目</th><th>计划时间</th><th>执行时间</th><th>状态</th></tr></thead>
            <tbody>
              <tr v-for="row in snapshot.sources" :key="row.id">
                <td data-label="长者与床位">{{ row.elderName }} · {{ row.bedNumber }} 床</td>
                <td data-label="护理项目">{{ row.projectName }}</td>
                <td data-label="计划时间">{{ dateTime(row.scheduledAt) }}</td>
                <td data-label="执行时间">{{ dateTime(row.executedAt) }}</td>
                <td data-label="状态"><div class="badges">
                  <el-tag :type="row.overdue || row.status === 2 ? 'danger' : row.status === 1 ? 'success' : 'info'">
                    {{ row.overdue ? '已超时' : ['待执行', '已完成', '执行异常'][row.status] }}
                  </el-tag>
                  <el-tag v-if="row.transferring" type="warning">待接班</el-tag>
                  <el-tag v-if="row.unassigned" type="warning">未分配</el-tag>
                  <el-tag v-if="row.late" type="warning">延后执行</el-tag>
                </div></td>
              </tr>
            </tbody>
          </table>
        </template>
      </template>
    </div>
  </section>
</template>

<script setup>
import { computed, onActivated, onBeforeUnmount, onDeactivated, onMounted, ref } from 'vue'
import { composeBrief, getBrief } from '@/api/nursing/brief'

const props = defineProps({ records: Boolean, canGenerate: Boolean })
const periods = props.records ? [['week', '近 7 天'], ['month', '近 30 天']] : [['shift', '本班'], ['today', '今天']]
const period = ref(periods[0][0])
const selected = ref(null)
const residents = ref([])
const report = ref(null)
const loading = ref(false)
const generating = ref(false)
const failed = ref(false)
const snapshot = computed(() => report.value?.snapshot)
const summary = computed(() => report.value?.summary)
const counts = computed(() => snapshot.value?.counts)
const total = computed(() => counts.value ? counts.value.waiting + counts.value.done : 0)
const labels = {
  waiting: '待执行', done: '已执行', abnormal: '执行异常', overdue: '已超时', late: '延后执行',
  unassigned: '未分配', transferring: '待接班', carried: '此前遗留', upcoming: '尚未到时'
}
const action = {
  overdue: '请核对超时原因和当前负责人。',
  abnormal: '请在护理工作台复核异常记录。',
  transferring: '接班人确认前，原负责人仍需跟进。',
  unassigned: '请联系主管安排负责人。',
  carried: '请与上个班次核对遗留事项。',
  upcoming: '请按计划时间安排执行。',
  waiting: '请在护理工作台核对执行进度。',
  late: '请对照计划时间和实际执行记录。',
  done: '核对执行时间和结果。'
}
const stats = props.records ? ['done', 'abnormal', 'late'] : ['waiting', 'overdue', 'transferring', 'abnormal']
const focus = computed(() => (summary.value?.focus || []).filter(key => counts.value[key] > 0 && action[key]))
const isWarning = key => ['overdue', 'abnormal'].includes(key) && counts.value[key] > 0
const dateTime = value => value ? String(value).replace('T', ' ').slice(0, 16) : '—'
let revision = 0
let active = false

async function load(ai = false) {
  const id = ++revision
  failed.value = false
  loading.value = !ai
  generating.value = ai
  if (!ai) report.value = null
  const params = { period: period.value }
  if (selected.value) params.checkInId = selected.value
  try {
    const { data } = await (ai ? composeBrief(params) : getBrief(params))
    if (id !== revision) return
    report.value = data
    residents.value = data.snapshot.residents
  } catch {
    if (id !== revision) return
    clear()
    failed.value = true
  } finally {
    if (id === revision) loading.value = generating.value = false
  }
}

function generate() {
  if (!props.canGenerate || generating.value || loading.value || !total.value) return
  return load(true)
}

function choose(id) {
  selected.value = id || null
  return load()
}

function changePeriod(value) {
  period.value = value
  return load()
}

function clear() {
  residents.value = []
  selected.value = null
  report.value = null
}

function start() {
  if (active) return
  active = true
  load()
}

function stop() {
  revision++
  active = false
  clear()
}
onMounted(start)
onActivated(start)
onDeactivated(stop)
onBeforeUnmount(stop)
</script>

<style scoped>
.panel { font-size: 14px; color: var(--qx-ink); }
.tools, .controls, .summary-heading, .title, .evidence-heading, .badges { display: flex; align-items: center; flex-wrap: wrap; gap: 12px; }
.tools, .summary-heading, .evidence-heading { justify-content: space-between; }
.tools :deep(.el-select) { width: min(100%, 280px); }
.result { min-height: 140px; }
.period, .evidence-heading span, .subtle { font-size: 13px; color: var(--qx-muted); line-height: 1.6; }
.period { margin: 18px 0 12px; }
.overview { border-radius: 14px; padding: 18px 20px; background: var(--qx-soft); }
h2 { font-size: 17px; font-weight: 600; margin: 0; }
.notice { background: var(--el-color-warning-light-9); border-left: 3px solid var(--el-color-warning); padding: 10px; line-height: 1.6; }
.stats { display: grid; grid-auto-flow: column; grid-auto-columns: 1fr; margin-top: 18px; }
.stats > div { padding: 0 20px; color: var(--qx-muted); border-left: 1px solid var(--qx-border); }
.stats > div:first-child { padding-left: 0; border-left: 0; }
.stats strong { display: inline-block; color: var(--qx-ink); font-size: 26px; margin: 6px 6px 0 0; }
.stats .warn strong, .warning { color: var(--el-color-danger); }
.focus { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px 24px; list-style: none; padding: 14px 0 0; line-height: 1.6; margin: 16px 0 0; border-top: 1px solid var(--qx-border); }
.focus li { display: flex; gap: 4px 12px; flex-wrap: wrap; }
.focus span { color: var(--qx-muted); }
.overview .subtle { margin: 8px 0 0; }
.breakdown { color: var(--qx-muted); line-height: 1.6; font-size: 13px; margin-top: 12px; }
.breakdown summary { cursor: pointer; color: var(--qx-accent); }
.breakdown p { margin-bottom: 0; }
.evidence-heading { margin: 24px 0 8px; }
table { border-collapse: collapse; width: 100%; text-align: left; line-height: 1.55; }
td, th { padding: 12px; border-bottom: 1px solid var(--el-border-color-lighter); overflow-wrap: anywhere; }
th { background: var(--el-fill-color-light); color: var(--qx-muted); }
.badges { gap: 5px; }
@container (max-width: 900px) {
  .focus { grid-template-columns: minmax(0, 1fr); }
  thead { display: none; }
  table, tbody, tr { display: block; }
  tr { padding: 8px 12px; margin-bottom: 10px; border: 1px solid var(--qx-border); border-radius: 8px; }
  td { display: grid; grid-template-columns: 82px 1fr; border: 0; padding: 5px 0; }
  td::before { content: attr(data-label); color: var(--qx-muted); }
}
@container (max-width: 600px) {
  .overview { padding: 14px; }
  .stats { grid-auto-flow: row; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; }
  .stats > div { padding: 6px 0; border: 0; }
  .stats.records { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .stats.records > div { font-size: 13px; }
  .stats strong { font-size: 21px; }
  .controls, .tools :deep(.el-select) { width: 100%; justify-content: space-between; }
  .focus strong { width: 100%; }
}
</style>
