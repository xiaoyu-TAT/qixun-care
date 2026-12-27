<template>
  <main class="app-container board">
    <header class="toolbar">
      <div>
        <h1>护理工作台</h1>
        <p>按上海时间排期 · {{ manager ? '全员任务' : '本人负责和待接班的任务' }}</p>
      </div>
      <div class="buttons">
        <router-link v-if="canSeeAlerts" class="alerts" to="/iot/alertData">报警记录</router-link>
        <el-button icon="Refresh" :loading="loading" @click="reload()">刷新</el-button>
        <el-button v-if="manager" type="primary" plain icon="Calendar" :disabled="generating" @click="openRotation">值班与轮班</el-button>
        <el-button v-if="manager" type="primary" :loading="generating" @click="generate">补排今日任务</el-button>
      </div>
    </header>
    <section v-if="manager" class="summary" aria-label="排期结果">
      <p v-if="scheduleFailed" class="issue">自动排期结果加载失败，请刷新重试。</p>
      <template v-else-if="automatic">
        <ScheduleResult v-if="automatic.result" :label="'自动排期 · ' + automatic.scannedAt" :result="automatic.result" />
        <p v-else class="issue">{{ automatic.scannedAt }} 自动排期未能读取入住清单，请稍后补排并联系管理员。</p>
        <p v-if="automatic.lastFailure && automatic.lastFailure.scannedAt !== automatic.scannedAt" class="hint">
          当日最近一次自动排期失败于 {{ automatic.lastFailure.scannedAt }}，
          {{ automatic.lastFailure.failedStayIds.length ? '入住编号 ' + automatic.lastFailure.failedStayIds.join('、') : '未能读取入住清单' }}。
          请核对后续补排结果。
        </p>
      </template>
      <p v-else-if="automatic === null" class="hint">当前服务启动后尚无自动排期结果，请稍后刷新。</p>
      <ScheduleResult v-if="summary" label="手动补排" :result="summary" closable @close="summary = null" />
    </section>

    <nav aria-label="护理任务范围" class="tabs" :class="{ supervisor: manager }">
      <button v-for="tab in tabs" :key="tab.key" :aria-pressed="view === tab.key" @click="changeTab(tab.key)">
        {{ tab.label }}
      </button>
    </nav>
    <div class="search-info">
      <span>{{ scopeText }} · 共 {{ total }} 项</span>
      <button class="toggle" :aria-expanded="filtersOpen" @click="filtersOpen = !filtersOpen">
        {{ filtersOpen ? '收起筛选' : '筛选' }}
      </button>
    </div>
    <form :class="['filters', { expanded: filtersOpen }]" @submit.prevent="search">
      <el-date-picker v-model="filters.day" type="date" value-format="YYYY-MM-DD" placeholder="全部日期" aria-label="计划日期" />
      <el-select v-model="filters.shift" clearable placeholder="全部班次" aria-label="班次">
        <el-option v-for="(shift, i) in shifts" :key="shift" :label="shift" :value="i" />
      </el-select>
      <el-select v-if="view === 'all' || view === 'mine'" v-model="filters.status" clearable placeholder="执行状态" aria-label="状态">
        <el-option v-for="(status, i) in statuses" :key="status" :label="status" :value="i" />
      </el-select>
      <el-input v-model.trim="filters.elderName" maxlength="50" placeholder="长者姓名" clearable />
      <el-input v-if="manager" v-model.trim="filters.assigneeName" maxlength="50" placeholder="护理员姓名" clearable />
      <div class="buttons">
        <el-button type="primary" native-type="submit">查询</el-button>
        <el-button @click="changeTab(view)">重置</el-button>
      </div>
    </form>
    <p v-if="view === 'incoming'" class="hint">确认后由你负责该任务。接班前请核对长者、项目和时点。</p>
    <p v-if="view === 'reminders'" class="hint">这里列出仍未完成的超时任务和已记录的执行异常。</p>
    <section v-loading="loading" class="tasks" aria-label="护理任务列表">
      <el-empty v-if="!rows.length && !loading" :description="failed ? '加载失败，请重新查询。' : '当前范围内暂无护理任务'">
        <el-button v-if="failed" @click="load()">重新加载</el-button>
        <el-button v-else-if="applied.day" type="primary" plain @click="allDays">查看全部日期</el-button>
      </el-empty>
      <article v-for="row in rows" :key="row.id" :class="{ overdue: row.overdue, abnormal: row.status === 2 }">
        <div class="time">
          <strong>{{ clock(row.scheduledAt) }}</strong>
          <small>{{ date(row.scheduledAt) }}</small>
        </div>
        <div class="service">
          <strong>{{ row.projectName }}</strong>
          <small>{{ row.elderName }}<span class="bed"> · {{ row.bedNumber }} 床</span></small>
        </div>
        <div class="state">
          <el-tag disable-transitions :type="row.overdue ? 'danger' : statusTypes[row.status]" effect="light">
            {{ row.overdue ? '已超时' : statuses[row.status] }}
          </el-tag>
          <small v-if="row.status === 0">时限 {{ relativeTime(row, row.dueAt) }}</small>
          <small v-else-if="row.executedAt">记录于 {{ relativeTime(row, row.executedAt) }}</small>
        </div>
        <div class="owner">
          <span>{{ row.mine ? '本人负责' : row.assigneeName || '未分配' }}</span>
          <small v-if="row.pendingToId" class="pending">{{ row.incoming ? '待我接班' : '待 ' + row.pendingName + ' 确认' }}</small>
          <small v-else>{{ shifts[row.shiftNo] }}</small>
        </div>
        <div class="actions">
          <el-button v-for="action in actions(row)" :key="action"
            :type="['execute', 'confirm', 'assign'].includes(action) ? 'primary' : 'default'"
            @click="openTask(row, action)">
            {{ action === 'assign' && row.assigneeId ? '转派' : labels[action] }}
          </el-button>
          <el-button plain @click="openTask(row, 'detail')">查看详情</el-button>
        </div>
      </article>
    </section>
    <el-pagination v-if="total > 10" layout="prev, pager, next" :pager-count="5" :total="total"
      :page-size="10" :current-page="pageNum" @current-change="load" />
    <RotationDialog v-if="manager && rotationOpen" :initial-day="applied.day" @close="rotationOpen = false" />
    <CareDialog v-if="selected" :row="selected.row" :mode="selected.mode"
      @close="closeTask" @saved="closeTask" />
  </main>
