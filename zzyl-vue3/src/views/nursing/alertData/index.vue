<template>
  <div class="app-container alerts">
    <FolioHead title="报警记录" scene="reeds">
      <p class="live" :class="{ connected: alertsConnected }" role="status">
        {{ alertsConnected ? '实时通知已连接' : '实时通知连接中，可手动刷新' }}
      </p>
    </FolioHead>
    <div class="page-actions">
      <el-radio-group :model-value="dutyFilter" aria-label="报警范围" @change="filterDuty">
        <el-radio-button value="">全部报警</el-radio-button>
        <el-radio-button value="mine">我在处理</el-radio-button>
        <el-radio-button value="awaitingMe">待我接班</el-radio-button>
        <el-radio-button value="overdue">处理超时</el-radio-button>
      </el-radio-group>
      <div class="tools">
        <el-switch v-if="voiceSupported" v-model="voiceEnabled" active-text="语音提醒" @change="saveVoice" />
        <el-button text icon="DataAnalysis" @click="stats = true">响应统计</el-button>
        <el-button v-hasPermi="['nursing:alertData:retry']" text icon="Message" @click="failures = true">补发提醒</el-button>
        <right-toolbar v-model:showSearch="showSearch" @queryTable="refresh" />
      </div>
    </div>
    <el-form v-show="showSearch" class="filters" :model="query" label-position="top" @submit.prevent="search">
      <el-form-item label="设备名称">
        <el-input v-model.trim="query.deviceName" clearable placeholder="设备名称关键词" @keyup.enter="search" />
      </el-form-item>
      <el-form-item label="报警类型">
        <el-select v-model="query.type" clearable placeholder="全部类型">
          <el-option label="老人异常" :value="0" />
          <el-option label="设备异常" :value="1" />
        </el-select>
      </el-form-item>
      <el-form-item label="处理状态">
        <el-select v-model="query.status" :disabled="!!dutyFilter" clearable placeholder="全部状态">
          <el-option label="未处理" :value="0" />
          <el-option label="处理中" :value="2" />
          <el-option label="已完成" :value="1" />
        </el-select>
      </el-form-item>
      <el-form-item label="报警时间" class="range">
        <el-date-picker v-model="range" type="datetimerange" value-format="YYYY-MM-DD HH:mm:ss"
          start-placeholder="开始时间" end-placeholder="结束时间" range-separator="至"
          :default-time="[new Date(2000, 0, 1), new Date(2000, 0, 1, 23, 59, 59)]" />
      </el-form-item>
      <el-form-item class="filter-actions">
        <el-button type="primary" link icon="Search" @click="search">查询</el-button>
        <el-button link @click="clear">重置</el-button>
      </el-form-item>
    </el-form>
    <div v-if="query.seriesOf || query.id || lastSuccess" class="actions">
      <el-tag v-if="query.seriesOf" closable @close="clear">同一设备连续异常，相邻上报间隔不超过 30 分钟</el-tag>
      <el-tag v-if="query.id" type="warning" closable @close="clear">仅查看报警 #{{ query.id }}</el-tag>
      <span v-if="lastSuccess" class="updated">上次查询成功 {{ parseTime(lastSuccess) }}</span>
    </div>
    <ResponseStats v-if="stats" @closed="stats = false" />
    <DeliveryFailures v-if="failures" @closed="failures = false" />
    <el-alert v-if="loadFailed" class="mb8" type="error" show-icon :closable="false"
      :title="lastSuccess ? '报警刷新失败，当前显示上次查询结果。' : '报警查询失败，暂时无法确认是否有报警。'">
      <el-button type="primary" link :loading="loading" @click="refresh">重新查询</el-button>
    </el-alert>
    <el-table v-loading="loading" :data="rows" row-key="id"
      :empty-text="loadFailed ? '查询失败，请重试' : loading ? '正在查询' : lastSuccess ? '没有符合条件的报警记录' : '筛选条件已更改，请重新查询'">
      <el-table-column label="报警时间" width="118">
        <template #default="{ row }">
          <strong class="time">{{ parseTime(row.createTime, '{h}:{i}:{s}') }}</strong>
          <small>{{ parseTime(row.createTime, '{y}-{m}-{d}') }}</small>
        </template>
      </el-table-column>
      <el-table-column label="报警类型" width="100">
        <template #default="{ row }">
          <span :class="{ personal: row.type === 0 }">{{ row.type === 0 ? '老人异常' : '设备异常' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="设备 / 位置" min-width="136" show-overflow-tooltip>
        <template #default="{ row }">
          <strong>{{ row.deviceName }}</strong>
          <small>{{ row.accessLocation.replaceAll(',', ' / ') }}</small>
        </template>
      </el-table-column>
      <el-table-column label="报警原因" min-width="172" show-overflow-tooltip>
        <template #default="{ row }">
          <strong>{{ row.alertRuleName }}</strong>
          <small>{{ row.alertReason }}</small>
        </template>
      </el-table-column>
      <el-table-column label="上报值" min-width="86" show-overflow-tooltip>
        <template #default="{ row }">{{ valueOf(row) }}</template>
      </el-table-column>
      <el-table-column label="处理状态" width="94" align="center">
        <template #default="{ row }">
          <span class="state" :class="states[row.status].type">{{ states[row.status].label }}</span>
          <small v-if="row.overdue" class="overdue">处理超时</small>
        </template>
      </el-table-column>
      <el-table-column label="负责人 / 处理时长" min-width="144">
        <template #default="{ row }">
          <div v-if="row.status === 2">
            {{ row.ownedByMe ? '本人' : '其他员工' }}
            <el-tag v-if="row.handoverPending" size="small" type="warning">{{ row.awaitingMe ? '待我接班' : '交班中' }}</el-tag>
          </div>
          <div v-if="row.status === 1">{{ row.processorName }}</div>
          <small>{{ elapsed(row) }}</small>
        </template>
      </el-table-column>
      <el-table-column label="操作" align="right" width="186" fixed="right">
        <template #default="{ row }">
          <div class="row-actions">
            <el-button v-if="canAct(row)" v-hasPermi="['nursing:alertData:handle']" type="primary" link class="primary-action" @click="show(row, true)">
              {{ row.status === 0 ? '接单' : '处理' }}
            </el-button>
            <el-button link type="primary" @click="show(row, false)">{{ row.status === 2 ? '值班详情' : '详情' }}</el-button>
            <el-button v-if="!query.seriesOf" link @click="series(row.id)">同组</el-button>
          </div>
        </template>
      </el-table-column>
    </el-table>
    <pagination v-if="total > 0" v-model:page="query.pageNum" v-model:limit="query.pageSize" :total="total" @pagination="refresh" />
    <el-dialog v-if="selected" :model-value="true" :title="claiming ? '确认接单' : handling ? '处理报警' : '报警详情'" append-to-body
      width="min(620px, 94vw)" :close-on-click-modal="false" @close="closeDialog">
      <el-descriptions class="alert-facts" :column="2" border>
        <el-descriptions-item label="报警规则" :span="2">{{ selected.alertRuleName }}</el-descriptions-item>
        <el-descriptions-item label="设备">{{ selected.deviceName }}</el-descriptions-item>
        <el-descriptions-item label="接入位置">{{ selected.accessLocation.replaceAll(',', ' / ') }}</el-descriptions-item>
        <el-descriptions-item :label="selected.alertRuleId === 0 ? '检查时间' : '上报时间'">{{ parseTime(selected.alarmTime) }}</el-descriptions-item>
        <el-descriptions-item :label="selected.alertRuleId === 0 ? '上报状态' : '上报值'">{{ valueOf(selected) }}</el-descriptions-item>
        <el-descriptions-item label="报警原因" :span="2">{{ selected.alertReason }}</el-descriptions-item>
        <el-descriptions-item label="处理状态">{{ states[selected.status].label }}</el-descriptions-item>
        <el-descriptions-item v-if="selected.claimedAt" label="首次接单人">
          {{ selected.claimedByMe ? '本人' : '其他员工' }}
        </el-descriptions-item>
        <el-descriptions-item v-if="selected.claimedAt" label="接单时间" :span="2">{{ parseTime(selected.claimedAt) }}</el-descriptions-item>
        <el-descriptions-item v-if="selected.claimedAt" label="处理时长">{{ elapsed(selected) }}</el-descriptions-item>
        <el-descriptions-item v-if="selected.status === 2 && selected.followDueAt" label="跟进时限">
          {{ parseTime(selected.followDueAt) }}
        </el-descriptions-item>
        <template v-if="selected.status === 1">
          <el-descriptions-item label="处理人">{{ selected.processorName }}</el-descriptions-item>
          <el-descriptions-item label="处理时间">{{ parseTime(selected.processingTime) }}</el-descriptions-item>
          <el-descriptions-item label="处理结果" :span="2">{{ selected.processingResult }}</el-descriptions-item>
        </template>
      </el-descriptions>
      <p v-if="claiming">接单后由你负责处理并提交结果。</p>
      <el-form v-else-if="handling" class="resolution" label-position="top" :model="form" ref="editor">
        <el-form-item label="处理结果" prop="processingResult" :rules="{ required: true, whitespace: true, message: '请填写处理结果' }">
          <el-input type="textarea" v-model.trim="form.processingResult" :rows="4" maxlength="500" show-word-limit
            placeholder="请记录核实情况和已采取的措施" />
        </el-form-item>
      </el-form>
      <DutyPanel v-else :key="dialogSerial" :record="selected" @changed="dutyChanged" />
      <template #footer>
        <el-button :disabled="saving" @click="closeDialog">{{ handling ? '取消' : '关闭' }}</el-button>
        <el-button v-if="handling" type="primary" :loading="saving" @click="submit">{{ claiming ? '确认接单' : '提交处理结果' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="AlertData">
import FolioHead from '@/components/FolioHead/index.vue'
import { computed, getCurrentInstance, onActivated, onBeforeUnmount, onDeactivated, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { claimAlert, resolveAlert } from '@/api/nursing/alert'
import { alertsConnected, voiceEnabled } from '@/composables/useAlertSocket'
import { useAlertList } from './useAlertList'
import { displayValue } from '../iot/readings'
import { duration } from './response'
import DutyPanel from './DutyPanel.vue'
import ResponseStats from './ResponseStats.vue'
import DeliveryFailures from './DeliveryFailures.vue'

const { proxy } = getCurrentInstance()
const route = useRoute()
const router = useRouter()
const showSearch = ref(true)
const stats = ref(false)
const failures = ref(false)
const selected = ref(null)
const range = ref([])
const dialogSerial = ref(0)
const handling = ref(false)
const claiming = computed(() => handling.value && selected.value?.status === 0)
const states = {
  0: { label: '未处理', type: 'danger' },
  2: { label: '处理中', type: 'warning' },
  1: { label: '已完成', type: 'success' }
}
const saving = ref(false)
const editor = ref()
const form = reactive({ processingResult: '' })
const voiceSupported = 'speechSynthesis' in window
const { query, loading, rows, total, loadFailed, lastSuccess, refresh, search, reset, pushed, invalidate } = useAlertList(range)

const dutyFilter = computed(() => ['mine', 'awaitingMe', 'overdue'].find(key => query[key]) || '')

function elapsed(record) {
  return duration(record.handlingSeconds, record.handlingSeconds == null ? 0 : 1)
}

function valueOf(item) {
  return displayValue({ functionId: item.functionId, value: item.dataValue })
}

function saveVoice(enabled) {
  localStorage.setItem('zzyl:alert-voice', enabled ? '1' : '0')
}

function canAct(record) {
  return record.status === 0 || (record.status === 2 && (record.ownedByMe ?? record.claimedByMe) === true)
}

function show(record, edit) {
  if (query.id && String(record.id) !== String(query.id)) return
  if (edit && !canAct(record)) return
  // 同一条报警重新打开也属于新弹窗，旧校验和回包不能沿用。
  dialogSerial.value++
  selected.value = { ...record }
  handling.value = edit
  form.processingResult = ''
}

function closeDialog() {
  selected.value = null
  handling.value = false
  saving.value = false
  form.processingResult = ''
}

function clear() {
  filterDuty('')
}

function filterDuty(key) {
  changeView(key ? { [key]: true, status: 2 } : {})
}

function series(id) {
  changeView({ seriesOf: id })
}

function changeView(filters) {
  closeDialog()
  if (route.query.id || route.query.pending) router.replace({ path: route.path })
  reset(filters)
}

function dutyChanged(record, message) {
  if (selected.value !== record) return
  proxy.$modal.msgSuccess(message)
  closeDialog()
  refresh()
}

async function submit() {
  const record = selected.value
  if (!record || !handling.value || saving.value) return
  const isClaim = claiming.value
  saving.value = true
  try {
    if (isClaim) {
      await claimAlert(record.id)
    } else {
      if (!editor.value || !await editor.value.validate().catch(() => false) || selected.value !== record) return
      await resolveAlert(record.id, form.processingResult)
    }
    if (selected.value !== record) return
    proxy.$modal.msgSuccess(isClaim ? '已接单' : '报警已完成')
    closeDialog()
    await refresh()
  } catch {
    if (selected.value !== record) return
    // 接单冲突后重新核对归属，提交处理结果失败时保留草稿。
    if (isClaim) closeDialog()
    await refresh()
  } finally {
    if (selected.value === record) saving.value = false
  }
}

function focusAlert() {
  if (route.path !== '/iot/alertData') return
  const id = route.query.id
  if (selected.value && String(selected.value.id) !== String(id)) closeDialog()
  if (id) return reset({ id })
  if (route.query.pending) return reset({ status: route.query.pending === '1' ? 0 : undefined })
  if (query.id) return reset()
  search()
}

let active = false
function start() {
  if (active) return
  active = true
  window.addEventListener('zzyl:alert-change', pushed)
  focusAlert()
}

function stop() {
  active = false
  invalidate()
  stats.value = false
  failures.value = false
  closeDialog()
  window.removeEventListener('zzyl:alert-change', pushed)
}

watch([() => route.query.id, () => route.query.pending], () => { if (active) focusAlert() }, { flush: 'sync' })
onMounted(start)
onActivated(start)
onBeforeUnmount(stop)
onDeactivated(stop)
</script>

<style scoped>
.tools, .actions, .row-actions { display: flex; align-items: center; flex-wrap: wrap; gap: 12px; }
.updated, small { color: var(--qx-muted); font-size: 13px; }
.live::before {
  content: '';
  display: inline-block;
  width: 7px;
  height: 7px;
  margin: 0 6px 1px 0;
  border-radius: 50%;
  background: var(--el-color-warning);
}
.live.connected::before { background: var(--positive); }
.page-actions :deep(.el-radio-button__inner) {
  background: transparent; border: 0; color: var(--secondary); font-size: 15px;
  padding: 16px 0; border-radius: 0; box-shadow: none;
}
.page-actions :deep(.el-radio-group) { gap: 0 clamp(16px, 2cqi, 34px); }
.page-actions :deep(.el-radio-button__inner:hover) { color: var(--brand); }
.page-actions :deep(.el-radio-button.is-active .el-radio-button__inner) {
  box-shadow: none; background: transparent; color: var(--brand); font-weight: 600;
}
.page-actions :deep(.el-radio-button.is-active::after) {
  content: "";
  position: absolute;
  inset: auto 0 0;
  height: 2px;
  background: var(--brand);
}
.page-actions :deep(.el-radio-button:focus-within) { outline: 2px solid var(--brand); outline-offset: 2px; }
.tools > .el-button, .row-actions > .el-button { margin: 0; }
.filters {
  display: grid;
  grid-template-columns: minmax(128px, 1.25fr) repeat(2, minmax(115px, 1fr)) minmax(350px, 2.2fr) auto;
  gap: 14px 20px;
  align-items: end;
  margin-block: 16px;
}
.filters > .el-form-item { margin: 0; min-width: 0; }
.range :deep(.el-date-editor) { width: 100%; min-width: 0; }
.actions { margin: 14px 0; }
.updated { margin-left: auto; }
strong { font-weight: 550; color: var(--qx-ink); }
.time { font: 400 19px/1.3 var(--numerals); }
.state { display: inline-flex; align-items: center; gap: 6px; }
.state::before { content: ''; width: 6px; height: 6px; border-radius: 50%; background: currentColor; }
.state.danger { color: var(--negative); }
.state.success { color: var(--positive); }
.personal, .state.warning { color: var(--brand); }
small { display: block; line-height: 1.6; overflow: hidden; text-overflow: ellipsis; }
.overdue { margin-top: 4px; color: var(--negative); font-weight: 600; }
.row-actions { justify-content: flex-end; gap: 8px; }
.row-actions .primary-action { font-weight: 600; }
.alert-facts { overflow-wrap: anywhere; }
.resolution { margin-top: 18px; }
@container (max-width: 980px) {
  .filters { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .range { grid-column: span 2; }
}
@container (max-width: 600px) {
  .tools, .actions { gap: 8px; }
  .tools :deep(.el-button) { padding-inline: 9px; }
  .tools :deep(.el-button.is-circle) { padding: 0; }
  .filters { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .filters > :first-child, .range, .filter-actions { grid-column: 1/-1; }
  .range :deep(.el-range-input) { font-size: 12px; }
  .page-actions :deep(.el-radio-group) { width: 100%; justify-content: space-between; gap: 0 8px; }
  .page-actions :deep(.el-radio-button__inner) { padding-block: 12px; font-size: 14px; }
  .actions :deep(.el-tag) { height: auto; padding-block: 6px; white-space: normal; line-height: 1.5; }
  .updated { margin-left: 0; }
}
@media (max-width: 560px) {
  .alert-facts :deep(.el-descriptions__cell) { display: block; width: 100%; padding: 5px 10px !important; }
  .alert-facts :deep(tr) { display: grid; grid-template-columns: 7.4em minmax(0, 1fr); }
  .alert-facts :deep(.el-descriptions__table), .alert-facts :deep(tbody) { display: block; }
}
</style>
