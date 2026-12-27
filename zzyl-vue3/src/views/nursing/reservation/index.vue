<template>
  <div class="app-container visits">
    <div class="filters">
      <div class="visit-date">
        到访日期
        <el-date-picker v-model="query.date" type="date" :clearable="false" value-format="YYYY-MM-DD"
          aria-label="到访日期" @change="reload" />
      </div>
      <el-select v-model="query.type" clearable placeholder="全部类型" aria-label="到访类型" @change="search">
        <el-option v-for="(type, i) in types" :key="i" :label="type" :value="i" />
      </el-select>
      <el-select v-if="tab === 'visits'" v-model="query.status" clearable placeholder="全部状态"
        aria-label="预约状态" @change="search">
        <el-option v-for="(state, i) in states" :key="i" :label="state" :value="i" />
      </el-select>
      <el-button link icon="Refresh" @click="reload">刷新</el-button>
      <el-button v-hasPermi="['nursing:reservation:edit']" class="add-slot" type="primary" icon="Plus" @click="openSlot()">
        新增时段
      </el-button>
    </div>

    <el-tabs v-model="tab">
      <el-tab-pane label="预约名单" name="visits">
        <p class="hint">每个时段 30 分钟。请在预约时段内核对访客身份并确认到访。</p>
        <el-table v-loading="loading" :data="rows" row-key="id">
          <template #empty>
            <ListEmpty :loading="loading" :failed="failed" description="该日期暂无符合条件的预约" @retry="refresh" />
          </template>
          <el-table-column label="预约时间" width="110">
            <template #default="{ row }"><time>{{ row.time.slice(11, 16) }}</time></template>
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
        <p class="hint">仅可预约已开放且尚未开始的时段。暂停后保留已有预约，名额不能少于已约人数。</p>
        <div v-loading="slotLoading">
          <div v-if="!visibleSlots.length" class="slot-empty">
            <ListEmpty :loading="slotLoading" :failed="slotFailed" description="该日期暂无匹配时段" @retry="loadSlots" />
          </div>
          <div v-else class="slot-grid">
            <div v-for="slot in visibleSlots" :key="slot.time + slot.type" class="slot" :class="{ paused: !slot.enabled }">
              <div class="slot-head">
                <time>{{ slot.time.slice(11, 16) }}</time>
                <span>{{ types[slot.type] }}</span>
                <span class="availability">{{ slot.enabled ? '开放' : '暂停' }}</span>
              </div>
              <div class="slot-usage">
                <span>已约 {{ slot.booked }} / {{ slot.capacity }} 人</span>
                <strong v-if="slot.enabled">{{ slot.capacity === slot.booked ? '已约满' : '剩余 ' + (slot.capacity - slot.booked) + ' 人' }}</strong>
              </div>
              <el-progress :percentage="Math.round(100 * slot.booked / slot.capacity)" :show-text="false" :stroke-width="4" aria-label="预约占比" />
              <el-button v-hasPermi="['nursing:reservation:edit']" class="edit-slot" link type="primary"
                @click="openSlot(slot)">调整时段</el-button>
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
        <el-form-item label="预约名额">
          <el-input-number v-model="form.capacity" :min="Math.max(form.booked || 0, 1)" :max="999" :precision="0" />
          <span v-if="editing" class="booked">已约 {{ form.booked }} 人</span>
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
.visits { container-type: inline-size; }
.filters, .visit-date, .slot-head, .slot-usage { display: flex; align-items: center; gap: 12px; }
.filters { flex-wrap: wrap; gap: 12px 22px; padding-block: 16px 12px; color: var(--secondary); }
.filters .el-select { width: 130px; }
.visit-date :deep(.el-input) { width: 160px; }
.filters .add-slot { margin-left: auto; }
.hint, .slot-usage, .booked { color: var(--secondary); font-size: 13px; line-height: 1.65; }
.hint { margin: 0 0 16px; }
time { font: 400 21px/1.25 var(--numerals); color: var(--ink); font-variant-numeric: tabular-nums; }
.slot-empty { display: grid; min-height: 120px; place-items: center; }
.slot-grid { display: grid; column-gap: clamp(20px, 3cqi, 44px); grid-template-columns: repeat(auto-fill, minmax(min(100%, 250px), 1fr)); }
.slot { padding: 20px 0 14px; border-top: 1px solid var(--line); }
.slot-head time { font-size: 27px; }
.availability { margin-left: auto; color: var(--positive); font-size: 13px; }
.slot-usage { justify-content: space-between; margin: 14px 0 8px; flex-wrap: wrap; gap: 0 6px; }
.slot-usage strong { font-weight: 550; color: var(--ink); }
.slot :deep(.el-progress-bar__inner) { background-color: var(--brand); }
.paused .availability, .paused time { color: var(--secondary); }
.paused :deep(.el-progress-bar__inner) { background-color: var(--secondary); }
.edit-slot { display: flex; margin: 10px 0 0 auto; min-height: 32px; }
.booked { margin-left: 8px; }
@container (max-width: 740px) {
  .filters { gap: 10px 16px; }
  .visit-date { width: 100%; }
  .visit-date :deep(.el-input) { flex: 1; }
  .filters .el-select { flex: 1 0 110px; }
}
@container (max-width: 435px) {
  .filters .el-select { flex-basis: calc(50% - 8px); }
}
</style>
