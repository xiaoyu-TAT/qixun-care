<template>
  <el-dialog :model-value="true" title="发起入住申请" width="min(940px, 96vw)" top="5vh" class="check-in-dialog"
    append-to-body :close-on-click-modal="false" :show-close="!saving" :close-on-press-escape="!saving" @closed="emit('close')">
    <el-steps :active="step" finish-status="success" align-center class="steps">
      <el-step v-for="title in steps" :key="title" :title="title" />
    </el-steps>
    <el-form :key="step" ref="formRef" :model="form" label-position="top" class="step-body" scroll-to-error @submit.prevent>
      <BasicInfo v-if="step === 0" v-model="form.elder" v-model:manual-birthday="manualBirthday" :age="age" />
      <FamilyInfo v-else-if="step === 1" v-model="form.family" />
      <CheckInConfig v-else-if="step === 2" v-model="form.config" :levels="levels" :tree="tree"
        :prices="prices" :loading="loading" @select-bed="selectBed" @refresh="loadOptions" />
      <template v-else>
        <div class="summary">
          <strong>{{ form.elder.name }}</strong>
          <span>{{ bedLabel }} · {{ level.name }}</span>
          <span>护理费 <b>{{ currency(level.fee) }}</b> / 月</span>
          <span>床位费 <b>{{ currency(room.price) }}</b> / 月</span>
        </div>
        <ContractForm v-model="form.contract" />
      </template>
    </el-form>
    <template #footer>
      <el-button :disabled="saving" @click="emit('close')">取消</el-button>
      <el-button v-if="step > 0" :disabled="saving" @click="step--">上一步</el-button>
      <el-button type="primary" :disabled="loading || pricing" :loading="saving" @click="next">
        {{ step === 3 ? '确认入住' : '下一步' }}
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, getCurrentInstance, reactive, ref } from 'vue'
import { applyCheckIn } from '@/api/nursing/checkIn'
import { getFloorBed, getRoomPrice } from '@/api/nursing/floor'
import { listAllLevels } from '@/api/nursing/level'
import { currency } from './fields'
import BasicInfo from './components/BasicInfo.vue'
import FamilyInfo from './components/FamilyInfo.vue'
import CheckInConfig from './components/CheckInConfig.vue'
import ContractForm from './components/ContractForm.vue'

const emit = defineEmits(['saved', 'close'])
const { proxy } = getCurrentInstance()
const steps = ['基本信息', '家属信息', '入住配置', '签约办理']
const step = ref(0)
const manualBirthday = ref(false)
const loading = ref(false)
const pricing = ref(false)
const saving = ref(false)
const formRef = ref()
const levels = ref([])
const tree = ref([])
const room = ref(null)
const form = reactive({
  elder: {},
  family: [],
  config: {
    stay: [], period: [], bed: [], nursingLevelId: null,
    amounts: { deposit: 0, otherFees: 0, insurancePayment: 0, governmentSubsidy: 0 }
  },
  contract: {}
})
const level = computed(() => levels.value.find(item => item.id === form.config.nursingLevelId))
const prices = computed(() => ({ nursingFee: level.value?.fee, bedFee: room.value?.price }))
const bedLabel = computed(() => {
  let items = tree.value
  return form.config.bed.map(id => {
    const match = items.find(item => item.value === id)
    items = match?.children || []
    return match?.label
  }).join(' / ')
})
const age = computed(() => {
  if (!form.elder.birthday) return null
  const [y, m, d] = form.elder.birthday.split('-').map(Number)
  const today = new Date()
  const before = today.getMonth() + 1 < m || (today.getMonth() + 1 === m && today.getDate() < d)
  return today.getFullYear() - y - Number(before)
})

let priceRequest = 0
async function loadOptions() {
  loading.value = true
  ++priceRequest
  pricing.value = false
  form.config.bed = []
  room.value = null
  try {
    const [choices, floors] = await Promise.all([listAllLevels(), getFloorBed(0)])
    levels.value = choices.data
    tree.value = floors.data
    if (!level.value) form.config.nursingLevelId = null
  } catch {
    levels.value = []
    tree.value = []
  } finally {
    loading.value = false
  }
}

