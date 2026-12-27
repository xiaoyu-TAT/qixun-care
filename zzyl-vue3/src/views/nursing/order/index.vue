<template>
  <div class="app-container orders">
    <div class="filters">
      <div class="filter">
        订单状态
        <el-select v-model="query.status" placeholder="全部状态" clearable aria-label="订单状态" @change="search">
          <el-option v-for="(state, index) in states" :key="index" :value="index" :label="state" />
        </el-select>
      </div>
      <div class="filter">
        期望服务日期
        <el-date-picker v-model="query.date" type="date" value-format="YYYY-MM-DD" placeholder="全部日期"
          aria-label="期望服务日期" @change="search" />
      </div>
      <el-button link icon="Refresh" @click="refresh">刷新</el-button>
    </div>
    <p class="hint">开始前请核对长者和床位。服务人登记完成后生成核对账单，平台不收款。若服务中止，请填写原因。</p>
    <el-table v-loading="loading" :data="rows" row-key="id">
      <template #empty>
        <ListEmpty :loading="loading" :failed="failed" description="暂无符合条件的护理订单" @retry="refresh" />
      </template>
      <el-table-column label="订单号" prop="id" width="92" />
      <el-table-column label="期望服务时间" width="155">
        <template #default="{ row }">
          <time>{{ shortTime(row.serviceTime) }}</time>
          <span class="muted">{{ shortTime(row.createTime) }} 下单</span>
        </template>
      </el-table-column>
      <el-table-column label="长者 / 床位" min-width="130">
        <template #default="{ row }">
          <strong>{{ row.elderName }}</strong>
          <span class="muted">{{ row.bedNumber || '请核对绑定与入住' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="护理项目" min-width="146">
        <template #default="{ row }">
          <div>{{ row.projectName }}</div>
          <span class="muted">¥{{ price(row.amount) }}{{ row.unit ? ' / ' + row.unit : '' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="订单状态" width="100">
        <template #default="{ row }">
          <el-tag :type="['warning', 'success', 'info', 'primary', 'danger'][row.status]">{{ states[row.status] }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="服务记录" min-width="200">
        <template #default="{ row }">
          <div v-if="row.startedAt" class="muted">{{ shortTime(row.startedAt) }} 开始 · 员工 {{ row.startedBy }}</div>
          <template v-if="row.status === 1">
            <div>{{ row.serviceNote || '当前关联已失效' }}</div>
            <span class="muted">{{ shortTime(row.completedAt) }} · 员工 {{ row.completedBy }}</span>
          </template>
          <span v-else-if="row.status === 2" class="muted">{{ shortTime(row.cancelTime) }} 取消</span>
          <template v-else-if="row.status === 4">
            <div>{{ row.abortReason || '当前关联已失效' }}</div>
            <span class="muted">{{ shortTime(row.abortedAt) }} 中止 · 员工 {{ row.abortedBy }}</span>
          </template>
          <span v-else-if="row.status === 3" class="muted">{{ row.bedNumber ? '由服务人登记完成' : '请核对授权或登记中止' }}</span>
          <span v-else class="muted">{{ row.canStart ? '可开始' : (row.bedNumber ? '未到服务时间' : '请核对授权') }}</span>
        </template>
      </el-table-column>
      <el-table-column label="家属评价" min-width="156">
        <template #default="{ row }">
          <template v-if="row.rating">
            <div>{{ row.rating }} 分 · {{ shortTime(row.reviewedAt) }}</div>
            <div v-if="row.reviewNote">{{ row.reviewNote }}</div>
          </template>
          <span v-else class="muted">{{ row.status === 1 && row.bedNumber ? '暂未评价' : '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="账单" min-width="108">
        <template #default="{ row }">
          <template v-if="row.billId">
            <div>#{{ row.billId }}</div>
            <span class="muted">{{ row.confirmedAt ? '家属已核对' : '待家属核对' }}</span>
          </template>
          <span v-else>—</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="148" fixed="right" align="center">
        <template #default="{ row }">
          <template v-if="row.status === 0">
            <el-button v-if="row.canStart" v-hasPermi="['nursing:order:start']" type="primary" link
              :disabled="busy" @click="start(row)">开始服务</el-button>
            <el-button v-hasPermi="['nursing:order:cancel']" type="danger" link
              :disabled="busy" @click="cancel(row)">取消</el-button>
          </template>
          <template v-else-if="row.status === 3">
            <el-button v-if="row.canComplete" v-hasPermi="['nursing:order:complete']" type="primary" link
              :disabled="busy" @click="edit(row)">记录完成</el-button>
            <el-button v-hasPermi="['nursing:order:abort']" type="danger" link
              :disabled="busy" @click="edit(row, true)">中止</el-button>
          </template>
          <span v-else>—</span>
        </template>
      </el-table-column>
    </el-table>
    <pagination v-show="total > 0" v-model:page="query.pageNum" v-model:limit="query.pageSize"
      :total="total" @pagination="refresh" />

    <el-dialog v-model="open" :title="aborting ? '中止护理服务' : '记录护理完成'" append-to-body width="min(480px, 94vw)" destroy-on-close
      :show-close="!busy" :close-on-click-modal="false" :close-on-press-escape="!busy" @closed="clearDraft">
      <template v-if="selected">
        <div class="subject">#{{ selected.id }} · {{ selected.projectName }} · ¥{{ price(selected.amount) }}</div>
        <p>{{ selected.elderName }}　{{ selected.bedNumber }}　{{ shortTime(selected.serviceTime) }}</p>
        <p class="hint">{{ aborting ? '中止后无法恢复，不生成账单。' : '完成后生成账单供家属核对。' }}记录将向有效关联的下单家属展示，请勿填写联系方式、证件号或他人信息。</p>
        <el-input v-model="note" type="textarea" :rows="4" maxlength="200" show-word-limit :disabled="busy"
          :aria-label="aborting ? '中止原因' : '护理完成记录'" :placeholder="aborting ? '请填写无法继续服务的原因' : '请填写本次已完成的服务'" />
      </template>
      <template #footer>
        <el-button :disabled="busy" @click="open = false">返回</el-button>
        <el-button :type="aborting ? 'danger' : 'primary'" :loading="busy" @click="finish">
          {{ aborting ? '确认中止' : '完成并生成账单' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="Order">
import ListEmpty from '../ListEmpty.vue'
import { getCurrentInstance, onActivated, onDeactivated, onMounted, ref } from 'vue'
import { abortOrder, cancelOrder, careOrders, completeOrder, startOrder } from '@/api/nursing/order'
import { useMonitorList } from '../iot/useMonitorList'

const { proxy } = getCurrentInstance()
const states = ['待服务', '已完成', '已取消', '服务中', '已中止']
const { query, rows, loading, failed, total, search, refresh, afterRemove } = useMonitorList(careOrders, { status: 0 })
const shortTime = time => time ? time.slice(0, 16) : '—'
const price = amount => Number(amount).toFixed(2)
const open = ref(false)
const selected = ref(null)
const note = ref('')
const busy = ref(false)

const aborting = ref(false)

function edit(row, abort = false) {
  if (busy.value || row.status !== 3 || (!abort && !row.canComplete)) return
  aborting.value = abort
  selected.value = row
  note.value = ''
  open.value = true
}

function clearDraft() {
  if (!open.value) {
    selected.value = null
    note.value = ''
  }
}

function reload(previousStatus) {
  return query.status === previousStatus ? afterRemove() : refresh()
}

async function finish() {
  if (busy.value || !open.value || selected.value?.status !== 3 || (!aborting.value && !selected.value.canComplete)) return
  const text = note.value.trim()
  if (!text) return proxy.$modal.msgWarning(aborting.value ? '请填写中止原因。' : '请填写本次服务完成记录。')
  busy.value = true
  try {
    if (aborting.value) await abortOrder(selected.value.id, text)
    else await completeOrder(selected.value.id, text)
    open.value = false
    proxy.$modal.msgSuccess(aborting.value ? '服务已中止，未生成账单' : '已记录完成并生成账单')
    await reload(3)
  } catch {
    // 请求层负责提示错误，保留当前订单的记录供核对。
  } finally {
    busy.value = false
  }
}

function start(row) {
  if (!row.canStart) return
  return changePending(row, startOrder,
    '确认开始订单 #' + row.id + ' 的「' + row.projectName + '」服务？请先核对家人和床位。开始后由你登记完成。',
    '已开始服务，请在「服务中」查看')
}

function cancel(row) {
  return changePending(row, cancelOrder, '确认取消护理订单 #' + row.id + '？取消后不生成账单。', '护理订单已取消')
}

async function changePending(row, action, question, message) {
  if (busy.value || row.status !== 0) return
  busy.value = true
  try {
    await proxy.$modal.confirm(question)
    await action(row.id)
    proxy.$modal.msgSuccess(message)
    await reload(0)
  } catch {
    // 取消确认或提交失败时不修改当前列表。
  } finally {
    busy.value = false
  }
}

let inactive = false
onMounted(refresh)
onDeactivated(() => {
  inactive = true
  if (!busy.value) open.value = false
})
onActivated(() => {
  if (inactive) refresh()
  inactive = false
})
</script>

<style scoped>
.orders { container-type: inline-size; }
.filters, .filter { display: flex; align-items: center; gap: 10px; }
.filters { flex-wrap: wrap; gap: 12px 28px; padding-block: 16px 2px; color: var(--secondary); }
.filter .el-select { width: 146px; }
.filter :deep(.el-date-editor.el-input) { width: 166px; }
strong { color: var(--ink); font-size: 15px; font-weight: 600; }
time { color: var(--ink); font: 400 18px/1.3 var(--numerals); font-variant-numeric: tabular-nums; }
.hint, .muted { color: var(--qx-muted); }
.hint { font-size: 13px; line-height: 1.65; margin: 14px 0 18px; }
.muted { display: block; font-size: 13px; line-height: 1.6; }
.muted:not(:first-child) { margin-top: 3px; }
.subject { font-size: 16px; font-weight: 600; line-height: 1.6; }
@container (max-width: 620px) {
  .filter { width: 100%; justify-content: space-between; }
  .filter :deep(.el-date-editor.el-input), .filter .el-select { width: calc(100% - 94px); }
}
</style>
