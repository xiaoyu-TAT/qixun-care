<template>
  <div class="app-container">
    <el-form v-show="showSearch" :model="query" :inline="true" @submit.prevent="search">
      <el-form-item label="设备名称">
        <el-input v-model.trim="query.deviceName" clearable placeholder="请输入设备名称" @keyup.enter="search" />
      </el-form-item>
      <el-form-item label="报警类型">
        <el-select v-model="query.type" clearable placeholder="全部类型" style="width: 136px">
          <el-option label="老人异常" :value="0" />
          <el-option label="设备异常" :value="1" />
        </el-select>
      </el-form-item>
      <el-form-item label="处理状态">
        <el-select v-model="query.status" :disabled="!!dutyFilter" clearable placeholder="全部状态" style="width: 130px">
          <el-option label="未处理" :value="0" />
          <el-option label="处理中" :value="2" />
          <el-option label="已完成" :value="1" />
        </el-select>
      </el-form-item>
      <el-form-item label="报警时间">
        <el-date-picker v-model="range" type="datetimerange" value-format="YYYY-MM-DD HH:mm:ss"
          start-placeholder="开始时间" end-placeholder="结束时间" range-separator="至"
          :default-time="[new Date(2000, 0, 1), new Date(2000, 0, 1, 23, 59, 59)]" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="search">搜索</el-button>
        <el-button icon="Refresh" @click="clear">重置</el-button>
      </el-form-item>
    </el-form>
    <div class="actions mb8">
      <el-radio-group :model-value="dutyFilter" @change="filterDuty">
        <el-radio-button label="">全部报警</el-radio-button>
        <el-radio-button label="mine">我的处理中</el-radio-button>
        <el-radio-button label="awaitingMe">待我接班</el-radio-button>
        <el-radio-button label="overdue">处理超时</el-radio-button>
      </el-radio-group>
      <el-tag v-if="query.seriesOf" closable @close="clear">同设备连续异常 · 相邻上报间隔不超过 30 分钟</el-tag>
      <el-tag v-if="query.id" type="warning" closable @close="clear">仅查看报警 #{{ query.id }}</el-tag>
      <span class="live" :class="{ connected: alertsConnected }">{{ alertsConnected ? '实时通知已连接' : '实时通知连接中，可手动刷新' }}</span>
      <span v-if="lastSuccess">上次查询成功 {{ parseTime(lastSuccess) }}</span>
      <el-switch v-if="voiceSupported" v-model="voiceEnabled" active-text="语音提醒" @change="saveVoice" />
      <el-button link type="primary" icon="DataAnalysis" @click="stats = true">响应统计</el-button>
      <el-button v-hasPermi="['nursing:alertData:retry']" link type="primary" icon="Message"
        @click="failures = true">补发提醒</el-button>
      <right-toolbar v-model:showSearch="showSearch" @queryTable="refresh" />
    </div>
    <ResponseStats v-if="stats" @closed="stats = false" />
    <DeliveryFailures v-if="failures" @closed="failures = false" />
    <el-alert v-if="loadFailed" class="mb8" type="error" show-icon :closable="false"
      :title="lastSuccess ? '报警刷新失败，当前显示上次查询结果。' : '报警查询失败，暂时无法确认是否有报警。'">
      <el-button type="primary" link :loading="loading" @click="refresh">重新查询</el-button>
    </el-alert>
    <el-table v-loading="loading" :data="rows" row-key="id"
      :empty-text="loadFailed ? '查询失败，请重试' : loading ? '正在查询' : lastSuccess ? '没有符合条件的报警记录' : '请点击搜索查询报警'">
      <el-table-column label="报警时间" width="170">
        <template #default="{ row }">{{ parseTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="报警类型" width="105">
        <template #default="{ row }">
          <el-tag :type="row.type === 0 ? 'warning' : 'info'">{{ row.type === 0 ? '老人异常' : '设备异常' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="设备 / 位置" min-width="155" show-overflow-tooltip>
        <template #default="{ row }">
          <div>{{ row.deviceName }}</div>
          <small>{{ row.accessLocation.replaceAll(',', ' / ') }}</small>
        </template>
      </el-table-column>
      <el-table-column label="报警原因" min-width="205" show-overflow-tooltip>
        <template #default="{ row }">
          <div>{{ row.alertRuleName }}</div>
          <small>{{ row.alertReason }}</small>
        </template>
      </el-table-column>
      <el-table-column label="上报值" min-width="100" show-overflow-tooltip>
        <template #default="{ row }">{{ valueOf(row) }}</template>
      </el-table-column>
      <el-table-column label="处理状态" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="states[row.status].type">{{ states[row.status].label }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="负责人 / 处理时长" min-width="150">
        <template #default="{ row }">
          <div v-if="row.status === 2">
            {{ row.ownedByMe ? '本人' : '其他员工' }}
            <el-tag v-if="row.handoverPending" size="small" type="warning">{{ row.awaitingMe ? '待我接班' : '交班中' }}</el-tag>
          </div>
          <div v-if="row.status === 1">{{ row.processorName }}</div>
          <small>{{ elapsed(row) }}</small>
          <el-tag v-if="row.overdue" size="small" type="danger">处理超时</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" align="center" width="205" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="show(row, false)">{{ row.status === 2 ? '值班详情' : '查看' }}</el-button>
          <el-button v-if="!query.seriesOf" link type="primary" @click="series(row.id)">同组</el-button>
          <el-button v-if="canAct(row)" v-hasPermi="['nursing:alertData:handle']" link type="primary" @click="show(row, true)">
            {{ row.status === 0 ? '接单' : '处理' }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>
    <pagination v-if="total > 0" v-model:page="query.pageNum" v-model:limit="query.pageSize" :total="total" @pagination="refresh" />
    <el-dialog v-if="selected" :model-value="true" :title="claiming ? '确认接单' : handling ? '处理报警' : '报警详情'" append-to-body
      width="min(620px, 94vw)" :close-on-click-modal="false" @close="closeDialog">
      <el-descriptions :column="2" border>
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
      <p v-if="claiming">接单后，这条报警将由你负责处理并提交结果。</p>
      <el-form v-else-if="handling" class="resolution" label-position="top" :model="form" ref="editor">
        <el-form-item label="处理结果" prop="processingResult" :rules="{ required: true, whitespace: true, message: '请填写处理结果' }">
          <el-input type="textarea" v-model.trim="form.processingResult" :rows="4" maxlength="500" show-word-limit
            placeholder="请记录核实情况和已采取的措施" />
        </el-form-item>
      </el-form>
      <DutyPanel v-else :key="dialogSerial" :record="selected" @changed="dutyChanged" />
      <template #footer>
        <el-button v-if="handling" type="primary" :loading="saving" @click="submit">{{ claiming ? '确认接单' : '确认处理' }}</el-button>
        <el-button :disabled="saving" @click="closeDialog">{{ handling ? '取消' : '关闭' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="AlertData">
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
.actions { display: flex; flex-wrap: wrap; align-items: center; gap: 14px; font-size: 13px; }
.live { color: var(--el-text-color-secondary); }
.live::before { content: ''; display: inline-block; width: 7px; height: 7px; margin-right: 7px; border-radius: 50%; background: var(--el-color-warning); }
.live.connected::before { background: var(--el-color-success); }
small { color: var(--el-text-color-secondary); }
.resolution { margin-top: 18px; }
</style>
