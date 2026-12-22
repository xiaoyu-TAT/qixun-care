<template>
  <el-dialog :model-value="true" title="发起入住申请" width="min(940px, 96vw)" top="5vh" class="check-in-dialog"
    append-to-body :close-on-click-modal="false" :show-close="!saving" :close-on-press-escape="!saving" @closed="emit('close')">
    <el-steps :active="step" finish-status="success" align-center class="steps">
      <el-step v-for="title in steps" :key="title" :title="title" />
    </el-steps>
    <el-form :key="step" ref="formRef" :model="form" label-position="top" class="step-body" scroll-to-error @submit.prevent>
      <div v-if="step === 0" class="form-grid">
        <el-form-item label="老人姓名" prop="elder.name" :rules="required('老人姓名')">
          <el-input v-model.trim="form.elder.name" placeholder="请输入老人姓名" maxlength="50" />
        </el-form-item>
        <el-form-item label="身份证号" prop="elder.idCardNo" :rules="cardRule">
          <el-input v-model.trim="form.elder.idCardNo" placeholder="请输入18位身份证号" maxlength="18" autocomplete="off" @blur="fillBirthday" />
        </el-form-item>
        <el-form-item label="性别" prop="elder.sex" :rules="required('性别')">
          <el-radio-group v-model="form.elder.sex">
            <el-radio :value="1">男</el-radio><el-radio :value="0">女</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="出生日期" prop="elder.birthday" :rules="required('出生日期')">
          <el-date-picker v-model="form.elder.birthday" type="date" value-format="YYYY-MM-DD" placeholder="请选择出生日期"
            :disabled-date="date => date > new Date()" />
        </el-form-item>
        <el-form-item label="年龄"><span>{{ age == null ? '根据生日计算' : age + ' 岁' }}</span></el-form-item>
        <el-form-item label="联系方式" prop="elder.phone" :rules="phoneRule">
          <el-input v-model.trim="form.elder.phone" placeholder="请输入联系电话" maxlength="20" />
        </el-form-item>
        <el-form-item label="家庭住址" prop="elder.address" :rules="required('家庭住址')" class="full">
          <el-input v-model.trim="form.elder.address" placeholder="请输入家庭住址" maxlength="255" show-word-limit />
        </el-form-item>
        <p class="full note">学习环境请使用模拟资料。照片支持 PNG、JPG、JPEG，每张限 2 MB。</p>
        <el-form-item v-for="photo in photos" :key="photo.field" :label="photo.title">
          <image-upload v-model="form.elder[photo.field]" :limit="1" :file-size="2" :is-show-tip="false" :data="{ category: photo.category }" />
        </el-form-item>
      </div>

      <div v-else-if="step === 1">
        <p class="note">可添加多位家属，暂不登记可直接进入下一步。</p>
        <div v-for="(member, index) in form.family" :key="member.key" class="family-line">
          <el-form-item label="家属姓名" :prop="'family.' + index + '.name'" :rules="required('家属姓名')">
            <el-input v-model.trim="member.name" maxlength="50" placeholder="请输入家属姓名" />
          </el-form-item>
          <el-form-item label="与老人关系" :prop="'family.' + index + '.kinship'" :rules="required('与老人关系')">
            <el-select v-model="member.kinship" placeholder="请选择关系">
              <el-option v-for="(text, i) in kinships" :key="text" :label="text" :value="String(i)" />
            </el-select>
          </el-form-item>
          <el-form-item label="联系方式" :prop="'family.' + index + '.phone'" :rules="phoneRule">
            <el-input v-model.trim="member.phone" maxlength="20" placeholder="请输入家属电话" />
          </el-form-item>
          <el-form-item><el-button link type="danger" icon="Delete" @click="form.family.splice(index, 1)">移除</el-button></el-form-item>
        </div>
        <el-button plain icon="Plus" type="primary" @click="addMember">添加家属</el-button>
      </div>

      <div v-else-if="step === 2" v-loading="loading">
        <div class="option-head">
          <span>{{ levels.length ? '费用按等级和房型自动带入' : '请先启用护理等级' }}{{ tree.length ? '' : ' · 暂无可选空床' }}</span>
          <el-button link type="primary" icon="Refresh" @click="loadOptions">刷新选项</el-button>
        </div>
        <div class="form-grid dual">
          <el-form-item label="入住期限" prop="stay" :rules="required('入住期限')">
            <el-date-picker v-model="form.stay" type="datetimerange" value-format="YYYY-MM-DD HH:mm:ss" :default-time="bounds"
              start-placeholder="入住开始时间" end-placeholder="入住结束时间" range-separator="至" @change="copyPeriod" />
          </el-form-item>
          <el-form-item label="费用期限" prop="period" :rules="required('费用期限')">
            <el-date-picker v-model="form.period" type="datetimerange" value-format="YYYY-MM-DD HH:mm:ss" :default-time="bounds"
              start-placeholder="费用开始时间" end-placeholder="费用结束时间" range-separator="至" />
          </el-form-item>
          <el-form-item label="护理等级" prop="nursingLevelId" :rules="required('护理等级')">
            <el-select v-model="form.nursingLevelId" placeholder="请选择护理等级" filterable>
              <el-option v-for="item in levels" :key="item.id" :label="item.name" :value="item.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="入住床位" prop="bed" :rules="required('入住床位')">
            <el-cascader v-model="form.bed" :options="tree" placeholder="请选择楼层 / 房间 / 床位" clearable filterable @change="selectBed" />
          </el-form-item>
        </div>
        <div class="form-grid">
          <el-form-item v-for="fee in fees" :key="fee.field" :label="fee.title + (fee.field === 'deposit' ? '（元）' : '（元/月）')"
            :prop="'amounts.' + fee.field" :rules="fee.locked ? [] : required(fee.title)">
            <span v-if="fee.locked" class="fee">{{ prices[fee.field] == null ? '待选择' : currency(prices[fee.field]) }}</span>
            <el-input-number v-else v-model="form.amounts[fee.field]" :precision="2" :min="0" :max="99999999.99" controls-position="right" />
          </el-form-item>
        </div>
      </div>

      <div v-else>
        <div class="summary">
          <strong>{{ form.elder.name }}</strong>
          <span>{{ bedLabel }} · {{ level.name }}</span>
          <span>护理费 {{ currency(level.fee) }} / 月</span>
          <span>床位费 {{ currency(room.price) }} / 月</span>
        </div>
        <div class="form-grid dual">
          <el-form-item label="合同名称" prop="contract.contractName" :rules="required('合同名称')">
            <el-input v-model.trim="form.contract.contractName" maxlength="100" placeholder="请输入合同名称" />
          </el-form-item>
          <el-form-item label="签约时间" prop="contract.signDate" :rules="required('签约时间')">
            <el-date-picker v-model="form.contract.signDate" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" placeholder="请选择签约时间" />
          </el-form-item>
          <el-form-item label="丙方姓名" prop="contract.thirdPartyName" :rules="required('丙方姓名')">
            <el-input v-model.trim="form.contract.thirdPartyName" maxlength="50" placeholder="请输入丙方姓名" />
          </el-form-item>
          <el-form-item label="丙方电话" prop="contract.thirdPartyPhone" :rules="phoneRule">
            <el-input v-model.trim="form.contract.thirdPartyPhone" maxlength="20" placeholder="请输入丙方电话" />
          </el-form-item>
          <el-form-item class="full" label="合同文件" prop="contract.agreementPath" :rules="required('合同文件')">
            <file-upload v-model="form.contract.agreementPath" :limit="1" :file-type="['pdf','jpg','jpeg','png','doc','docx']"
              :data="{ category: 'contract' }" />
          </el-form-item>
        </div>
      </div>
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
import { currency, fees, kinships, photos } from './fields'