</template>

<script setup name="Arrange">
import { computed, getCurrentInstance, onActivated, onBeforeUnmount, onDeactivated, onMounted, ref } from 'vue'
import { automaticSchedule, generateToday, listCareTasks } from '@/api/nursing/care'
import CareDialog from './CareDialog.vue'
import RotationDialog from './RotationDialog.vue'
import ScheduleResult from './ScheduleResult.vue'
import { labels, shifts, statuses, time, today } from './task'
import { checkPermi } from '@/utils/permission'

const { proxy } = getCurrentInstance()
const manager = computed(() => checkPermi(['nursing:care:list']) && checkPermi(['nursing:care:manage']))
const canSeeAlerts = computed(() => checkPermi(['nursing:alertData:list']))
const canExecute = computed(() => checkPermi(['nursing:care:execute']))
const statusTypes = ['primary', 'success', 'danger', 'info']
const tabs = computed(() => [
  { key: 'all', label: '任务清单' },
  { key: 'pending', label: '未完成' },
  { key: 'reminders', label: '超时与异常' },
  { key: 'incoming', label: '待接班' },
  ...(manager.value ? [{ key: 'unassigned', label: '未分配' }, { key: 'mine', label: '本人负责' }] : [])
])

const date = value => time(value).slice(0, 10)
const clock = value => time(value).slice(11).replace(/^(\d\d:\d\d):00$/, '$1')
const relativeTime = (row, value) => date(value) === date(row.scheduledAt) ? clock(value) : time(value).slice(5, 16)
const defaults = key => ({ day: key === 'all' ? today() : undefined })
const view = ref('all')
const filters = ref(defaults(view.value))
const filtersOpen = ref(false)
const applied = ref({ ...filters.value })
const scopeText = computed(() => {
  const { day, shift, status, elderName, assigneeName } = applied.value
  return [day || '全部日期', shifts[shift], statuses[status], elderName, assigneeName].filter(Boolean).join(' · ')
})
const rows = ref([])
const total = ref(0)
const pageNum = ref(1)
const loading = ref(false)
const failed = ref(false)
const summary = ref(null)
const automatic = ref()
const scheduleFailed = ref(false)
let scheduleRequest = 0
const generating = ref(false)
const selected = ref(null)
const rotationOpen = ref(false)
let requestId = 0
let inFlight = false
let session = 0
let timer
let autoToday = true

