<template>
  <div class="app-container">
    <el-form v-show="showSearch" :model="query" :inline="true" @submit.prevent="search">
      <el-form-item label="规则名称">
        <el-input v-model.trim="query.alertRuleName" placeholder="请输入规则名称" clearable @keyup.enter="search" />
      </el-form-item>
      <el-form-item label="所属产品">
        <el-select v-model="query.productKey" clearable filterable style="width: 178px" placeholder="全部产品">
          <el-option v-for="p in products" :key="p.productId" :label="p.name" :value="p.productId" />
        </el-select>
      </el-form-item>
      <el-form-item label="指标名称">
        <el-input v-model.trim="query.functionName" placeholder="请输入指标名称" clearable @keyup.enter="search" />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="query.status" style="width: 118px" clearable placeholder="全部状态">
          <el-option label="启用" :value="1" />
          <el-option label="禁用" :value="0" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="search">搜索</el-button>
        <el-button icon="Refresh" @click="reset">重置</el-button>
      </el-form-item>
    </el-form>
    <el-row :gutter="10" class="mb8">
      <el-col :span="1.5">
        <el-button v-hasPermi="['nursing:alertRule:add']" type="primary" plain icon="Plus" @click="edit()">新增规则</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button v-hasPermi="['nursing:alertRule:assign']" plain icon="User" @click="assigning = true">接收人设置</el-button>
      </el-col>
      <right-toolbar v-model:showSearch="showSearch" @queryTable="reload" />
    </el-row>
    <el-table v-loading="loading" :data="rows" row-key="id" empty-text="暂无符合条件的报警规则">
      <el-table-column label="规则名称" prop="alertRuleName" min-width="150" show-overflow-tooltip />
      <el-table-column label="报警类型" width="103">
        <template #default="{ row }">
          <el-tag :type="row.alertDataType ? 'info' : 'warning'">{{ row.alertDataType ? '设备异常' : '老人异常' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="产品 / 设备" min-width="155" show-overflow-tooltip>
        <template #default="{ row }">
          <div>{{ row.productName }}</div><small>{{ row.deviceName }}</small>
        </template>
      </el-table-column>
      <el-table-column label="触发条件" min-width="158" show-overflow-tooltip>
        <template #default="{ row }">
          <div>{{ row.functionName }} {{ row.operator }} {{ row.value }}</div>
          <small>持续 {{ row.duration }} 分钟</small>
        </template>
      </el-table-column>
      <el-table-column label="生效时段" width="166" prop="alertEffectivePeriod" />
      <el-table-column label="沉默时间" width="93">
        <template #default="{ row }">{{ row.alertSilentPeriod }} 分钟</template>
      </el-table-column>
      <el-table-column label="启用" width="78" align="center">
        <template #default="{ row }">
          <span v-if="row.offlineSample">不执行</span>
          <el-switch v-else :model-value="row.status" :active-value="1" :inactive-value="0" :loading="changing === row.id"
            :disabled="!canEdit || changing !== null" @change="toggle(row)" />
        </template>
      </el-table-column>
      <el-table-column label="操作" align="center" width="118" fixed="right">
        <template #default="{ row }">
          <el-tag v-if="row.offlineSample" type="info" size="small">离线样例</el-tag>
          <template v-else>
            <el-button v-hasPermi="['nursing:alertRule:edit']" type="primary" link @click="edit(row.id)">编辑</el-button>
            <el-button v-hasPermi="['nursing:alertRule:remove']" type="danger" link @click="remove(row)">删除</el-button>
          </template>
        </template>
      </el-table-column>
    </el-table>
    <pagination v-show="total > 0" v-model:page="query.pageNum" v-model:limit="query.pageSize" :total="total" @pagination="refresh" />
    <rule-editor v-if="editing" :rule="editing" :products="products" @close="editing = null" @saved="search" />
    <receiver-editor v-if="assigning" @close="assigning = false" />
  </div>
</template>

<script setup name="AlertRule">
import { getCurrentInstance, ref } from 'vue'
import { checkPermi } from '@/utils/permission'
import { listProducts } from '@/api/nursing/device'
import { listRules, getRule, removeRule, setRuleStatus } from '@/api/nursing/alert'
import { useMonitorList } from '../iot/useMonitorList'
import RuleEditor from './RuleEditor.vue'
import ReceiverEditor from './ReceiverEditor.vue'

const { proxy } = getCurrentInstance()
const { query, rows, total, loading, search, refresh, reset, afterRemove } = useMonitorList(listRules, {
  alertRuleName: '', functionName: '', productKey: undefined, status: undefined
})
const canEdit = checkPermi(['nursing:alertRule:edit'])
const showSearch = ref(true)
const editing = ref(null)
const products = ref([])
const changing = ref(null)
const assigning = ref(false)

async function reload() {
  refresh()
  products.value = (await listProducts()).data
}

async function edit(id) {
  if (!products.value.length) return proxy.$modal.msgWarning('产品目录为空，请先到设备管理同步产品。')
  const rule = id ? (await getRule(id)).data : {}
  if (rule.offlineSample) return proxy.$modal.msgWarning('离线样例仅供查看，请选择其他报警规则。')
  editing.value = rule
}

async function toggle(row) {
  if (changing.value !== null) return
  const action = row.status ? '禁用' : '启用'
  changing.value = row.id
  try {
    await proxy.$modal.confirm(`确认${action}“${row.alertRuleName}”吗？`)
    await setRuleStatus(row.id, row.status ? 0 : 1)
    proxy.$modal.msgSuccess(`已${action}`)
    await refresh()
  } catch {
    // 取消或失败时保持列表中的原状态。
  } finally {
    changing.value = null
  }
}

async function remove(row) {
  if (!await proxy.$modal.confirm(`确认删除“${row.alertRuleName}”吗？历史报警将保留。`).catch(() => false)) return
  await removeRule(row.id)
  proxy.$modal.msgSuccess('已删除规则')
  await afterRemove()
}

reload()
</script>

<style scoped>
small { color: var(--el-text-color-secondary); }
</style>
