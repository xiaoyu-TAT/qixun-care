<template>
  <div class="app-container">
    <el-form v-show="showSearch" :inline="true" :model="query" @submit.prevent="search">
      <el-form-item label="设备名称">
        <el-input v-model.trim="query.deviceName" clearable placeholder="请输入设备名称" @keyup.enter="search" />
      </el-form-item>
      <el-form-item label="所属产品">
        <el-select v-model="query.productKey" clearable filterable placeholder="全部产品" style="width: 188px">
          <el-option v-for="p in products" :key="p.productId" :label="p.name" :value="p.productId" />
        </el-select>
      </el-form-item>
      <el-form-item label="设备类型">
        <el-select v-model="query.locationType" clearable placeholder="全部类型" style="width: 135px">
          <el-option v-for="type in iot_location_type" :key="type.value" :label="type.label" :value="Number(type.value)" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="search">搜索</el-button>
        <el-button icon="Refresh" @click="reset">重置</el-button>
      </el-form-item>
    </el-form>
    <el-row :gutter="10" class="mb8">
      <el-col :span="1.5">
        <el-button v-hasPermi="['nursing:device:add']" type="primary" icon="Plus" @click="edit()">注册设备</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button v-hasPermi="['nursing:device:sync']" icon="Refresh" :loading="syncing" @click="sync">同步产品</el-button>
      </el-col>
      <right-toolbar v-model:showSearch="showSearch" @queryTable="reload" />
    </el-row>
    <el-table v-loading="loading" :data="rows" row-key="id">
      <template #empty>
        <ListEmpty :loading="loading" :failed="failed" description="暂无符合条件的设备" @retry="refresh" />
      </template>
      <el-table-column type="index" label="序号" align="center" width="55" :index="i => (query.pageNum - 1) * query.pageSize + i + 1" />
      <el-table-column label="设备名称" prop="deviceName" min-width="146" show-overflow-tooltip />
      <el-table-column label="设备标识码" prop="nodeId" min-width="132" show-overflow-tooltip />
      <el-table-column label="所属产品" prop="productName" min-width="128" show-overflow-tooltip />
      <el-table-column label="设备类型" align="center" width="94">
        <template #default="{ row }"><dict-tag :options="iot_location_type" :value="row.locationType" /></template>
      </el-table-column>
      <el-table-column label="接入位置 / 长者" prop="remark" min-width="128" show-overflow-tooltip>
        <template #default="{ row }">{{ row.remark.replaceAll(',', ' / ') }}</template>
      </el-table-column>
      <el-table-column label="添加时间" width="164">
        <template #default="{ row }">{{ parseTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" align="center" fixed="right" :width="rows.some(item => item.haveEntranceGuard) ? 202 : 152">
        <template #default="{ row }">
          <el-button v-hasPermi="['nursing:device:query']" link type="primary" @click="detail = row">查看</el-button>
          <el-tag v-if="row.offlineSample" class="sample-label" type="info" size="small">离线样例</el-tag>
          <template v-else>
            <el-button v-hasPermi="['nursing:device:edit']" link type="primary" @click="edit(row)">编辑</el-button>
            <el-button v-if="row.haveEntranceGuard" v-hasPermi="['nursing:device:open']" link type="primary" @click="open(row)">开门</el-button>
            <el-button v-hasPermi="['nursing:device:remove']" link type="danger" @click="remove(row)">{{ row.managed ? '删除' : '解绑' }}</el-button>
          </template>
        </template>
      </el-table-column>
    </el-table>
    <pagination v-show="total > 0" v-model:page="query.pageNum" v-model:limit="query.pageSize" :total="total" @pagination="refresh" />
    <device-editor v-if="editing" :device="editing" :products="products" @close="editing = null" @saved="search" />
    <device-detail v-if="detail" :device="detail" @close="detail = null" />
  </div>
</template>

<script setup name="Device">
import { getCurrentInstance, onDeactivated, ref } from 'vue'
import { listDevices, listProducts, syncProducts, removeDevice, openDoor } from '@/api/nursing/device'
import { useMonitorList } from '../iot/useMonitorList'
import ListEmpty from '../ListEmpty.vue'
import DeviceEditor from './DeviceEditor.vue'
import DeviceDetail from './DeviceDetail.vue'

const { proxy } = getCurrentInstance()
const { iot_location_type } = proxy.useDict('iot_location_type')
const { query, rows, total, loading, failed, refresh, search, reset, afterRemove } = useMonitorList(listDevices, {
  deviceName: '', productKey: undefined, locationType: undefined
})
const showSearch = ref(true)
const products = ref([])
const syncing = ref(false)
const editing = ref(null)
const detail = ref(null)

async function reload() {
  refresh()
  products.value = (await listProducts()).data
}

async function sync() {
  syncing.value = true
  try {
    products.value = (await syncProducts()).data
    proxy.$modal.msgSuccess(`已同步 ${products.value.length} 款产品`)
  } finally {
    syncing.value = false
  }
}

function edit(row) {
  if (!products.value.length) return proxy.$modal.msgWarning('产品目录为空，请先同步产品。')
  editing.value = row || {}
}

async function remove(row) {
  const action = row.managed ? '删除' : '解绑'
  const impact = row.managed ? '云端设备也将删除，原密钥会失效。' : '云端设备和密钥会保留。'
  if (!await proxy.$modal.confirm(`确认${action}“${row.deviceName}”吗？${impact}`).catch(() => false)) return
  await removeDevice(row.iotId)
  proxy.$modal.msgSuccess(`已${action}`)
  await afterRemove()
}

async function open(row) {
  if (!await proxy.$modal.confirm(`确认打开“${row.deviceName}”吗？`).catch(() => false)) return
  const result = await openDoor(row.iotId)
  if (result.data === 1) proxy.$modal.msgSuccess('开门成功')
  else proxy.$modal.msgError('开门失败，请检查门禁状态后再试。')
}

onDeactivated(() => { detail.value = null })
reload()
</script>

<style scoped>
.sample-label { margin-left: 10px; }
</style>
