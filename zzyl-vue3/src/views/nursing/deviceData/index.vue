<template>
  <div class="app-container">
    <el-form v-show="showSearch" :inline="true" :model="query" @submit.prevent="search">
      <el-form-item label="设备名称">
        <el-input v-model.trim="query.deviceName" placeholder="请输入设备名称" clearable @keyup.enter="search" />
      </el-form-item>
      <el-form-item label="指标标识符">
        <el-input v-model.trim="query.functionId" placeholder="例如 HeartRate" clearable @keyup.enter="search" />
      </el-form-item>
      <el-form-item label="上报时间">
        <el-date-picker v-model="range" type="datetimerange" value-format="YYYY-MM-DD HH:mm:ss"
          start-placeholder="开始时间" end-placeholder="结束时间" range-separator="至" :default-time="dayBounds" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="search">搜索</el-button>
        <el-button icon="Refresh" @click="clear">重置</el-button>
      </el-form-item>
    </el-form>
    <el-row class="mb8 toolbar">
      <span>设备上报明细</span>
      <right-toolbar v-model:showSearch="showSearch" @queryTable="refresh" />
    </el-row>
    <el-table v-loading="loading" :data="rows" row-key="id">
      <template #empty>
        <ListEmpty :loading="loading" :failed="failed" description="暂无符合条件的上报记录" @retry="refresh" />
      </template>
      <el-table-column label="上报时间" width="170">
        <template #default="{ row }">{{ parseTime(row.alarmTime) }}</template>
      </el-table-column>
      <el-table-column prop="deviceName" label="设备名称" min-width="143" show-overflow-tooltip />
      <el-table-column prop="productName" label="所属产品" min-width="132" show-overflow-tooltip />
      <el-table-column label="接入位置 / 长者" min-width="138" show-overflow-tooltip>
        <template #default="{ row }">{{ row.accessLocation.replaceAll(',', ' / ') }}</template>
      </el-table-column>
      <el-table-column prop="functionId" label="指标标识符" min-width="164" show-overflow-tooltip />
      <el-table-column label="数据值" min-width="120" show-overflow-tooltip>
        <template #default="{ row }">{{ displayValue({ functionId: row.functionId, value: row.dataValue }) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="98" align="center" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="record = row">查看数据</el-button>
        </template>
      </el-table-column>
    </el-table>
    <pagination v-show="total > 0" v-model:page="query.pageNum" v-model:limit="query.pageSize" :total="total" @pagination="refresh" />
    <history-dialog v-if="record" :record="record" :initial-range="range" @close="record = null" />
  </div>
</template>

<script setup name="Data">
import { onDeactivated, ref } from 'vue'
import { listDeviceData } from '@/api/nursing/deviceData'
import { displayValue } from '../iot/readings'
import { useMonitorList } from '../iot/useMonitorList'
import ListEmpty from '../ListEmpty.vue'
import HistoryDialog from './HistoryDialog.vue'

const record = ref(null)
const showSearch = ref(true)
const range = ref([])
const dayBounds = [new Date(2000, 0, 1, 0, 0, 0), new Date(2000, 0, 1, 23, 59, 59)]
const { query, loading, failed, rows, total, refresh, search, reset } = useMonitorList(params => listDeviceData({
  ...params, startTime: range.value?.[0], endTime: range.value?.[1]
}), { deviceName: '', functionId: '' })

function clear() {
  range.value = []
  reset()
}

onDeactivated(() => { record.value = null })
refresh()
</script>

<style scoped>
.toolbar { align-items: center; justify-content: space-between; font-size: 15px; font-weight: 600; }
</style>
