<template>
  <div class="app-container">
    <el-form ref="search" v-show="showSearch" :model="query" inline @submit.prevent="filter">
      <el-form-item label="长者姓名" prop="elderName">
        <el-input v-model.trim="query.elderName" clearable maxlength="50" placeholder="请输入长者姓名" autocomplete="off" />
      </el-form-item>
      <el-form-item label="风险等级" prop="riskLevel">
        <el-select v-model="query.riskLevel" clearable placeholder="全部等级" style="width: 140px">
          <el-option v-for="(risk, key) in risks" :key="key" :value="key" :label="risk.label" />
        </el-select>
      </el-form-item>
      <el-form-item label="入住情况" prop="admissionStatus">
        <el-select v-model="query.admissionStatus" clearable placeholder="全部状态" style="width: 140px">
          <el-option v-for="(label, value) in admission" :key="value" :value="value" :label="label" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" native-type="submit">搜索</el-button>
        <el-button icon="Refresh" @click="reset">重置</el-button>
      </el-form-item>
    </el-form>
    <el-row class="mb8">
      <el-button v-hasPermi="['nursing:healthAssessment:add']" type="primary" icon="Plus" @click="applying = true">发起评估</el-button>
      <right-toolbar v-model:showSearch="showSearch" @queryTable="load" />
    </el-row>
    <el-table v-loading="loading" :data="rows">
      <template #empty>
        <ListEmpty :loading="loading" :failed="failed" description="暂无符合条件的评估记录" @retry="load" />
      </template>
      <el-table-column label="长者姓名" prop="elderName" min-width="105" show-overflow-tooltip />
      <el-table-column label="性别" width="65" align="center">
        <template #default="{ row }">{{ ['男', '女'][row.gender] || '—' }}</template>
      </el-table-column>
      <el-table-column label="年龄" prop="age" width="65" align="center" />
      <el-table-column label="健康评分" prop="healthScore" min-width="90" align="center" />
      <el-table-column label="风险等级" width="105" align="center">
        <template #default="{ row }">
          <el-tag :type="risks[row.riskLevel]?.type">{{ risks[row.riskLevel]?.label || '—' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="入住建议" min-width="110">
        <template #default="{ row }">{{ suggestion[row.suggestionForAdmission] || '—' }}</template>
      </el-table-column>
      <el-table-column label="推荐护理等级" prop="nursingLevelName" min-width="130" />
      <el-table-column label="入住情况" min-width="90">
        <template #default="{ row }">{{ admission[row.admissionStatus] || '—' }}</template>
      </el-table-column>
      <el-table-column label="评估时间" prop="assessmentTime" width="174" />
      <el-table-column label="操作" fixed="right" align="center" width="88">
        <template #default="{ row }">
          <el-button v-hasPermi="['nursing:healthAssessment:query']" type="primary" link icon="View" @click="detail.open(row.id)">查看</el-button>
        </template>
      </el-table-column>
    </el-table>
    <pagination v-show="total" :total="total" v-model:page="query.pageNum" v-model:limit="query.pageSize" @pagination="load" />
    <AssessmentForm v-if="applying" @close="applying = false" @saved="saved" />
    <AssessmentDetail ref="detail" />
  </div>
</template>

<script setup name="HealthAssessment">
import { onActivated, onDeactivated, reactive, ref } from 'vue'
import { checkPermi } from '@/utils/permission'
import { listAssessments } from '@/api/nursing/healthAssessment'
import { admission, risks, suggestion } from './report'
import ListEmpty from '../ListEmpty.vue'
import AssessmentForm from './AssessmentForm.vue'
import AssessmentDetail from './AssessmentDetail.vue'

const search = ref()
const detail = ref()
const applying = ref(false)
const showSearch = ref(true)
const loading = ref(false)
const failed = ref(false)
const rows = ref([])
const total = ref(0)
const query = reactive({ pageNum: 1, pageSize: 10, elderName: '', riskLevel: '', admissionStatus: null })
let sequence = 0

async function load() {
  const request = ++sequence
  loading.value = true
  failed.value = false
  try {
    const result = await listAssessments({ ...query })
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

function reset() {
  search.value.resetFields()
  filter()
}

function saved(id) {
  applying.value = false
  reset()
  if (checkPermi(['nursing:healthAssessment:query'])) detail.value.open(id)
}

load()
onActivated(() => {
  if (!loading.value) load()
})
onDeactivated(() => {
  sequence++
  loading.value = false
  failed.value = false
  applying.value = false
  rows.value = []
  total.value = 0
  query.elderName = ''
})
</script>
