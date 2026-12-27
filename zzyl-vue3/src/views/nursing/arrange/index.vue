<template>
  <main class="app-container qx-workspace folio board">
    <FolioHead title="护理工作台" scene="reeds">
      <p>
        <span>{{ applied.day ? applied.day.replace('-', ' 年 ').replace('-', ' 月 ') + ' 日' : '全部日期' }}</span>
        <span>{{ manager ? '全员护理任务' : '本人负责及待接班任务' }} · 北京时间</span>
      </p>
    </FolioHead>
    <section class="task-list">
      <div class="page-actions">
        <nav aria-label="护理任务范围" class="tabs" :class="{ supervisor: manager }">
          <button v-for="tab in tabs" :key="tab.key" :aria-pressed="view === tab.key" @click="changeTab(tab.key)">
            {{ tab.label }}<span v-if="view === tab.key && !loading && !failed" class="count">{{ total }}</span>
          </button>
        </nav>
        <div class="buttons controls">
          <router-link v-if="canSeeAlerts" class="alerts" to="/iot/alertData"><el-icon><Bell /></el-icon>报警记录</router-link>
          <el-button text icon="Refresh" :loading="loading" @click="reload()">刷新</el-button>
          <el-button v-if="manager" text icon="Calendar" :disabled="generating" @click="openRotation">值班与轮班</el-button>
          <el-button v-if="manager" type="primary" icon="Plus" :loading="generating" @click="generate">补排今日任务</el-button>
        </div>
      </div>
      <div class="search-info">
        <span>{{ scopeText }}</span>
        <button class="toggle" :aria-expanded="filtersOpen" @click="filtersOpen = !filtersOpen">
          <el-icon><Filter /></el-icon>{{ filtersOpen ? '收起筛选' : '筛选' }}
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
          <el-button type="primary" link icon="Search" native-type="submit">查询</el-button>
          <el-button link @click="changeTab(view)">重置</el-button>
        </div>
      </form>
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
      <p v-if="view === 'incoming'" class="hint">接班前请核对长者、护理项目和计划时间。确认后由你负责。</p>
      <p v-if="view === 'reminders'" class="hint">仅列出未完成的超时任务和已记录的执行异常。</p>
      <section v-loading="loading" class="tasks" aria-label="护理任务列表">
        <el-empty v-if="!rows.length && !loading" :description="failed ? '护理任务加载失败' : '没有符合条件的护理任务'">
          <el-button v-if="failed" @click="load()">重新加载</el-button>
          <el-button v-else-if="applied.day" type="primary" plain @click="allDays">查看全部日期</el-button>
        </el-empty>
        <div v-if="rows.length" class="headings" aria-hidden="true">
          <span>计划时间</span><span>长者与护理项目</span><span>床位</span>
          <span>执行状态</span><span>负责人 / 班次</span><span>操作</span>
        </div>
        <article v-for="row in rows" :key="row.id" :class="{ overdue: row.overdue }" :data-state="statusTypes[row.status]">
          <div class="time">
            <time :datetime="row.scheduledAt">{{ clock(row.scheduledAt) }}</time>
            <small v-if="applied.day !== date(row.scheduledAt)">{{ date(row.scheduledAt) }}</small>
          </div>
          <div class="resident">
            <strong>{{ row.elderName }}</strong>
            <span>{{ row.projectName }}</span>
          </div>
          <div class="bed">{{ row.bedNumber }} 床</div>
          <div class="state">
            <strong>
              <el-icon v-if="row.overdue || row.status === 2"><Warning /></el-icon>
              <el-icon v-else-if="row.status === 1"><CircleCheck /></el-icon>
              {{ row.overdue ? '已超时' : statuses[row.status] }}
            </strong>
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
            <el-button v-for="(action, index) in actions(row)" :key="action" link
              :class="{ lead: index === 0 }" @click="openTask(row, action)">
              {{ action === 'assign' && row.assigneeId ? '转派' : labels[action] }}
            </el-button>
            <el-button link @click="openTask(row, 'detail')">详情</el-button>
          </div>
        </article>
      </section>
      <el-pagination v-if="total > 10" layout="total, prev, pager, next" :pager-count="5" :total="total"
        :page-size="10" :current-page="pageNum" @current-change="load" />
    </section>
    <RotationDialog v-if="manager && rotationOpen" :initial-day="applied.day" @close="rotationOpen = false" />
    <CareDialog v-if="selected" :row="selected.row" :mode="selected.mode"
      @close="closeTask" @saved="closeTask" />
  </main>
</template>

