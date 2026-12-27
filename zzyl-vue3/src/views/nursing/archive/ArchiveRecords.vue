<template>
  <el-table :key="section" :data="rows" :row-key="section === 'changes' ? 'revision' : 'id'" empty-text="当前范围内暂无可查看的记录">
    <template v-if="section === 'changes'">
      <el-table-column label="办理时间" min-width="150">
        <template #default="{ row }">{{ time(row.changedAt) }}</template>
      </el-table-column>
      <el-table-column label="变更事项" min-width="100">
        <template #default="{ row }">
          {{ { RENEW: '续签', MOVE: '换床', CHECKOUT: '退住' }[row.actionType] ?? '待核对' }}
        </template>
      </el-table-column>
      <el-table-column label="变更内容" min-width="230">
        <template #default="{ row }">
          <span v-if="row.actionType === 'RENEW'">合同到期时间从 {{ time(row.oldContractUntil) }} 延至 {{ time(row.newContractUntil) }}</span>
          <span v-else-if="row.actionType === 'MOVE'">{{ row.oldBedNumber }} → {{ row.newBedNumber }}</span>
          <span v-else-if="row.actionType === 'CHECKOUT'">退住并释放 {{ row.oldBedNumber }}</span>
          <span v-else>请到入住办理核对</span>
        </template>
      </el-table-column>
    </template>
    <template v-else-if="section === 'care'">
      <el-table-column label="护理项目" min-width="148">
        <template #default="{ row }">
          <strong>{{ row.projectName }}</strong>
          <small>#{{ row.id }} · {{ row.planName }}</small>
        </template>
      </el-table-column>
      <el-table-column label="计划时间" min-width="146">
        <template #default="{ row }">{{ time(row.scheduledAt) }}</template>
      </el-table-column>
      <el-table-column label="负责人" min-width="105">
        <template #default="{ row }">
          {{ row.assignee || '待分配' }}
          <small v-if="row.pendingTo">待 {{ row.pendingTo }} 接班</small>
        </template>
      </el-table-column>
      <el-table-column label="执行情况" min-width="152">
        <template #default="{ row }">
          <el-tag :type="['warning', 'success', 'danger', 'info'][row.status]">
            {{ ['待执行', '已完成', '异常', '已作废'][row.status] ?? '待核对' }}
          </el-tag>
          <small v-if="row.executedAt">{{ time(row.executedAt) }}</small>
        </template>
      </el-table-column>
    </template>
    <template v-else-if="section === 'transfers'">
      <el-table-column label="护理任务" min-width="132">
        <template #default="{ row }">{{ row.projectName }}<small>#{{ row.taskId }}</small></template>
      </el-table-column>
      <el-table-column label="分配方式" min-width="145">
        <template #default="{ row }">
          {{ ['主管分配或转派', '护理员交班', '班次自动分配'][row.kind] ?? '待核对' }}
          <small>{{ time(row.createdAt) }}</small>
        </template>
      </el-table-column>
      <el-table-column label="人员交接" min-width="120">
        <template #default="{ row }">{{ row.fromName || '未分配' }} → {{ row.toName || '—' }}</template>
      </el-table-column>
      <el-table-column label="确认情况" min-width="148">
        <template #default="{ row }">
          {{ row.cancelledAt ? '已取消' : row.confirmedAt ? '已确认' : '待确认' }}
          <small>{{ time(row.cancelledAt || row.confirmedAt) }}</small>
        </template>
      </el-table-column>
    </template>
    <template v-else-if="section === 'alerts' || section === 'personalAlerts'">
      <el-table-column label="报警记录" min-width="152">
        <template #default="{ row }">
          <router-link :to="{ path: '/iot/alertData', query: { id: row.id } }">#{{ row.id }} {{ row.ruleName }}</router-link>
          <small>{{ time(row.createTime) }}</small>
        </template>
      </el-table-column>
      <el-table-column label="处置状态" min-width="182">
        <template #default="{ row }">
          <el-tag :type="['danger', 'success', 'warning'][row.status]">
            {{ ['未处理', '已完成', '处理中'][row.status] ?? '待核对' }}
          </el-tag>
          <el-tag v-if="row.overdue" type="danger">处理超时</el-tag>
          <small v-if="row.status === 2">{{ dutyStatus(row) }}</small>
        </template>
      </el-table-column>
      <el-table-column label="首次接单" min-width="145">
        <template #default="{ row }">
          {{ time(row.claimedAt) }}
          <small v-if="row.claimedAt">{{ row.claimedByMe ? '本人' : '其他员工' }}</small>
        </template>
      </el-table-column>
      <el-table-column label="处理记录" min-width="168">
        <template #default="{ row }">
          {{ row.processor || '—' }} {{ row.resultRecorded ? '· 结果已登记' : '' }}
          <small v-if="row.processingTime">{{ time(row.processingTime) }}</small>
        </template>
      </el-table-column>
    </template>
    <template v-else-if="section === 'assessments'">
      <el-table-column label="评估时间" min-width="158">
        <template #default="{ row }">{{ time(row.assessmentTime) }}<small>#{{ row.id }}</small></template>
      </el-table-column>
      <el-table-column label="健康评分" prop="healthScore" min-width="90" />
      <el-table-column label="风险等级" min-width="106">
        <template #default="{ row }">
          <el-tag :type="risks[row.riskLevel]?.type">{{ risks[row.riskLevel]?.label || '待核对' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="建议护理等级" prop="nursingLevelName" min-width="120" />
    </template>
    <template v-else-if="section === 'orders'">
      <el-table-column label="订单与项目" min-width="134">
        <template #default="{ row }">
          {{ row.projectName }}<small>#{{ row.id }} · {{ money(row.amount) }}</small>
        </template>
      </el-table-column>
      <el-table-column label="期望服务时间" min-width="148">
        <template #default="{ row }">{{ time(row.serviceTime) }}</template>
      </el-table-column>
      <el-table-column label="订单状态" min-width="142">
        <template #default="{ row }">
          {{ orderStatus(row.status) }}
          <small v-if="row.startedAt">{{ time(row.startedAt) }} 开始</small>
          <small v-if="row.status === 1 && row.completedAt">{{ time(row.completedAt) }} 完成</small>
          <small v-if="row.status === 4 && row.abortedAt">{{ time(row.abortedAt) }} 中止</small>
        </template>
      </el-table-column>
      <el-table-column label="账单与核对情况" min-width="182">
        <template #default="{ row }">
          <span v-if="row.status === 1 && row.billId">#{{ row.billId }} · {{ money(row.billAmount) }}</span>
          <small>{{ billStatus(row) }}</small>
        </template>
      </el-table-column>
    </template>
  </el-table>
</template>

<script setup>
import { risks } from '../healthAssessment/report'
import { billStatus, dutyStatus, money, orderStatus, time } from './useArchive'

defineProps({ section: String, rows: Array })
</script>

<style scoped>
small { display: block; color: var(--el-text-color-regular); font-size: 12px; }
a { color: var(--el-color-primary); text-decoration: underline; text-underline-offset: 3px; }
</style>