const emit = defineEmits(['saved', 'close'])
const { proxy } = getCurrentInstance()
const steps = ['基本信息', '家属信息', '入住配置', '签约办理']
const bounds = [new Date(2000, 0, 1), new Date(2000, 0, 1, 23, 59, 59)]
const step = ref(0)
const loading = ref(false)
const pricing = ref(false)
const saving = ref(false)
const formRef = ref()
const levels = ref([])
const tree = ref([])
const room = ref(null)
const form = reactive({
  elder: {}, family: [], stay: [], period: [], bed: [], nursingLevelId: null,
  amounts: { deposit: 0, otherFees: 0, insurancePayment: 0, governmentSubsidy: 0 },
  contract: {}
})
const required = label => [{ required: true, message: '请填写' + label, trigger: 'change' }]
const cardRule = [...required('身份证号'), { pattern: /^\d{17}[\dXx]$/, message: '请输入18位身份证号', trigger: 'blur' }]
const phoneRule = [...required('联系电话'), { pattern: /^[+]?[0-9][0-9 -]{5,18}$/, message: '电话格式不正确', trigger: 'blur' }]
const level = computed(() => levels.value.find(item => item.id === form.nursingLevelId))
const prices = computed(() => ({ nursingFee: level.value?.fee, bedFee: room.value?.price }))
const bedLabel = computed(() => {
  let items = tree.value
  return form.bed.map(id => {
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

function fillBirthday() {
  const card = form.elder.idCardNo
  if (form.elder.birthday || !cardRule[1].pattern.test(card)) return
  const value = [card.slice(6, 10), card.slice(10, 12), card.slice(12, 14)].join('-')
  const date = new Date(value)
  if (date <= new Date() && date.toISOString().slice(0, 10) === value) form.elder.birthday = value
}

let memberKey = 0
function addMember() {
  form.family.push({ key: ++memberKey, name: '', phone: '', kinship: '' })
}

function copyPeriod(value) {
  if (value && !form.period?.length) form.period = [...value]
}

let priceRequest = 0
async function loadOptions() {
  loading.value = true
  ++priceRequest
  pricing.value = false
  form.bed = []
  room.value = null
  try {
    const [choices, floors] = await Promise.all([listAllLevels(), getFloorBed(0)])
    levels.value = choices.data
    tree.value = floors.data
    if (!level.value) form.nursingLevelId = null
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
    if (request === priceRequest) form.bed = []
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
    const [floorId, roomId, bedId] = form.bed
    await applyCheckIn({
      checkInElderDto: { ...form.elder, age: age.value },
      elderFamilyDtoList: form.family.map(({ name, phone, kinship }) => ({ name, phone, kinship })),
      checkInConfigDto: {
        startDate: form.stay[0], endDate: form.stay[1], feeStartDate: form.period[0], feeEndDate: form.period[1],
        ...form.amounts, ...prices.value, nursingLevelId: level.value.id, nursingLevelName: level.value.name,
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
.steps { margin: 4px 0 24px; }
.steps :deep(.el-step__title) { font-size: 14px; }
.step-body { height: min(490px, 56vh); padding: 6px 16px 0; overflow-y: auto; }
.form-grid, .family-line { display: grid; gap: 0 20px; grid-template-columns: repeat(3, minmax(0, 1fr)); }
.dual { grid-template-columns: repeat(2, minmax(0, 1fr)); }
.family-line { grid-template-columns: repeat(3, minmax(0, 1fr)) auto; align-items: end; }
.full { grid-column: 1 / -1; }
.note, .option-head { color: #60757f; line-height: 1.6; margin: 2px 0 16px; }
.summary, .option-head { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: 8px; }
.summary { background: #eef9f6; color: #126153; border-radius: 6px; padding: 14px; margin-bottom: 22px; }
.fee { color: var(--el-color-primary); font-size: 17px; font-weight: 600; }
.form-grid :deep(.el-date-editor), .form-grid :deep(.el-cascader), .form-grid :deep(.el-input-number) {
  width: 100%; min-width: 0;
}
@media (max-width: 760px) {
  .form-grid, .family-line { grid-template-columns: 1fr; }
  .step-body { padding: 2px; }
  .steps :deep(.el-step__title) { font-size: 12px; }
}
</style>
