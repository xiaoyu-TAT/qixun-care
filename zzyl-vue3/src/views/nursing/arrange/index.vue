<template>
  <main class="app-container qx-workspace board">
    <header class="toolbar">
      <div>
        <h1>护理工作台</h1>
        <p>{{ manager ? '全员任务' : '本人负责及待接班任务' }} · 北京时间</p>
      </div>
      <div class="buttons">
        <router-link v-if="canSeeAlerts" class="alerts" to="/iot/alertData">报警记录 <el-icon><ArrowRight /></el-icon></router-link>
        <el-button icon="Refresh" :loading="loading" @click="reload()">刷新</el-button>
        <el-button v-if="manager" icon="Calendar" :disabled="generating" @click="openRotation">值班与轮班</el-button>
        <el-button v-if="manager" type="primary" icon="Plus" :loading="generating" @click="generate">补排今日任务</el-button>
      </div>
    </header>
    <section v-if="manager && (scheduleFailed || automatic !== undefined || summary)" class="summary" aria-label="排期结果">
      <p v-if="scheduleFailed" class="issue">未能加载自动排期结果，请刷新。</p>
      <template v-else-if="automatic">
        <ScheduleResult v-if="automatic.result" :label="'自动排期 · ' + automatic.scannedAt" :result="automatic.result" />
        <p v-else class="issue">{{ automatic.scannedAt }} 自动排期未能读取入住清单，请稍后补排并联系管理员。</p>
        <p v-if="automatic.lastFailure && automatic.lastFailure.scannedAt !== automatic.scannedAt" class="hint">
          上次自动排期失败于 {{ automatic.lastFailure.scannedAt }}，
          {{ automatic.lastFailure.failedStayIds.length ? '入住编号 ' + automatic.lastFailure.failedStayIds.join('、') : '未能读取入住清单' }}。
          请核对补排结果。
        </p>
      </template>
      <p v-else-if="automatic === null" class="hint">暂无自动排期结果，请稍后刷新。</p>
      <ScheduleResult v-if="summary" label="手动补排" :result="summary" closable @close="summary = null" />
    </section>

    <section class="task-list">
      <nav aria-label="护理任务范围" class="tabs" :class="{ supervisor: manager }">
        <button v-for="tab in tabs" :key="tab.key" :aria-pressed="view === tab.key" @click="changeTab(tab.key)">
          {{ tab.label }}<span v-if="view === tab.key && !loading && !failed" class="count">{{ total }}</span>
        </button>
      </nav>
      <div class="search-info">
        <span>{{ scopeText }}</span>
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
        <el-input v-model.trim="filters.elderName" maxlength="50" placeholder="长者姓名" aria-label="长者姓名" clearable />
        <el-input v-if="manager" v-model.trim="filters.assigneeName" maxlength="50" placeholder="护理员姓名" aria-label="护理员姓名" clearable />
        <div class="buttons">
          <el-button type="primary" icon="Search" native-type="submit">查询</el-button>
          <el-button @click="changeTab(view)">重置</el-button>
        </div>
      </form>
      <p v-if="view === 'incoming'" class="hint">接班前请核对长者、护理项目和计划时间。确认后由你负责。</p>
      <p v-if="view === 'reminders'" class="hint">仅列出未完成的超时任务和已记录的执行异常。</p>
      <section v-loading="loading" class="tasks" aria-label="护理任务列表">
        <el-empty v-if="!rows.length && !loading" :description="failed ? '护理任务加载失败' : '没有符合条件的护理任务'">
          <el-button v-if="failed" @click="load()">重新加载</el-button>
          <el-button v-else-if="applied.day" type="primary" plain @click="allDays">查看全部日期</el-button>
        </el-empty>
        <div v-if="rows.length" class="headings" aria-hidden="true">
          <span>计划时间</span><span>护理项目 / 长者</span><span>执行状态</span><span>负责人 / 班次</span><span>操作</span>
        </div>
        <article v-for="row in rows" :key="row.id" :class="{ overdue: row.overdue, abnormal: row.status === 2 }">
          <div class="time">
            <strong><time :datetime="row.scheduledAt">{{ clock(row.scheduledAt) }}</time></strong>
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
            <span v-if="!row.assigneeId" :class="{ unassigned: row.status === 0 }">未分配</span>
            <span v-else>{{ row.mine ? '本人负责' : row.assigneeName || '姓名未知' }}</span>
            <small v-if="row.pendingToId" class="pending">{{ row.incoming ? '待我接班' : '待 ' + row.pendingName + ' 确认' }}</small>
            <small v-else>{{ shifts[row.shiftNo] }}</small>
          </div>
          <div class="actions">
            <el-button v-for="(action, index) in actions(row)" :key="action" type="primary"
              :link="index > 0" :plain="action === 'assign' && index === 0" @click="openTask(row, action)">
              {{ action === 'assign' && row.assigneeId ? '转派' : labels[action] }}
            </el-button>
            <el-button link @click="openTask(row, 'detail')">详情</el-button>
          </div>
        </article>
      </section>
      <el-pagination v-if="total > 10" layout="prev, pager, next" :pager-count="5" :total="total"
        :page-size="10" :current-page="pageNum" @current-change="load" />
    </section>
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
.board {
  container-type: inline-size;
  --task-columns: 112px minmax(140px, 1.5fr) minmax(116px, 1fr) minmax(122px, 1.1fr) minmax(238px, 1.3fr);
  color: var(--qx-ink);
  font-size: 14px;
  font-variant-numeric: tabular-nums;
}
.toolbar, .buttons, .actions, .tabs, .search-info, .alerts {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}
.toolbar, .search-info { justify-content: space-between; }
.toolbar { margin-bottom: 18px; }
h1 { margin: 0; font-weight: 650; font-size: 23px; }
.toolbar p, .search-info, .hint, small { color: var(--qx-muted); font-size: 13px; }
.toolbar p { margin: 6px 0 0; }
.buttons :deep(.el-button + .el-button), .actions :deep(.el-button + .el-button) { margin-left: 0; }
.alerts { gap: 4px; margin-right: 8px; color: var(--qx-accent); line-height: 34px; }
.alerts:hover { text-decoration: underline; }
.summary { margin-bottom: 14px; overflow-wrap: anywhere; }
.issue, .hint { margin: 8px 0; line-height: 1.6; }
.issue { color: var(--el-color-danger); }
.task-list {
  background: var(--qx-surface);
  box-shadow: var(--qx-shadow);
  border: 1px solid var(--qx-border);
  border-radius: 16px;
  padding: 0 20px;
}
.tabs { gap: 0 clamp(18px, 2.5vw, 36px); border-bottom: 1px solid var(--qx-border); }
.tabs button, .toggle {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  justify-content: center;
  font: inherit;
  color: inherit;
  cursor: pointer;
  background: transparent;
  border: 0;
  padding: 0;
  min-height: 42px;
}
.tabs button { color: var(--qx-muted); min-height: 56px; border-bottom: 3px solid transparent; }
.tabs button:hover, .toggle { color: var(--qx-accent); }
.tabs button[aria-pressed="true"] { border-color: currentColor; color: var(--qx-accent); font-weight: 600; }
.count { font-size: 12px; line-height: 20px; min-width: 22px; padding: 0 6px; border-radius: 10px; background: var(--qx-tint); }
.search-info { display: none; overflow-wrap: anywhere; }
.filters { display: flex; gap: 10px; align-items: center; padding: 16px 0; }
.filters > :deep(.el-select), .filters > :deep(.el-input) { flex: 1; min-width: 0; width: 100%; }
.filters > :deep(.el-date-editor) { flex: 1.25; min-width: 0; width: 100%; }
.task-list > .hint { margin: 0 0 12px; }
.tasks { min-height: 100px; }
.headings, article {
  display: grid;
  align-items: center;
  grid-template-columns: var(--task-columns);
  gap: 14px;
  padding: 15px 14px;
  overflow-wrap: anywhere;
}
.headings { background: var(--el-fill-color-light); border-radius: 9px; color: var(--qx-muted); font-size: 13px; padding-block: 11px; }
.headings span:last-child { text-align: right; }
article { position: relative; }
article + article { border-top: 1px solid var(--qx-border); }
article:hover { background: var(--el-fill-color-extra-light); }
article.overdue::before, article.abnormal::before {
  content: '';
  position: absolute;
  inset: 14px auto 14px 0;
  width: 3px;
  background: var(--el-color-danger);
  border-radius: 4px;
}
strong { font-size: 15px; font-weight: 600; }
.time strong { font-size: 20px; }
small { display: block; margin-top: 5px; line-height: 1.4; }
.overdue .time strong, .overdue .state small { color: var(--el-color-danger); }
.pending, .unassigned { color: var(--el-color-warning-dark-2); font-weight: 600; }
.unassigned { display: inline-flex; align-items: center; gap: 7px; }
.unassigned::before { content: ''; width: 7px; height: 7px; border-radius: 50%; background: var(--el-color-warning); }
.actions { justify-content: flex-end; column-gap: 14px; }
.actions :deep(.el-button:not(.is-link)) { padding-inline: 12px; }
.el-pagination { justify-content: center; padding: 16px 0; }
@container (max-width: 940px) {
  .filters { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .headings, article { grid-template-columns: 96px minmax(100px, 1fr) 110px 116px minmax(140px, 1fr); gap: 12px; padding-inline: 10px; }
  .actions { gap: 6px 10px; }
}
@container (max-width: 720px) {
  .toolbar { margin-bottom: 12px; }
  .toolbar .buttons { gap: 8px; }
  .toolbar .buttons :deep(.el-button) { margin: 0; }
  .task-list { padding: 0 12px; }
  .headings { display: none; }
  .tabs { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 4px; padding: 7px 0; }
  .tabs.supervisor { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .tabs button { min-height: 42px; font-size: 14px; border: 0; border-radius: 8px; }
  .tabs button[aria-pressed="true"] { background: var(--qx-tint); }
  .count { padding: 0; min-width: 0; }
  .search-info { display: flex; }
  .search-info > span { flex: 1; }
  .filters { display: none; }
  .filters.expanded { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); padding: 0 0 12px; }
  .filters .buttons { grid-column: 1/-1; }
  article { grid-template-columns: minmax(0, 1fr) minmax(104px, 38%); padding: 14px 6px 10px 12px; gap: 10px; border-top: 1px solid var(--qx-border); }
  .state, .owner { text-align: right; }
  .state { grid-area: 1 / 2; }
  .actions { grid-column: 1/-1; justify-content: flex-start; gap: 6px 14px; }
  .actions :deep(.el-button), .buttons :deep(.el-button), .filters :deep(.el-input__wrapper), .filters :deep(.el-select__wrapper) { min-height: 40px; padding-inline: 9px; }
  .actions :deep(.is-link) { padding: 0; }
}
</style>
