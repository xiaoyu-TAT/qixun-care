<template>
  <div class="app-container visits">
    <div class="filters">
      <el-date-picker v-model="query.date" type="date" :clearable="false" value-format="YYYY-MM-DD"
        aria-label="到访日期" @change="reload" />
      <el-select v-model="query.type" clearable placeholder="全部类型" aria-label="到访类型" @change="search">
        <el-option v-for="(type, i) in types" :key="i" :label="type" :value="i" />
      </el-select>
      <el-select v-if="tab === 'visits'" v-model="query.status" clearable placeholder="全部状态"
        aria-label="预约状态" @change="search">
        <el-option v-for="(state, i) in states" :key="i" :label="state" :value="i" />
      </el-select>
      <el-button icon="Refresh" @click="reload">刷新</el-button>
      <el-button v-hasPermi="['nursing:reservation:edit']" type="primary" icon="Plus" @click="openSlot()">
        新增时段
      </el-button>
    </div>

    <el-tabs v-model="tab">
      <el-tab-pane label="预约名单" name="visits">
        <p class="hint">每个时段为 30 分钟。访客抵达后，请在该时段内核对身份并确认到访。</p>
        <el-table v-loading="loading" :data="rows" row-key="id">
          <template #empty>
            <ListEmpty :loading="loading" :failed="failed" description="该日期暂无符合条件的预约" @retry="refresh" />
          </template>
          <el-table-column label="到访时间" width="110">
            <template #default="{ row }">{{ row.time.slice(11, 16) }}</template>
          </el-table-column>
          <el-table-column label="类型" width="96">
            <template #default="{ row }">{{ types[row.type] }}</template>
          </el-table-column>
          <el-table-column label="预约人" prop="name" min-width="112" show-overflow-tooltip />
          <el-table-column label="手机尾号" width="112">
            <template #default="{ row }">{{ row.mobile.slice(-4) }}</template>
          </el-table-column>
          <el-table-column label="家人" prop="visitor" min-width="115" show-overflow-tooltip />
          <el-table-column label="状态" width="108">
            <template #default="{ row }">
              <el-tag :type="['warning', 'success', 'info', 'info'][row.status]">{{ states[row.status] }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="108" fixed="right" align="center">
            <template #default="{ row }">
              <el-button v-if="row.confirmable" v-hasPermi="['nursing:reservation:complete']" link type="primary"
                :loading="confirming === row.id" :disabled="confirming != null" @click="arrived(row)">确认到访</el-button>
              <span v-else>—</span>
            </template>
          </el-table-column>
        </el-table>
        <pagination v-show="total > 0" v-model:page="query.pageNum" v-model:limit="query.pageSize"
          :total="total" @pagination="refresh" />
      </el-tab-pane>
      <el-tab-pane label="时段与余量" name="slots">
        <p class="hint">仅开放的未来时段可预约。暂停后保留已有预约，名额不能调低至已约人数以下。</p>
        <div v-loading="slotLoading">
          <div v-if="!visibleSlots.length" class="slot-empty">
            <ListEmpty :loading="slotLoading" :failed="slotFailed" description="该日期暂无匹配时段" @retry="loadSlots" />
          </div>
          <div v-else class="slot-grid">
            <div v-for="slot in visibleSlots" :key="slot.time + slot.type" class="slot">
              <div class="slot-head">
                <strong>{{ slot.time.slice(11, 16) }} · {{ types[slot.type] }}</strong>
                <el-tag size="small" :type="slot.enabled ? 'success' : 'info'">{{ slot.enabled ? '开放' : '暂停' }}</el-tag>
              </div>
              <p>已约 {{ slot.booked }} / {{ slot.capacity }} 人</p>
              <el-progress :percentage="Math.round(100 * slot.booked / slot.capacity)" :show-text="false" />
              <div class="slot-foot">
                <span>{{ slot.enabled ? '剩余 ' + (slot.capacity - slot.booked) + ' 个名额' : '已停止预约' }}</span>
                <el-button v-hasPermi="['nursing:reservation:edit']" link type="primary" @click="openSlot(slot)">调整</el-button>
              </div>
            </div>
          </div>
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="open" :title="editing ? '调整时段' : '新增时段'" append-to-body width="min(420px, 94vw)"
      :close-on-click-modal="false" :close-on-press-escape="!saving" :show-close="!saving">
      <el-form :model="form" label-width="82px" :disabled="saving" @submit.prevent="saveSlot">
        <el-form-item label="日期">{{ form.date }}</el-form-item>
        <el-form-item label="类型">
          <el-radio-group v-model="form.type" :disabled="editing">
            <el-radio-button v-for="(type, i) in types" :key="i" :value="i">{{ type }}</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="开始时间">
          <el-time-select v-model="form.start" start="08:00" step="00:30" end="18:00" :clearable="false" :disabled="editing" />
        </el-form-item>
        <el-form-item label="名额">
          <el-input-number v-model="form.capacity" :min="Math.max(form.booked || 0, 1)" :max="999" :precision="0" />
        </el-form-item>
        <el-form-item label="开放预约">
          <el-switch v-model="form.enabled" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="saving" @click="open = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveSlot">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="Reservation">
import ListEmpty from '../ListEmpty.vue'
import { computed, getCurrentInstance, onActivated, onMounted, ref } from 'vue'
import { confirmVisit, reservations, saveVisitSlot, visitSlots } from '@/api/nursing/reservation'
import { useMonitorList } from '../iot/useMonitorList'

const { proxy } = getCurrentInstance()
const types = ['参观', '探访']
const states = ['待到访', '已完成', '已取消', '已过期']
const today = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Shanghai' }).format(new Date())
const { query, rows, total, loading, failed, search, refresh } = useMonitorList(reservations, { date: today })
const tab = ref('visits')
const slots = ref([])
const slotLoading = ref(false)
const slotFailed = ref(false)
const visibleSlots = computed(() => slots.value.filter(slot => query.type == null || query.type === '' || query.type === slot.type))
const form = ref({})
const open = ref(false)
const saving = ref(false)
const editing = computed(() => form.value.revision != null)
const confirming = ref(null)
let serial = 0

async function loadSlots() {
  const request = ++serial
  slotLoading.value = true
  slotFailed.value = false
  slots.value = []
  try {
    const response = await visitSlots(query.date)
    if (request === serial) slots.value = response.data
  } catch {
    if (request === serial) slotFailed.value = true
  } finally {
    if (request === serial) slotLoading.value = false
  }
}

function reload() {
  return Promise.all([search(), loadSlots()])
}

function openSlot(slot) {
  form.value = slot
    ? { ...slot, date: slot.time.slice(0, 10), start: slot.time.slice(11, 16) }
    : { date: query.date, start: '09:00', capacity: 1, type: query.type === 1 ? 1 : 0, enabled: 1 }
  open.value = true
}

async function saveSlot() {
  if (saving.value) return
  const { date, start, type, capacity, enabled, revision } = form.value
  if (!capacity) return proxy.$modal.msgWarning('请填写预约名额')
  saving.value = true
  try {
    await saveVisitSlot({ type, time: date + ' ' + start + ':00', capacity, enabled, revision })
    proxy.$modal.msgSuccess('预约时段已保存')
    open.value = false
    query.type = type
    tab.value = 'slots'
    await reload()
  } catch {
    // 保存失败时保留名额及开放状态，便于核对后重试。
  } finally {
    saving.value = false
  }
}

async function arrived(row) {
  if (confirming.value != null || !row.confirmable) return
  confirming.value = row.id
  try {
    await proxy.$modal.confirm('已核对预约人及到访时间，确认本次到访？')
    await confirmVisit(row.id)
    proxy.$modal.msgSuccess('已确认到访')
  } catch {
    // 用户取消或状态已变化。
  } finally {
    confirming.value = null
    await refresh()
  }
}

let mounted = false
onMounted(() => { mounted = true; reload() })
onActivated(() => {
  if (mounted) mounted = false
  else reload()
})
</script>

<style scoped>
.filters, .slot-head, .slot-foot { display: flex; align-items: center; gap: 10px; }
.filters { flex-wrap: wrap; margin-bottom: 10px; }
.filters .el-select { width: 130px; }
.filters .el-button { margin: 0; }
.hint, .slot-foot, .slot p { color: var(--el-text-color-secondary); font-size: 14px; line-height: 1.6; }
.hint { margin: 2px 0 16px; }
.slot-empty { display: grid; min-height: 120px; place-items: center; color: var(--el-text-color-secondary); }
.slot-grid { display: grid; gap: 14px; grid-template-columns: repeat(auto-fill, minmax(min(100%, 240px), 1fr)); }
.slot { padding: 18px; border: 1px solid var(--el-border-color-lighter); border-radius: 8px; }
.slot-head, .slot-foot { justify-content: space-between; }
.slot-foot { margin-top: 14px; }
.slot strong { font-size: 16px; }
</style>