async function selectBed(values) {
  const request = ++priceRequest
  room.value = null
  pricing.value = !!values?.length
  if (!pricing.value) return
  try {
    const { data } = await getRoomPrice(values[1])
    if (request === priceRequest) room.value = data
  } catch {
    if (request === priceRequest) form.config.bed = []
  } finally {
    if (request === priceRequest) pricing.value = false
  }
}

async function next() {
  if (loading.value || pricing.value || saving.value) return
  saving.value = true
  try {
    if (!await formRef.value.validate().catch(() => false)) return
    if (step.value === 2 && (!room.value || !level.value)) {
      proxy.$modal.msgWarning('请重新选择护理等级和床位')
      return
    }
    if (step.value < steps.length - 1) {
      step.value++
      if (step.value === 2 && !tree.value.length) await loadOptions()
      return
    }
    const { bed: [floorId, roomId, bedId], stay, period, amounts } = form.config
    await applyCheckIn({
      checkInElderDto: { ...form.elder, age: age.value },
      elderFamilyDtoList: form.family.map(({ name, phone, kinship }) => ({ name, phone, kinship })),
      checkInConfigDto: {
        startDate: stay[0], endDate: stay[1], feeStartDate: period[0], feeEndDate: period[1],
        ...amounts, ...prices.value, nursingLevelId: level.value.id, nursingLevelName: level.value.name,
        floorId, roomId, bedId, code: room.value.code, floorName: room.value.floorName
      },
      checkInContractDto: form.contract
    })
    proxy.$modal.msgSuccess('入住办理成功')
    emit('saved')
    emit('close')
  } catch {
    // 床位被占用时可返回上一步刷新选项，保留已录入的资料。
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.steps { margin: 0 0 18px; padding: 14px 0 8px; background: var(--qx-canvas); border-radius: 6px; }
.steps :deep(.el-step__title) { font-size: 14px; line-height: 2; }
.steps :deep(.is-process) { color: var(--qx-accent); border-color: currentColor; }
.steps :deep(.el-step__head.is-process .el-step__icon) { background: var(--el-color-primary); border-color: var(--el-color-primary); color: white; }
.step-body { height: clamp(180px, 88dvh - 240px, 600px); overflow-y: auto; padding: 4px 12px 0; }
.step-body :deep(.form-grid) { display: grid; gap: 0 20px; grid-template-columns: repeat(3, minmax(0, 1fr)); }
.step-body :deep(.dual) { grid-template-columns: repeat(2, minmax(0, 1fr)); }
.step-body :deep(.full) { grid-column: 1 / -1; }
.step-body :deep(.note), .step-body :deep(.option-head) { color: var(--qx-muted); font-size: 13px; line-height: 1.6; margin: 0 0 16px; }
.step-body :deep(.section-title) { margin: 4px 0 14px; border-top: 1px solid var(--qx-border); padding-top: 16px; font: 700 17px/1.4 var(--serif); color: var(--qx-ink); }
.summary {
  display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: 8px;
  background: var(--qx-tint); color: var(--qx-ink); border-radius: 6px;
  padding: 16px; margin-bottom: 22px; line-height: 1.6; overflow-wrap: anywhere; font-variant-numeric: tabular-nums;
}
.step-body :deep(.el-date-editor), .step-body :deep(.el-cascader), .step-body :deep(.el-input-number) {
  width: 100%; min-width: 0;
}
@media (max-width: 920px) {
  .step-body :deep(.stay-dates) { grid-column: 1 / -1; }
}
@media (max-width: 680px) {
  .step-body :deep(.form-grid) { grid-template-columns: 1fr; }
  .step-body { padding: 2px; }
  .steps :deep(.el-step__title) { font-size: 12px; white-space: nowrap; }
  .summary { display: grid; }
}
</style>
