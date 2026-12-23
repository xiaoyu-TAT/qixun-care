<template>
  <el-dialog :model-value="true" :title="registration ? '注册成功' : editing ? '编辑设备' : '注册设备'"
    width="min(550px, 94vw)" append-to-body :close-on-click-modal="false" :show-close="!saving && !registration"
    :close-on-press-escape="!saving && !registration" @close="emit('close')">
    <template v-if="registration">
      <el-alert title="密钥仅显示一次，请立即保存到安全位置，供设备接入时使用。" :closable="false" type="warning" show-icon />
      <el-form label-position="top" class="credentials">
        <el-form-item label="云端设备 ID"><el-input :model-value="registration.iotId" readonly /></el-form-item>
        <el-form-item label="设备密钥">
          <el-input :model-value="registration.secret" type="password" autocomplete="off" show-password readonly />
        </el-form-item>
      </el-form>
    </template>
    <el-form v-else ref="editor" :model="form" :rules="rules" label-width="114px">
      <el-form-item v-if="!editing" label="接入方式">
        <el-radio-group v-model="imported">
          <el-radio-button :value="false">注册新设备</el-radio-button>
          <el-radio-button :value="true">绑定已有设备</el-radio-button>
        </el-radio-group>
      </el-form-item>
      <el-form-item v-if="imported && !editing" label="云端设备 ID" prop="iotId">
        <el-input v-model.trim="form.iotId" maxlength="128" placeholder="请输入 IoTDA 中的设备 ID" />
      </el-form-item>
      <el-form-item label="设备名称" prop="deviceName">
        <el-input v-model.trim="form.deviceName" maxlength="64" placeholder="请输入设备名称" />
      </el-form-item>
      <el-form-item label="所属产品" prop="productKey">
        <el-select v-model="form.productKey" :disabled="editing" filterable placeholder="请选择所属产品">
          <el-option v-for="p in products" :key="p.productId" :label="p.name" :value="p.productId" />
        </el-select>
      </el-form-item>
      <el-form-item label="设备标识码" prop="nodeId">
        <el-input v-model.trim="form.nodeId" maxlength="64" :disabled="editing" placeholder="字母、数字、短横线或下划线" />
      </el-form-item>
      <el-form-item label="设备类型" prop="locationType">
        <el-radio-group v-model="form.locationType" @change="changeType">
          <el-radio v-for="type in iot_location_type" :key="type.value" :value="Number(type.value)">{{ type.label }}</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item v-if="form.locationType === 1" label="位置层级" prop="physicalLocationType">
        <el-radio-group v-model="form.physicalLocationType" @change="loadLocations(true)">
          <el-radio v-for="(label, i) in ['楼层', '房间', '床位']" :key="label" :value="i">{{ label }}</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item :label="form.locationType ? '接入位置' : '在住老人'" prop="bindingLocation">
        <el-select v-model="form.bindingLocation" :loading="loading" clearable filterable placeholder="请选择"
          :no-data-text="form.locationType ? '暂无可选位置，请先维护房间和床位' : '暂无在住老人，请先办理入住'">
          <el-option v-for="item in locations" :key="item.id" :label="item.label.replaceAll(',', ' / ')" :value="item.id" />
        </el-select>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button v-if="registration" type="primary" @click="emit('close')">已保存密钥，关闭</el-button>
      <template v-else>
        <el-button type="primary" :loading="saving" :disabled="loading" @click="submit">{{ editing ? '保存' : imported ? '确认绑定' : '确认注册' }}</el-button>
        <el-button :disabled="saving" @click="emit('close')">取消</el-button>
      </template>
    </template>
  </el-dialog>
</template>

<script setup>
import { getCurrentInstance, reactive, ref } from 'vue'
import { listBindings, registerDevice, updateDevice } from '@/api/nursing/device'

const props = defineProps({ device: Object, products: Array })
const emit = defineEmits(['saved', 'close'])
const { proxy } = getCurrentInstance()
const { iot_location_type } = proxy.useDict('iot_location_type')
const editing = !!props.device.id
const editor = ref()
const saving = ref(false)
const loading = ref(false)
const imported = ref(false)
const registration = ref(null)
const locations = ref([])
const { id, deviceName, nodeId, productKey, locationType = 1, physicalLocationType = 1, bindingLocation } = props.device
const form = reactive({ id, deviceName, nodeId, productKey, locationType, physicalLocationType, bindingLocation })
const required = message => ({ required: true, message, trigger: 'change' })
const rules = {
  deviceName: required('请填写设备名称'),
  iotId: required('请填写云端设备 ID'),
  productKey: required('请选择所属产品'),
  nodeId: [required('请填写设备标识码'), { pattern: /^[a-zA-Z0-9_-]+$/, message: '请使用字母、数字、短横线或下划线' }],
  locationType: required('请选择设备类型'),
  bindingLocation: required('请选择老人或接入位置')
}

function changeType(type) {
  form.physicalLocationType = type === 0 ? -1 : 1
  loadLocations(true)
}

let version = 0
async function loadLocations(reset) {
  const current = ++version
  if (reset) form.bindingLocation = undefined
  locations.value = []
  loading.value = true
  try {
    const result = await listBindings(form.physicalLocationType)
    if (current !== version) return
    locations.value = result.data
    if (!locations.value.some(item => item.id === form.bindingLocation)) form.bindingLocation = undefined
  } finally {
    if (current === version) loading.value = false
  }
}

async function submit() {
  if (saving.value || !await editor.value.validate().catch(() => false)) return
  saving.value = true
  try {
    const data = { ...form, iotId: imported.value ? form.iotId : undefined }
    const result = editing ? await updateDevice(data) : await registerDevice(data)
    emit('saved')
    if (result.data?.secret) {
      registration.value = result.data
    } else {
      proxy.$modal.msgSuccess(editing ? '设备已保存' : '设备已绑定')
      emit('close')
    }
  } catch {
    // 请求拦截器已显示原因，保留已填内容。
  } finally {
    saving.value = false
  }
}

loadLocations(false)
</script>

<style scoped>
.credentials { margin-top: 18px; }
</style>
