<template>
  <el-dialog :model-value="true" :title="row.elderName + ' · 合同与变更'" width="min(760px, 96vw)"
    append-to-body top="6vh" :close-on-click-modal="false" :show-close="!saving"
    :close-on-press-escape="!saving" @closed="emit('close')">
    <div v-loading="loading" class="stay">
      <template v-if="stay">
        <div class="summary">
          <strong>{{ stayStates[stay.stayState] }}</strong>
          <span>{{ stay.bedNumber }} 床 · {{ currency(stay.bedFee) }} / 月</span>
          <span>{{ stay.contractName }} · {{ stay.contractNumber }}</span>
          <span>合同有效期 {{ stay.startDate }} 至 {{ stay.endDate }}</span>
        </div>
        <div class="actions">
          <el-button v-for="key in ['history', ...actions]" :key="key" :type="mode === key ? 'primary' : 'default'"
            :disabled="saving" @click="choose(key)">{{ titles[key] }}</el-button>
        </div>
        <template v-if="mode === 'history'">
          <p>签约时间 {{ stay.signDate }}　计费截止 {{ stay.feeEndDate }}</p>
          <el-empty v-if="!stay.changes.length" description="本次入住暂无变更记录" :image-size="72" />
          <el-timeline v-else>
            <el-timeline-item v-for="item in stay.changes" :key="item.revision" placement="top"
              :timestamp="item.changedAt + ' · ' + item.operatorName">
              <template v-if="item.actionType === 'RENEW'">
                续签至 {{ item.newContractUntil }} · {{ item.newContractNumber }}
                <div>原合同 {{ item.oldContractName }} · {{ item.oldContractNumber }}</div>
                <div>{{ item.oldContractFrom }} 至 {{ item.oldContractUntil }}</div>
              </template>
              <template v-else-if="item.actionType === 'MOVE'">
                从 {{ item.oldBedNumber }} 床换至 {{ item.newBedNumber }} 床，月床位费由
                {{ currency(item.oldBedFee) }} 调整为 {{ currency(item.newBedFee) }}
              </template>
              <template v-else>已退住，释放 {{ item.oldBedNumber }} 床，作废 {{ item.cancelledTasks }} 项待执行任务</template>
            </el-timeline-item>
          </el-timeline>
        </template>
        <el-form v-if="mode === 'renew'" :disabled="saving" ref="renewForm" :model="renew" label-position="top" @submit.prevent>
          <p>续签沿用原丙方和收费标准，入住与计费期限同步延长。原合同保留在变更记录中。</p>
          <el-form-item label="新合同名称" prop="contractName" :rules="required('合同名称')">
            <el-input v-model.trim="renew.contractName" maxlength="100" />
          </el-form-item>
          <div class="dates">
            <el-form-item label="签约时间" prop="signDate" :rules="required('签约时间')">
              <el-date-picker v-model="renew.signDate" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" />
            </el-form-item>
            <el-form-item label="续签截止时间" prop="endDate" :rules="required('续签截止时间')">
              <el-date-picker v-model="renew.endDate" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" />
            </el-form-item>
          </div>
          <el-form-item label="续签合同" prop="agreementPath" :rules="required('合同附件')">
            <file-upload v-model="renew.agreementPath" :limit="1" :file-type="['pdf','jpg','jpeg','png','doc','docx']"
              :data="{ category: 'contract' }" />
          </el-form-item>
        </el-form>
        <template v-if="mode === 'move'">
          <p>请选择空闲床位，确认后同步调整月床位费并释放原床位。</p>
          <el-cascader :disabled="saving" :model-value="bed" :options="tree" placeholder="楼层 / 房间 / 床位" filterable clearable
            @update:model-value="selectBed" />
          <p v-if="room">新的床位费为 <strong>{{ currency(room.price) }} / 月</strong></p>
          <p v-else-if="!loading && !tree.length">暂无空闲床位，请稍后刷新。</p>
        </template>
        <p v-if="mode === 'checkout' && !review && !loading">请点击“刷新核对”重新加载未结事项。</p>
        <template v-if="mode === 'checkout' && review">
          <el-alert v-if="blocked" type="warning" :closable="false" title="请先处理未结订单和报警，再重新核对。" />
          <section v-for="group in groups" :key="group.key">
            <h4>{{ group.name }}（{{ review[group.key].length }}）</h4>
            <el-table v-if="review[group.key].length" :data="review[group.key]" max-height="168" size="small">
              <el-table-column prop="id" label="编号" width="95" />
              <el-table-column prop="label" :label="group.key === 'alerts' ? '处理状态' : '项目'" />
              <el-table-column v-if="group.key === 'orders'" label="服务状态" width="100">
                <template #default="{ row }">{{ row.status === 3 ? '服务中' : '待服务' }}</template>
              </el-table-column>
              <el-table-column prop="eventTime" label="时间" min-width="165" />
            </el-table>
          </section>
          <el-checkbox v-model="confirmed" :disabled="saving || blocked" class="confirm">
            我已核对，确认作废列出的待执行任务并取消待交接，停止排期和家属访问，释放床位。
          </el-checkbox>
        </template>
      </template>
      <el-empty v-else-if="!loading" description="未能读取合同，请刷新后重试。" />
    </div>
    <template #footer>
      <el-button :disabled="saving" @click="emit('close')">关闭</el-button>
      <el-button :disabled="saving || loading" @click="refresh">刷新核对</el-button>
      <el-button v-if="mode !== 'history'" :type="mode === 'checkout' ? 'danger' : 'primary'"
        :loading="saving" :disabled="!ready" @click="submit">确认{{ titles[mode] }}</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, getCurrentInstance, onBeforeUnmount, reactive, ref } from 'vue'
