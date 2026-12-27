<template>
  <div class="app-container">
    <el-form ref="search" :model="query" inline v-show="showSearch" @submit.prevent="filter">
      <el-form-item label="入住状态" prop="scope">
        <el-select v-model="query.scope" style="width: 166px" @change="filter">
          <el-option label="已登记（未退住）" value="OPEN" />
          <el-option label="30 天内到期" value="DUE30" />
          <el-option label="7 天内到期" value="DUE7" />
          <el-option v-for="(label, state) in stayStates" :key="state" :value="state" :label="label" />
        </el-select>
      </el-form-item>
      <el-form-item label="长者姓名" prop="elderName">
        <el-input v-model.trim="query.elderName" placeholder="姓名关键词" clearable maxlength="50" />
      </el-form-item>
      <el-form-item label="身份证号" prop="idNumber">
        <el-input v-model.trim="query.idNumber" placeholder="完整身份证号" clearable maxlength="18" autocomplete="off" />
      </el-form-item>
      <el-form-item>
        <el-button icon="Search" type="primary" native-type="submit">搜索</el-button>
        <el-button icon="Refresh" @click="reset">重置</el-button>
      </el-form-item>
    </el-form>
    <el-row class="mb8">
      <el-button v-hasPermi="['nursing:checkIn:add']" icon="Plus" type="primary" @click="applying = true">发起入住申请</el-button>
      <right-toolbar v-model:showSearch="showSearch" @queryTable="load" />
    </el-row>
    <el-table v-loading="loading" :data="rows">
      <template #empty>
        <ListEmpty :loading="loading" :failed="failed" description="暂无符合条件的入住记录" @retry="load" />
      </template>
      <el-table-column type="index" label="序号" :index="rowNumber" width="65" align="center" />
      <el-table-column label="长者姓名" prop="elderName" min-width="142" show-overflow-tooltip>
        <template #default="{ row }">
          <template v-if="canViewPortrait">
            <image-preview v-if="row.image" class="portrait" :src="row.image"
              :alt="row.elderName + '的照片'" :width="38" :height="38" />
            <el-avatar v-else :size="38" class="portrait initial" aria-hidden="true">{{ row.elderName?.[0] }}</el-avatar>
          </template>
          <strong>{{ row.elderName }}</strong>
        </template>
      </el-table-column>
      <el-table-column label="入住状态" width="126">
        <template #default="{ row }">
          <el-tag :type="row.stayState === 'ACTIVE' ? 'success' : row.stayState === 'EXPIRED' ? 'danger' : 'info'">
            {{ stayStates[row.stayState] }}
          </el-tag>
          <div v-if="reminder(row)" class="reminder" :class="{ urgent: row.daysLeft <= 7 }">{{ reminder(row) }}</div>
        </template>
      </el-table-column>
      <el-table-column label="入住床位" prop="bedNumber" min-width="105" show-overflow-tooltip />
      <el-table-column label="护理等级" prop="nursingLevelName" min-width="110" show-overflow-tooltip />
      <el-table-column label="入住期限" min-width="196">
        <template #default="{ row }">
          <div>{{ row.checkInStartTime }}</div>
          <div class="end-time">至 {{ row.checkInEndTime }}</div>
        </template>
      </el-table-column>
      <el-table-column label="身份证号" prop="elderIdCardNo" min-width="185" />
      <el-table-column label="办理人" prop="applicat" min-width="100" show-overflow-tooltip />
      <el-table-column label="办理时间" prop="createTime" width="174" />
      <el-table-column label="操作" width="170" fixed="right" align="center">
        <template #default="{ row }">
          <template v-if="canViewPortrait">
            <el-button v-if="!['CLOSED', 'REVIEW'].includes(row.stayState)" type="primary" link @click="detail.open(row.id)">查看</el-button>
            <el-button type="primary" link @click="selected = row">合同与变更</el-button>
          </template>
        </template>
      </el-table-column>
    </el-table>
    <pagination v-show="total" :total="total" v-model:page="query.pageNum" v-model:limit="query.pageSize" @pagination="load" />
    <CheckInApply v-if="applying" @close="applying = false" @saved="reset" />
    <CheckInDetail ref="detail" />
    <StayActions v-if="selected" :key="selected.id" :row="selected" @close="selected = null" @saved="changed" />
  </div>
</template>

<script setup name="CheckIn">
import ListEmpty from '../ListEmpty.vue'
import { computed, onActivated, onDeactivated, reactive, ref } from 'vue'
import { listCheckIn } from '@/api/nursing/checkIn'
import { checkPermi } from '@/utils/permission'
import { stayStates, reminder } from './fields'
import StayActions from './StayActions.vue'
import CheckInApply from './CheckInApply.vue'
import CheckInDetail from './CheckInDetail.vue'

const applying = ref(false)
const selected = ref(null)
const canViewPortrait = computed(() => checkPermi(['nursing:checkIn:query']))
const detail = ref()
const search = ref()
const showSearch = ref(true)
const rows = ref([])
const total = ref(0)
const loading = ref(false)
const failed = ref(false)
const query = reactive({ pageNum: 1, pageSize: 10, scope: 'OPEN', elderName: '', idNumber: '' })
const rowNumber = i => (query.pageNum - 1) * query.pageSize + i + 1
let sequence = 0

async function load() {
  const request = ++sequence
  loading.value = true
  failed.value = false
  try {
    const result = await listCheckIn({ ...query })
    if (request !== sequence) return
    rows.value = result.rows
    total.value = result.total
  } catch {
    if (request === sequence) {
      failed.value = true
      rows.value = []
      total.value = 0
    }
  } finally {
    if (request === sequence) loading.value = false
  }
}

function filter() {
  query.pageNum = 1
  load()
}

function changed() {
  selected.value = null
  load().then(() => {
    if (!rows.value.length && total.value > 0 && query.pageNum > 1) {
      query.pageNum = Math.ceil(total.value / query.pageSize)
      load()
    }
  })
}

function reset() {
  search.value.resetFields()
  filter()
}

load()
onActivated(() => {
  if (!loading.value) load()
})
onDeactivated(() => {
  // 离开页面时清除证件筛选，已发出的旧查询不能在返回后恢复旧结果。
  sequence++
  loading.value = false
  failed.value = false
  rows.value = []
  total.value = 0
  selected.value = null
  query.idNumber = ''
  applying.value = false
})
</script>

<style scoped>
.portrait { border-radius: 50%; vertical-align: middle; margin-right: 8px; box-shadow: none; }
.initial { background: var(--qx-tint); color: var(--qx-accent); }
strong { color: var(--qx-ink); font-weight: 600; }
.reminder { margin-top: 3px; font-size: 13px; color: color-mix(in srgb, var(--el-color-warning) 56%, var(--qx-ink)); }
.urgent { color: color-mix(in srgb, var(--el-color-danger) 68%, var(--qx-ink)); font-weight: 600; }
.end-time { color: var(--qx-muted); font-size: 13px; }
</style>
