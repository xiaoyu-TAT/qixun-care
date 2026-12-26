<template>
  <el-drawer :model-value="true" :title="device.deviceName" size="min(860px, 96vw)" append-to-body @close="emit('close')">
    <el-descriptions :column="2" border>
      <el-descriptions-item label="所属产品">{{ device.productName }}</el-descriptions-item>
      <el-descriptions-item :label="device.offlineSample ? '设备状态' : '云端状态'">
        <el-tag :type="status === 'ONLINE' ? 'success' : 'info'">{{ statuses[status] || status || '暂未获取' }}</el-tag>
      </el-descriptions-item>
      <el-descriptions-item label="设备标识码">{{ device.nodeId }}</el-descriptions-item>
      <el-descriptions-item label="接入位置 / 老人">{{ device.remark.replaceAll(',', ' / ') }}</el-descriptions-item>
      <el-descriptions-item label="设备 ID" :span="2">{{ device.iotId }}</el-descriptions-item>
      <el-descriptions-item label="接入方式">{{ device.offlineSample ? '本地历史数据' : device.managed ? '本系统注册' : '绑定已有设备' }}</el-descriptions-item>
      <el-descriptions-item label="添加时间">{{ parseTime(device.createTime) }}</el-descriptions-item>
    </el-descriptions>
    <el-tabs v-model="tab" class="details" @tab-change="loadTab">
      <el-tab-pane name="readings" :label="device.offlineSample ? '历史读数' : '运行状态'">
        <div class="toolbar">
          <span v-if="device.offlineSample">当前绑定期间的本地记录，按指标显示最近一次上报</span>
          <span v-else>设备影子中的最近一次上报</span>
          <el-button size="small" icon="Refresh" :loading="busy" @click="load">刷新</el-button>
        </div>
        <el-table v-loading="busy" :data="readings" empty-text="没有可显示的设备属性">
          <el-table-column label="指标" prop="name" min-width="120" show-overflow-tooltip />
          <el-table-column label="标识符" prop="functionId" min-width="162" show-overflow-tooltip />
          <el-table-column :label="device.offlineSample ? '最近读数' : '当前值'" min-width="105" show-overflow-tooltip>
            <template #default="{ row }">{{ displayValue(row) }}</template>
          </el-table-column>
          <el-table-column label="上报时间" width="168">
            <template #default="{ row }">{{ row.eventTime ? parseTime(row.eventTime) : '暂无上报' }}</template>
          </el-table-column>
          <el-table-column v-if="checkPermi(['nursing:data:list'])" label="操作" align="center" width="98">
            <template #default="{ row }">
              <el-button link type="primary" @click="showHistory(row)">查看数据</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
      <el-tab-pane v-if="!device.offlineSample" name="commands" label="服务调用">
        <el-radio-group v-model="hours" @change="loadCommands">
          <el-radio-button :value="1">近 1 小时</el-radio-button>
          <el-radio-button :value="24">近 24 小时</el-radio-button>
          <el-radio-button :value="168">近 7 天</el-radio-button>
        </el-radio-group>
        <el-table v-loading="querying" :data="commands" empty-text="所选时段内暂无服务调用">
          <el-table-column label="服务名称" prop="commandName" />
          <el-table-column label="调用结果">
            <template #default="{ row }">{{ row.success ? '成功' : '失败' }}</template>
          </el-table-column>
          <el-table-column label="操作人" prop="createBy" />
          <el-table-column label="调用时间" width="170">
            <template #default="{ row }">{{ parseTime(row.createTime) }}</template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>
    <history-dialog v-if="record" :record="record" @close="record = null" />
  </el-drawer>
</template>

<script setup>
import { ref } from 'vue'
import { checkPermi } from '@/utils/permission'
import HistoryDialog from '../deviceData/HistoryDialog.vue'
import { getDevice, getProduct, getProperties, getCommands } from '@/api/nursing/device'
import { describeProperties, displayValue, sampleBandReadings } from '../iot/readings'

const { device } = defineProps({ device: Object })
const emit = defineEmits(['close'])
const tab = ref('readings')
const status = ref(device.offlineSample ? 'SAMPLE' : '')
const statuses = { SAMPLE: '离线样例', ONLINE: '在线', OFFLINE: '离线', INACTIVE: '未激活', FROZEN: '已冻结' }
const busy = ref(false)
const readings = ref([])
const commands = ref([])
const hours = ref(24)
const querying = ref(false)
const record = ref(null)

function showHistory(row) {
  record.value = { ...row, alarmTime: device.offlineSample ? row.eventTime : undefined, deviceName: device.deviceName, deviceId: device.id,
    bindingVersion: device.bindingVersion, iotId: device.iotId }
}

async function load() {
  busy.value = true
  try {
    const [info, model, shadow] = await Promise.allSettled([
      getDevice(device.iotId), device.offlineSample ? null : getProduct(device.productKey), getProperties(device.iotId)
    ])
    const values = shadow.value?.data || []
    status.value = device.offlineSample ? 'SAMPLE' : info.value?.data?.deviceStatus
    readings.value = device.offlineSample ? sampleBandReadings(values) : describeProperties(model.value?.data || [], values)
  } finally {
    busy.value = false
  }
}

let version = 0
async function loadCommands() {
  const current = ++version
  commands.value = []
  querying.value = true
  try {
    const response = await getCommands(device.iotId, hours.value)
    if (current === version) commands.value = response.data
  } finally {
    if (current === version) querying.value = false
  }
}

function loadTab(name) {
  if (name === 'commands') loadCommands()
}

load()
</script>

<style scoped>
.details { margin-top: 22px; }
.toolbar { display: flex; align-items: center; justify-content: space-between; margin: 0 0 12px; color: var(--el-text-color-secondary); font-size: 14px; }
</style>
