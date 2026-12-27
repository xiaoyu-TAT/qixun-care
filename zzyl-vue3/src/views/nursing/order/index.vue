<template>
  <div class="app-container orders">
    <div class="filters">
      <el-select v-model="query.status" placeholder="全部状态" clearable aria-label="订单状态" @change="search">
        <el-option v-for="(state, index) in states" :key="index" :value="index" :label="state" />
      </el-select>
      <el-date-picker v-model="query.date" type="date" value-format="YYYY-MM-DD" placeholder="全部服务日期"
        aria-label="期望服务日期" @change="search" />
      <el-button icon="Refresh" @click="refresh">刷新</el-button>
    </div>
    <p class="hint">核实家人和床位，实际完成护理后填写记录。完成时生成账单供家属核对，平台不收款。</p>
    <el-table v-loading="loading" :data="rows" row-key="id">
      <template #empty>
        <ListEmpty :loading="loading" :failed="failed" description="暂无符合条件的护理订单" @retry="refresh" />
      </template>
      <el-table-column label="订单号" prop="id" width="92" />
      <el-table-column label="期望服务时间" width="155">
        <template #default="{ row }">
          <div>{{ shortTime(row.serviceTime) }}</div>
          <span class="muted">{{ shortTime(row.createTime) }} 下单</span>
        </template>
      </el-table-column>
      <el-table-column label="家人 / 床位" min-width="130">
        <template #default="{ row }">
          <div>{{ row.elderName }}</div>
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
          <el-tag :type="['warning', 'success', 'info'][row.status]">{{ states[row.status] }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="服务记录" min-width="172">
        <template #default="{ row }">
          <template v-if="row.status === 1">
            <div>{{ row.serviceNote || '当前关联已失效' }}</div>
            <span class="muted">{{ shortTime(row.completedAt) }} · 员工 {{ row.completedBy }}</span>
          </template>
          <span v-else-if="row.status === 2" class="muted">{{ shortTime(row.cancelTime) }} 取消</span>
          <span v-else class="muted">{{ row.canComplete ? '待填写' : (row.bedNumber ? '未到服务时间' : '请核对授权') }}</span>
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
            <el-button v-if="row.canComplete" v-hasPermi="['nursing:order:complete']" type="primary" link
              :disabled="busy" @click="edit(row)">记录完成</el-button>
            <el-button v-hasPermi="['nursing:order:cancel']" type="danger" link
              :disabled="busy" @click="cancel(row)">取消</el-button>
          </template>
          <span v-else>—</span>
        </template>
      </el-table-column>
    </el-table>
    <pagination v-show="total > 0" v-model:page="query.pageNum" v-model:limit="query.pageSize"
      :total="total" @pagination="refresh" />

    <el-dialog v-model="open" title="记录护理完成" append-to-body width="min(480px, 94vw)" destroy-on-close
      :show-close="!busy" :close-on-click-modal="false" :close-on-press-escape="!busy" @closed="clearDraft">
      <template v-if="selected">
        <div class="subject">#{{ selected.id }} · {{ selected.projectName }} · ¥{{ price(selected.amount) }}</div>
        <p>{{ selected.elderName }}　{{ selected.bedNumber }}　{{ shortTime(selected.serviceTime) }}</p>
        <p class="hint">记录将向下单家属展示。只填写实际服务内容，请勿填写联系方式、证件号或其他人的信息。</p>
        <el-input v-model="note" type="textarea" :rows="4" maxlength="200" show-word-limit :disabled="busy"
          aria-label="护理完成记录" placeholder="请填写本次已完成的服务" />
      </template>
      <template #footer>
        <el-button :disabled="busy" @click="open = false">返回</el-button>
        <el-button type="primary" :loading="busy" @click="finish">完成并生成账单</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="Order">
import ListEmpty from '../ListEmpty.vue'
import { getCurrentInstance, onActivated, onDeactivated, onMounted, ref } from 'vue'
import { cancelOrder, careOrders, completeOrder } from '@/api/nursing/order'
import { useMonitorList } from '../iot/useMonitorList'

const { proxy } = getCurrentInstance()
const states = ['待服务', '已完成', '已取消']
const { query, rows, loading, failed, total, search, refresh, afterRemove } = useMonitorList(careOrders, { status: 0 })
const shortTime = time => time ? time.slice(0, 16) : '—'
const price = amount => Number(amount).toFixed(2)
const open = ref(false)
const selected = ref(null)
const note = ref('')
const busy = ref(false)

function edit(row) {
  if (busy.value || row.status !== 0 || !row.canComplete) return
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

function reload() {
  return query.status === 0 ? afterRemove() : refresh()
}

async function finish() {
  if (busy.value || !open.value || !selected.value?.canComplete) return
  const text = note.value.trim()
  if (!text) return proxy.$modal.msgWarning('请填写本次服务完成记录。')
  busy.value = true
  try {
    await completeOrder(selected.value.id, text)
    open.value = false
    proxy.$modal.msgSuccess('已记录完成并生成账单')
    await reload()
  } catch {
    // 请求层负责提示错误，保留当前订单的记录供核对。
  } finally {
    busy.value = false
  }
}

async function cancel(row) {
  if (busy.value || row.status !== 0) return
  busy.value = true
  try {
    await proxy.$modal.confirm('确认取消护理订单 #' + row.id + '？取消后不生成账单。')
    await cancelOrder(row.id)
    proxy.$modal.msgSuccess('护理订单已取消')
    await reload()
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
.filters { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; }
.filters .el-select { width: 138px; }
.hint, .muted { color: var(--el-text-color-secondary); }
.hint { font-size: 14px; line-height: 1.6; margin: 12px 0; }
.muted { font-size: 12px; }
.subject { font-size: 16px; font-weight: 600; line-height: 1.6; }
</style>