<script setup name="Arrange">
import FolioHead from '@/components/FolioHead/index.vue'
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
  --done: #506649;
  line-height: 1.5;
}
html.dark .board { --done: #b1caa8; }
.buttons, .actions, .tabs, .search-info, .alerts {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}
.buttons :deep(.el-button + .el-button), .actions :deep(.el-button + .el-button) { margin: 0; }
.alerts, .buttons :deep(.is-link) { color: var(--secondary); min-height: 36px; padding: 0 6px; }
.alerts { gap: 6px; margin-right: 4px; font-weight: 500; }
.alerts .el-icon { font-size: 17px; }
.alerts:hover, .buttons :deep(.is-link:hover) { color: var(--brand); }
.task-list {
  padding-bottom: 12px;
}
.folio-head p { display: flex; gap: 4px 15px; flex-wrap: wrap; }
.controls { gap: 6px; }
.controls .el-button.is-text { padding-inline: 8px; color: var(--secondary); }
.controls .el-button--primary { margin-left: 6px; }
.tabs { gap: 0 clamp(16px, 2.1cqi, 35px); }
.toggle {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  border: 0;
  background: transparent;
  min-height: 36px;
  font: inherit;
  color: var(--brand);
  cursor: pointer;
}
.count { font: 500 14px/1 var(--figure); }
.summary { min-width: 0; padding: 0 0 17px; overflow-wrap: anywhere; }
.summary :deep(.el-alert) {
  --el-alert-padding: 0;
  --el-alert-bg-color: transparent;
  --el-color-success: var(--secondary);
  --el-color-warning: var(--negative);
  border-radius: 0;
}
.summary :deep(.el-alert__icon) { font-size: 16px; width: 16px; }
.summary :deep(.el-alert--success .el-alert__icon) { color: var(--done); }
.summary :deep(.el-alert__title .summary) { column-gap: 12px; }
.summary :deep(.el-alert__title strong) { font-weight: 500; }
.summary :deep(.el-alert__title span) { color: inherit; }
.summary :deep(.el-alert__close-btn) { top: 4px; right: 2px; }
.summary :deep(.el-alert:has(.el-alert__close-btn)) { padding-right: 28px; }
.issue, .hint { margin: 0; line-height: 1.6; font-size: 13px; color: var(--secondary); }
.issue, .summary .hint:not(:only-child) { color: var(--negative); }
.search-info { display: none; overflow-wrap: anywhere; }
.filters { display: flex; gap: clamp(16px, 2.5cqi, 48px); align-items: center; padding: 12px 0 20px; }
.filters > :deep(.el-select), .filters > :deep(.el-input) { flex: 1; min-width: 0; width: 100%; }
.filters > :deep(.el-date-editor) { flex: 1.16; height: auto; }
.filters .buttons { flex: none; }
.task-list > .hint { margin-bottom: 12px; }

.tasks {
  --axis: clamp(94px, 9cqi, 120px);
  --indent: calc(var(--axis) + 27px);
  --edge: 10px;
  --hairline: color-mix(in srgb, var(--brand) 24%, var(--rule));
  min-height: 100px;
}
.headings, article {
  display: grid;
  grid-template-columns: calc(var(--indent) - 14px) minmax(165px, 1.4fr) .83fr 1fr 1.12fr minmax(236px, 1.4fr);
  column-gap: 14px;
  align-items: center;
  padding-inline: var(--edge);
  overflow-wrap: anywhere;
}
.headings {
  padding-block: 10px;
  color: var(--secondary);
  border-block: 1px solid var(--line);
  font-size: 13px;
  font-weight: 500;
}
.headings span:last-child { text-align: right; }
article { position: relative; padding-block: 13px; --tone: var(--secondary); --center: var(--paper); }
article[data-state="success"] { --tone: var(--done); --center: var(--done); }
article[data-state="info"] { --tone: var(--secondary); }
article.overdue, article[data-state="danger"] { --tone: var(--negative); --center: var(--negative); }
article.overdue { background: linear-gradient(90deg, color-mix(in srgb, var(--negative) 6%, transparent), transparent 76%); }
article:hover, article:focus-within { background: color-mix(in srgb, var(--brand) 4%, var(--paper)); }
article::before, article + article::after { content: ''; position: absolute; }
article::before {
  left: calc(var(--edge) + var(--axis));
  inset-block: 0;
  width: 1px;
  background: var(--hairline);
}
article + article::after { inset: 0 var(--edge) auto calc(var(--edge) + var(--indent)); border-top: 1px solid var(--rule); }
.time { position: relative; font-family: var(--figure); }
.time::after {
  content: '';
  position: absolute;
  left: calc(var(--axis) - 4px);
  top: 50%;
  transform: translateY(-50%);
  width: 9px;
  height: 9px;
  border-radius: 50%;
  background: var(--center);
  border: 1px solid var(--tone);
}
.overdue .time::after { box-shadow: 0 0 0 4px color-mix(in srgb, var(--negative) 11%, var(--paper)); }
time { display: block; font: 400 25px/1.25 var(--numerals); font-variant-numeric: tabular-nums lining-nums; }
small { display: block; margin-top: 3px; color: var(--secondary); font-size: 13px; }
.resident { display: flex; align-items: baseline; flex-wrap: wrap; gap: 3px 18px; }
.resident strong { font-size: 16px; font-weight: 600; min-width: 3em; }
.resident span { font-size: 15px; }
.bed { font-size: 14px; }
.owner { font-weight: 450; }
.owner small { font-weight: 400; }
.state strong { display: flex; align-items: center; gap: 5px; font-weight: 500; color: var(--tone); }
.overdue time, .overdue .state small { color: var(--negative); }
.pending, .unassigned { color: var(--brand); }
.actions { justify-content: flex-end; gap: 5px 14px; }
.actions :deep(.el-button) { min-height: 34px; padding: 0 2px; border: 0; color: var(--secondary); }
.actions :deep(.lead) { color: var(--brand); font-weight: 600; }
.actions :deep(.el-button:hover) { color: var(--brand); text-decoration: underline; text-underline-offset: 4px; }
.el-pagination { justify-content: flex-end; flex-wrap: wrap; padding: 14px 0 2px; border-top: 1px solid var(--rule); }
.el-pagination :deep(.el-pager li.is-active) { color: var(--brand); background: var(--qx-tint); border-radius: 5px; }

@container (max-width: 1060px) {
  .board .page-actions { column-gap: 8px; }
  .tabs { gap: 0 16px; }
  .page-actions .buttons { gap: 3px; }
}
@container (max-width: 960px) {
  .resident { flex-direction: column; }
  .filters { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .tasks { --axis: 96px; --indent: 116px; --edge: 8px; }
  .headings, article { grid-template-columns: 106px 1.1fr 1fr 100px 100px minmax(150px, 1.8fr); column-gap: 10px; }
  time { font-size: 20px; }
  .actions { gap: 0 9px; }
}
@container (max-width: 750px) {
  .buttons { gap: 8px; }
  .buttons :deep(.el-button), .filters :deep(.el-input__wrapper), .filters :deep(.el-select__wrapper) { min-height: 40px; padding-inline: 9px; }
  .tabs { display: grid; width: 100%; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 8px; }
  .tabs.supervisor { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .board .page-actions .tabs button { min-height: 42px; gap: 5px; font-size: 14px; }
  .count { font-size: 13px; }
  .summary { width: 100%; border-top: 1px solid var(--rule); }
  .summary { padding: 9px 0 14px; }
  .search-info { display: flex; justify-content: space-between; padding-block: 5px; font-size: 13px; color: var(--secondary); border-bottom: 1px solid var(--rule); }
  .search-info > span { flex: 1; }
  .toggle { padding: 0 4px; }
  .filters { display: none; }
  .filters.expanded { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); padding: 12px 0; }
  .filters .buttons { grid-column: 1/-1; }
  .headings { display: none; }
  .tasks { --axis: 82px; --indent: 100px; --edge: 0px; }
  article { grid-template-columns: calc(var(--indent) - 8px) minmax(0, 1fr) minmax(86px, .85fr); gap: 8px; align-items: start; padding-block: 16px 9px; }
  .time { grid-area: 1 / 1 / 3 / 2; }
  time { font-size: 18px; }
  .time::after { top: 11px; }
  .time small { font-size: 12px; }
  .resident { grid-area: 1 / 2; }
  .bed { grid-area: 2 / 2; color: var(--secondary); }
  .state strong { justify-content: flex-end; }
  .state { grid-area: 1 / 3; text-align: right; }
  .owner { grid-area: 2 / 3; text-align: right; }
  .actions { grid-column: 2 / -1; justify-content: flex-start; gap: 4px 11px; }
  .actions :deep(.el-button) { min-height: 38px; }
  .el-pagination { justify-content: center; }
}
@container (max-width: 620px) {
  .folio-head p { flex-direction: column; gap: 0; }
  .folio-head p span:last-child { max-width: 52cqi; }
}
@container (max-width: 508px) {
  .page-actions .buttons:has(.el-button--primary) { display: grid; width: 100%; grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .page-actions .buttons > :last-child:nth-child(3) { grid-column: 1 / -1; }
  .summary :deep(.el-alert__title strong) { flex-basis: 100%; }
  .el-pagination :deep(.el-pagination__total) { display: none; }
}
@container (max-width: 345px) {
  .tabs.supervisor { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .tasks { --axis: 62px; --indent: 77px; }
  .time small { max-width: 56px; }
  .actions { gap: 0 6px; }
  .filters.expanded { grid-template-columns: minmax(0, 1fr); }
}
</style>