function actions(row) {
  if (row.status !== 0) return []
  const choices = []
  if (canExecute.value && row.incoming) choices.push('confirm')
  if (canExecute.value && row.mine) choices.push('execute', row.pendingToId ? 'withdraw' : 'handover')
  if (manager.value) choices.push('assign')
  return choices
}

function openRotation() {
  if (manager.value && !selected.value && !generating.value) rotationOpen.value = true
}

function openTask(row, mode) {
  if (selected.value || (mode !== 'detail' && !actions(row).includes(mode))) return
  selected.value = { row, mode }
}

function closeTask() {
  selected.value = null
  load()
}

function changeTab(key) {
  view.value = key
  filters.value = defaults(key)
  autoToday = key === 'all'
  return search(autoToday)
}

function allDays() {
  filters.value = { ...applied.value, day: undefined }
  return search()
}

function search(followToday = false) {
  autoToday = followToday === true
  applied.value = { ...filters.value }
  filtersOpen.value = false
  return load(1)
}

async function load(page = pageNum.value, quiet = false) {
  const current = ++requestId
  if (autoToday && applied.value.day !== today()) {
    if (filters.value.day === applied.value.day) filters.value.day = today()
    applied.value.day = today()
    page = 1
  }
  inFlight = true
  loading.value = !quiet
  if (!quiet) {
    rows.value = []
    total.value = 0
  }
  pageNum.value = page
  try {
    const result = await listCareTasks({ ...applied.value, pageNum: page, pageSize: 10, view: view.value })
    if (current !== requestId) return
    if (page > 1 && !result.rows.length && result.total <= (page - 1) * 10)
      return load(Math.max(1, Math.ceil(result.total / 10)))
    rows.value = result.rows
    total.value = result.total
    failed.value = false
  } catch {
    if (current !== requestId) return
    rows.value = []
    total.value = 0
    failed.value = true
  } finally {
    if (current === requestId) {
      inFlight = false
      loading.value = false
    }
  }
}

async function generate() {
  if (!manager.value || generating.value) return
  const current = session
  generating.value = true
  try {
    await proxy.$modal.confirm('按当前有效计划补排今天的护理任务？已有任务将保留。')
    if (current !== session) return
    const result = await generateToday()
    if (current !== session) return
    summary.value = result.data
    await load()
  } catch {
    // 取消时保留当前列表，失败由请求拦截器提示。
  } finally {
    if (current === session) generating.value = false
  }
}

async function loadSchedule() {
  const current = ++scheduleRequest
  try {
    const response = await automaticSchedule()
    if (current !== scheduleRequest || !manager.value) return
    automatic.value = response.data ?? null
    scheduleFailed.value = false
  } catch {
    if (current !== scheduleRequest) return
    automatic.value = null
    scheduleFailed.value = true
  }
}

function reload(quiet = false) {
  if (manager.value) loadSchedule()
  return load(pageNum.value, quiet)
}

function refresh() {
  if (!document.hidden && !rotationOpen.value && !selected.value && !generating.value && !inFlight && !failed.value) reload(true)
}

function start() {
  if (timer != null) return
  window.addEventListener('focus', refresh)
  timer = window.setInterval(refresh, 60000)
  reload()
}