import { changeStay, getStayTimeline, reviewCheckout } from '@/api/nursing/checkIn'
import { getFloorBed, getRoomPrice } from '@/api/nursing/floor'
import { checkPermi } from '@/utils/permission'
import { currency, required, stayStates } from './fields'

const props = defineProps({ row: { type: Object, required: true } })
const emit = defineEmits(['close', 'saved'])
const { proxy } = getCurrentInstance()
const titles = { history: '变更记录', renew: '续签', move: '换床', checkout: '退住' }
const groups = [{ key: 'tasks', name: '待执行任务' }, { key: 'orders', name: '未结订单' }, { key: 'alerts', name: '未结报警' }]
const mode = ref('history')
const stay = ref(null)
const loading = ref(false)
const saving = ref(false)
const review = ref(null)
const confirmed = ref(false)
const renewForm = ref()
const renew = reactive({ contractName: '', signDate: '', endDate: '', agreementPath: '' })
const tree = ref([])
const bed = ref([])
const room = ref(null)
let request = 0

const allowed = name => checkPermi(['nursing:checkIn:' + name])
const actions = computed(() => {
  const state = stay.value?.stayState
  if (!allowed('query') || !['ACTIVE', 'RESERVED', 'EXPIRED', 'TERMINATED'].includes(state)) return []
  const choices = []
  if (state !== 'TERMINATED' && allowed('renew') && allowed('add')) choices.push('renew')
  if (['ACTIVE', 'RESERVED'].includes(state) && allowed('move')) choices.push('move')
  if (allowed('checkout')) choices.push('checkout')
  return choices
})
const blocked = computed(() => !review.value || review.value.orders.length > 0 || review.value.alerts.length > 0)
const ready = computed(() => {
  if (!actions.value.includes(mode.value) || loading.value || saving.value) return false
  if (mode.value === 'checkout') return confirmed.value && !blocked.value && review.value.version === stay.value.version
  if (mode.value === 'move') return bed.value.length === 3 && room.value != null && String(room.value.id) === String(bed.value[1])
  return true
})

async function refresh() {
  if (saving.value) return
  const ticket = ++request
  const previous = mode.value
  loading.value = true
  mode.value = 'history'
  stay.value = null
  try {
    const { data } = await getStayTimeline(props.row.id)
    if (ticket !== request || data.checkInId !== props.row.id) return
    stay.value = data
    if (actions.value.includes(previous)) await choose(previous)
  } catch {
    // 请求层提供提示，空状态支持重试。
  } finally {
    if (ticket === request) loading.value = false
  }
}

async function choose(action) {
  if (saving.value || (action !== 'history' && !actions.value.includes(action))) return
  const ticket = ++request
  mode.value = action
  confirmed.value = false
  review.value = null
  tree.value = []
  room.value = null
  bed.value = []
  loading.value = true
  try {
    if (action === 'checkout') {
      const { data } = await reviewCheckout(props.row.id)
      if (ticket !== request) return
      if (data.version !== stay.value.version) {
        proxy.$modal.msgWarning('入住记录已变化，请刷新核对。')
        return
      }
      review.value = data
    } else if (action === 'move') {
      const { data } = await getFloorBed(0)
      if (ticket === request) tree.value = data
    }
  } catch {
    // 不沿用上次核对结果。
  } finally {
    if (ticket === request) loading.value = false
  }
}

async function selectBed(values) {
  const ticket = ++request
  room.value = null
  bed.value = values || []
  if (!bed.value.length) return
  try {
    const { data } = await getRoomPrice(values[1])
    if (ticket === request) room.value = data
  } catch {
    if (ticket === request) bed.value = []
  }
}

async function submit() {
  if (!ready.value) return
  saving.value = true
  const ticket = request
  const action = mode.value
  const payload = { version: stay.value.version }
  try {
    if (action === 'renew') {
      if (!await renewForm.value.validate().catch(() => false) || ticket !== request) return
      Object.assign(payload, renew)
    } else if (action === 'move') {
      Object.assign(payload, { bedId: bed.value[2], roomId: bed.value[1], bedFee: room.value.price })
    } else {
      Object.assign(payload, { confirmed: true, taskVersions: review.value.tasks.map(item => item.taskVersion) })
    }
    await changeStay(props.row.id, action, payload)
    if (ticket !== request) return
    proxy.$modal.msgSuccess(titles[action] + '办理成功')
    emit('saved')
  } catch {
    // 保留表单供修正。退住遇到冲突后必须重新查看清单。
    if (action === 'checkout') {
      review.value = null
      confirmed.value = false
    }
  } finally {
    saving.value = false
  }
}

refresh()
onBeforeUnmount(() => { request++ })
</script>

<style scoped>
.stay { max-height: 68vh; min-height: 160px; overflow-y: auto; padding-right: 8px; line-height: 1.65; }
.summary, .actions, .dates { display: flex; flex-wrap: wrap; align-items: center; gap: 6px 16px; }
.summary { background: var(--el-fill-color-light); border-radius: 6px; padding: 14px; overflow-wrap: anywhere; }
.summary strong { color: var(--el-color-primary-dark-2); }
.actions { margin: 18px 0; gap: 8px; }
.actions .el-button { margin: 0; }
.stay h4 { margin: 14px 0 6px; }
.confirm { height: auto; margin: 12px 0; }
.confirm :deep(.el-checkbox__label) { white-space: normal; line-height: 1.6; }
.stay :deep(.el-cascader) { width: 100%; }
</style>
