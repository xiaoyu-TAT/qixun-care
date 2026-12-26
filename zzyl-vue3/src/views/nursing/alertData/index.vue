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
        <el-select v-model="query.status" clearable placeholder="全部状态" style="width: 130px">
          <el-option label="待处理" :value="0" />
          <el-option label="已处理" :value="1" />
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
      <el-tag v-if="query.id" type="warning" closable @close="clear">仅查看报警 #{{ query.id }}</el-tag>
      <span class="live" :class="{ connected: alertsConnected }">{{ alertsConnected ? '实时通知已连接' : '实时通知连接中，可手动刷新' }}</span>
      <el-switch v-if="voiceSupported" v-model="voiceEnabled" active-text="语音提醒" @change="saveVoice" />
      <right-toolbar v-model:showSearch="showSearch" @queryTable="refresh" />
    </div>
    <el-table v-loading="loading" :data="rows" row-key="id" empty-text="没有符合条件的报警记录">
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
          <el-tag :type="row.status === 0 ? 'danger' : 'success'">{{ row.status === 0 ? '待处理' : '已处理' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" align="center" width="135" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="show(row, false)">查看</el-button>
          <el-button v-if="!row.status" v-hasPermi="['nursing:alertData:handle']" link type="primary" @click="show(row, true)">处理</el-button>
        </template>
      </el-table-column>
    </el-table>
    <pagination v-show="total > 0" v-model:page="query.pageNum" v-model:limit="query.pageSize" :total="total" @pagination="refresh" />
    <el-dialog v-if="selected" :model-value="true" :title="handling ? '处理报警' : '报警详情'" append-to-body
      width="min(620px, 94vw)" :close-on-click-modal="false" @close="closeDialog">
      <el-descriptions :column="2" border>
        <el-descriptions-item label="报警规则" :span="2">{{ selected.alertRuleName }}</el-descriptions-item>
        <el-descriptions-item label="设备">{{ selected.deviceName }}</el-descriptions-item>
        <el-descriptions-item label="接入位置">{{ selected.accessLocation.replaceAll(',', ' / ') }}</el-descriptions-item>
        <el-descriptions-item :label="selected.alertRuleId === 0 ? '检查时间' : '上报时间'">{{ parseTime(selected.alarmTime) }}</el-descriptions-item>
        <el-descriptions-item :label="selected.alertRuleId === 0 ? '上报状态' : '上报值'">{{ valueOf(selected) }}</el-descriptions-item>
        <el-descriptions-item label="报警原因" :span="2">{{ selected.alertReason }}</el-descriptions-item>
        <template v-if="selected.status">
          <el-descriptions-item label="处理人">{{ selected.processorName }}</el-descriptions-item>
          <el-descriptions-item label="处理时间">{{ parseTime(selected.processingTime) }}</el-descriptions-item>
          <el-descriptions-item label="处理结果" :span="2">{{ selected.processingResult }}</el-descriptions-item>
        </template>
      </el-descriptions>
      <el-form v-if="handling" class="resolution" label-position="top" :model="form" ref="editor">
        <el-form-item label="处理结果" prop="processingResult" :rules="{ required: true, whitespace: true, message: '请填写处理结果' }">
          <el-input type="textarea" v-model.trim="form.processingResult" :rows="4" maxlength="500" show-word-limit
            placeholder="请记录核实情况和已采取的措施" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button v-if="handling" type="primary" :loading="saving" @click="submit">确认处理</el-button>
        <el-button :disabled="saving" @click="closeDialog">{{ handling ? '取消' : '关闭' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="AlertData">
import { getCurrentInstance, onActivated, onBeforeUnmount, onDeactivated, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { listAlerts, resolveAlert } from '@/api/nursing/alert'
import { alertsConnected, voiceEnabled } from '@/composables/useAlertSocket'
import { useMonitorList } from '../iot/useMonitorList'
import { displayValue } from '../iot/readings'

const { proxy } = getCurrentInstance()
const route = useRoute()
const router = useRouter()
const showSearch = ref(true)
const selected = ref(null)
const range = ref([])
const handling = ref(false)
const saving = ref(false)
const editor = ref()
const form = reactive({ processingResult: '' })
const voiceSupported = 'speechSynthesis' in window
const { query, loading, rows, total, refresh, search, reset } = useMonitorList(params => listAlerts({
  ...params, startTime: range.value?.[0], endTime: range.value?.[1]
}), { id: undefined, deviceName: '', status: undefined, type: undefined })

function valueOf(item) {
  return displayValue({ functionId: item.functionId, value: item.dataValue })
}

function saveVoice(enabled) {
  localStorage.setItem('zzyl:alert-voice', enabled ? '1' : '0')
}

function show(record, edit) {
  if (query.id && String(record.id) !== String(query.id)) return
  // 同一条报警重新打开也属于新弹窗，旧校验和回包不能沿用。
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
  range.value = []
  if (route.query.id) router.replace({ path: route.path })
  reset()
}

async function submit() {
  const record = selected.value
  if (!record || !handling.value || saving.value || !editor.value) return
  saving.value = true
  try {
    if (!await editor.value.validate().catch(() => false) || selected.value !== record) return
    await resolveAlert(record.id, form.processingResult)
    if (selected.value !== record) return
    proxy.$modal.msgSuccess('报警已处理')
    closeDialog()
    await refresh()
  } catch {
    // 其他接收人可能已经处理。刷新列表并保留未提交的文字。
    if (selected.value === record) await refresh()
  } finally {
    if (selected.value === record) saving.value = false
  }
}

function focusAlert() {
  if (route.path !== '/iot/alertData') return
  const id = route.query.id
  if (selected.value && String(selected.value.id) !== String(id)) closeDialog()
  if (query.id !== id) {
    rows.value = []
    total.value = 0
  }
  if (id) {
    range.value = []
    Object.assign(query, { deviceName: '', status: undefined, type: undefined })
  }
  query.id = id
  search()
}

let active = false
function start() {
  if (active) return
  active = true
  window.addEventListener('zzyl:alert-change', refresh)
  focusAlert()
}

function stop() {
  active = false
  closeDialog()
  window.removeEventListener('zzyl:alert-change', refresh)
}

watch(() => route.query.id, () => { if (active) focusAlert() }, { flush: 'sync' })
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
