<template>
  <el-dialog :model-value="true" :title="rule.id ? '编辑报警规则' : '新增报警规则'"
    width="min(780px, 95vw)" :close-on-click-modal="false" append-to-body @close="emit('close')">
    <el-form ref="editor" :model="form" label-position="top" class="rule-form" :rules="rules">
      <section>
        <h3>适用范围</h3>
        <el-form-item label="规则名称" prop="alertRuleName">
          <el-input v-model.trim="form.alertRuleName" maxlength="80" placeholder="请输入规则名称" />
        </el-form-item>
        <el-form-item label="报警类型" prop="alertDataType">
          <el-radio-group v-model="form.alertDataType">
            <el-radio :value="0">老人异常</el-radio>
            <el-radio :value="1">设备异常</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="所属产品" prop="productKey">
          <el-select v-model="form.productKey" filterable placeholder="请选择产品" @change="loadOptions(true)">
            <el-option v-for="p in products" :key="p.productId" :value="p.productId" :label="p.name" />
          </el-select>
        </el-form-item>
        <el-form-item label="适用设备" prop="iotId">
          <el-select v-model="form.iotId" filterable :disabled="!form.productKey" :loading="loading" placeholder="请选择设备">
            <el-option label="全部设备" value="-1" />
            <el-option v-for="d in devices" :key="d.iotId" :label="d.deviceName" :value="d.iotId" />
          </el-select>
        </el-form-item>
      </section>
      <section>
        <h3>触发条件</h3>
        <el-form-item label="设备指标" prop="metric">
          <el-select v-model="form.metric" filterable :loading="loading" :disabled="!form.productKey"
            placeholder="请选择数值或布尔型指标" @change="changeMetric">
            <el-option v-for="field in metrics" :key="field.key" :value="field.key"
              :label="field.name + '（' + field.serviceId + ' / ' + field.functionId + '）'" />
          </el-select>
        </el-form-item>
        <el-form-item label="报警条件" prop="value">
          <div class="comparison">
            <el-select v-model="form.operator" class="operator" aria-label="比较符">
              <el-option v-for="op in operators" :key="op" :label="op" :value="op" />
            </el-select>
            <el-select v-if="isBoolean" v-model="form.value" placeholder="选择状态" class="threshold">
              <el-option label="0（否）" :value="0" />
              <el-option label="1（是）" :value="1" />
            </el-select>
            <el-input-number v-else v-model="form.value" :controls="false" class="threshold" placeholder="阈值" aria-label="报警阈值" />
            <span>{{ metric?.unit }}</span>
          </div>
        </el-form-item>
        <el-form-item label="持续时间（分钟）" prop="duration" class="full">
          <el-input-number v-model="form.duration" :min="1" :precision="0" controls-position="right" />
          <span class="hint">每分钟以最后一次上报为准</span>
        </el-form-item>
      </section>
      <section>
        <h3>生效设置</h3>
        <el-form-item label="生效时段" prop="period" class="full">
          <div class="comparison">
            <el-time-picker v-model="form.period[0]" placeholder="开始时间" value-format="HH:mm:ss" :clearable="false" style="width: 142px" />
            <span>至</span>
            <el-time-picker v-model="form.period[1]" placeholder="结束时间" value-format="HH:mm:ss" :clearable="false" style="width: 142px" />
            <span v-if="form.period[0] > form.period[1]">次日</span>
            <el-button link type="primary" @click="form.period = ['00:00:00', '23:59:59']">全天</el-button>
          </div>
        </el-form-item>
        <el-form-item label="沉默时间（分钟）" prop="alertSilentPeriod">
          <el-input-number v-model="form.alertSilentPeriod" :min="0" :precision="0" controls-position="right" />
          <span class="hint">同一设备触发相同规则时不重复通知</span>
        </el-form-item>
        <el-form-item label="启用规则">
          <el-switch v-model="form.status" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </section>
    </el-form>
    <template #footer>
      <el-button :disabled="saving" @click="emit('close')">取消</el-button>
      <el-button type="primary" :loading="saving" :disabled="loading" @click="submit">保存规则</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, getCurrentInstance, reactive, ref } from 'vue'
import { getProduct } from '@/api/nursing/device'
import { addRule, editRule, ruleDevices } from '@/api/nursing/alert'
import { describeProperties } from '../iot/readings'