function stop() {
  window.removeEventListener('focus', refresh)
  window.clearInterval(timer)
  timer = null
  requestId++
  scheduleRequest++
  automatic.value = undefined
  scheduleFailed.value = false
  session++
  generating.value = false
  summary.value = null
  rotationOpen.value = false
  selected.value = null
  rows.value = []
  total.value = 0
}

onMounted(start)
onActivated(start)
onDeactivated(stop)
onBeforeUnmount(stop)
</script>

<style scoped>
.board { color: var(--el-text-color-primary); font-size: 14px; }
.toolbar, .search-info, .buttons, .actions, .tabs, .filters {
  display: flex;
  gap: 10px;
  align-items: center;
  flex-wrap: wrap;
}
.toolbar, .search-info { justify-content: space-between; }
h1 { margin: 0; font-size: 23px; }
.toolbar p, .search-info, .hint, small { color: var(--el-text-color-regular); }
.toolbar p { margin: 6px 0 0; }
.buttons :deep(.el-button + .el-button), .actions :deep(.el-button + .el-button) { margin-left: 0; }
.alerts { color: var(--el-color-primary); line-height: 34px; margin-right: 8px; }
.summary { margin-top: 16px; overflow-wrap: anywhere; }
.issue { color: var(--el-color-danger); }
.tabs { margin-top: 16px; gap: 0 24px; border-bottom: 1px solid var(--el-border-color-light); }
.tabs button, .toggle { padding: 0; border: 0; background: none; cursor: pointer; line-height: 44px; color: inherit; }
.tabs button { font-weight: 500; border-bottom: 3px solid transparent; }
.tabs button[aria-pressed="true"] { border-bottom-color: var(--el-color-primary); color: var(--el-color-primary); }
.search-info { margin: 14px 0; font-size: 13px; overflow-wrap: anywhere; }
.toggle { color: var(--el-color-primary); display: none; }
.filters :deep(.el-date-editor), .filters :deep(.el-select), .filters > :deep(.el-input) { width: 144px; }
.tasks { margin-top: 16px; min-height: 90px; }
article {
  display: grid;
  align-items: center;
  grid-template-columns: 100px minmax(130px, 1.5fr) 114px minmax(104px, 1fr) minmax(212px, 1.25fr);
  gap: 16px;
  border: 1px solid var(--el-border-color-light);
  border-left: 4px solid var(--el-color-primary-light-5);
  border-radius: 9px;
  margin-bottom: 10px;
  padding: 14px 16px;
  overflow-wrap: anywhere;
}
article.overdue, article.abnormal { border-left-color: var(--el-color-danger); }
strong { font-size: 16px; }
.time strong { font-size: 19px; font-variant-numeric: tabular-nums; }
small { display: block; font-size: 13px; margin-top: 5px; }
.pending { color: var(--el-color-warning-dark-2); }
.actions { justify-content: flex-end; gap: 8px; }
.el-pagination { justify-content: center; margin: 18px 0; }
@media (max-width: 1000px) {
  article { grid-template-columns: 1fr 1fr; gap: 12px; }
  .state, .owner { text-align: right; }
  .state { grid-area: 1 / 2; }
  .actions { grid-column: 1/-1; border-top: 1px solid var(--el-border-color-lighter); padding-top: 10px; }
}
@media (max-width: 680px) {
  .board { padding: 14px; }
  h1 { font-size: 21px; }
  .toggle { display: inline; }
  .search-info { margin: 2px 0; }
  .filters { display: none; }
  .filters.expanded { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .filters .buttons { grid-column: 1/-1; }
  .filters :deep(.el-date-editor), .filters :deep(.el-select), .filters > :deep(.el-input) { width: 100%; min-width: 0; }
  .tabs { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 6px; margin-top: 8px; }
  .tabs.supervisor { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .tabs button { font-size: 14px; }
  article { grid-template-columns: minmax(0, 1fr) minmax(96px, 36%); }
  .bed { display: inline-block; max-width: 100%; white-space: pre-wrap; }
  .tasks { margin-top: 8px; }
  .board :deep(.el-button) { min-height: 44px; padding: 0 10px; }
  .board :deep(.el-input__wrapper), .board :deep(.el-select__wrapper) { min-height: 42px; }
}
</style>