const props = defineProps({ rule: Object, products: Array })
const emit = defineEmits(['saved', 'close'])
const { proxy } = getCurrentInstance()
const editor = ref()
const saving = ref(false)
const loading = ref(false)
const devices = ref([])
const metrics = ref([])
const r = props.rule
const form = reactive({
  alertRuleName: r.alertRuleName, productKey: r.productKey, iotId: r.iotId || '-1',
  alertDataType: r.alertDataType ?? 1, metric: r.id ? r.moduleId + ':' + r.functionId : undefined,
  operator: r.operator || '>=', value: r.value, duration: r.duration ?? 1,
  period: (r.alertEffectivePeriod || '00:00:00~23:59:59').split('~'),
  alertSilentPeriod: r.alertSilentPeriod ?? 5, status: r.status ?? 1
})
const metric = computed(() => metrics.value.find(f => f.key === form.metric))
const isBoolean = computed(() => metric.value?.dataType === 'boolean')
const operators = computed(() => isBoolean.value ? ['=', '!='] : ['>', '>=', '<', '<=', '=', '!='])
const required = message => ({ required: true, message, trigger: 'change' })
const rules = {
  alertRuleName: required('请填写规则名称'),
  alertDataType: required('请选择报警类型'),
  productKey: required('请选择所属产品'),
  iotId: required('请选择设备'),
  metric: required('请选择设备指标'),
  value: required('请设置阈值'),
  duration: required('请填写持续时间'),
  period: required('请选择生效时段'),
  alertSilentPeriod: required('请填写沉默时间')
}
let version = 0

function changeMetric() {
  form.value = undefined
  form.operator = isBoolean.value ? '=' : '>='
}

async function loadOptions(reset) {
  const current = ++version
  devices.value = []
  metrics.value = []
  if (reset) {
    form.iotId = '-1'
    form.metric = undefined
    changeMetric()
  }
  loading.value = true
  try {
    const [product, choices] = await Promise.all([getProduct(form.productKey), ruleDevices(form.productKey)])
    if (current !== version) return
    metrics.value = describeProperties(product.data, [])
      .filter(f => ['int', 'long', 'double', 'float', 'decimal', 'boolean'].includes(f.dataType?.toLowerCase()))
      .map(f => ({ ...f, key: f.serviceId + ':' + f.functionId }))
    devices.value = choices.data
    if (form.iotId !== '-1' && !devices.value.some(d => d.iotId === form.iotId)) form.iotId = undefined
    if (!metric.value) form.metric = undefined
  } finally {
    if (current === version) loading.value = false
  }
}

async function submit() {
  if (saving.value || !await editor.value.validate().catch(() => false) || !metric.value) return
  saving.value = true
  try {
    const { period, ...fields } = form
    delete fields.metric
    const data = { ...fields, moduleId: metric.value.serviceId, functionId: metric.value.functionId,
      alertEffectivePeriod: period.join('~') }
    if (r.id) await editRule(r.id, data)
    else await addRule(data)
    proxy.$modal.msgSuccess('报警规则已保存')
    emit('saved')
    emit('close')
  } catch {
    // 保留失败时的输入。
  } finally {
    saving.value = false
  }
}

if (r.productKey) loadOptions(false)
</script>

<style scoped>
.rule-form { max-height: 66vh; overflow-y: auto; padding: 2px 6px 2px 2px; }
section { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); column-gap: 22px; }
section + section { border-top: 1px solid var(--qx-border); padding-top: 16px; }
h3 { font-size: 16px; margin: 0 0 16px; font-weight: 600; color: var(--qx-ink); }
h3, .full { grid-column: 1/-1; }
.rule-form .el-form-item { min-width: 0; margin-bottom: 19px; }
.rule-form :deep(.el-form-item__content), .comparison { gap: 4px 10px; }
.comparison { display: flex; width: 100%; flex-wrap: wrap; align-items: center; }
.operator { width: 88px; }
.threshold { flex: 1; min-width: 102px; max-width: 175px; }
.hint { color: var(--qx-muted); font-size: 13px; line-height: 1.55; }
@media (max-width: 700px) {
  section { grid-template-columns: minmax(0, 1fr); }
  .comparison :deep(.el-date-editor) { flex: 1; min-width: 115px; }
  .rule-form :deep(.el-form-item__label) { margin-bottom: 5px; }
}
</style>
