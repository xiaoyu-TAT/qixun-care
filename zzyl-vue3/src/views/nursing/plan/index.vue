<template>
  <div class="app-container">
    <el-form :model="queryParams" ref="queryRef" :inline="true" v-show="showSearch">
      <el-form-item label="计划名称" prop="planName">
        <el-input
          v-model="queryParams.planName"
          placeholder="请输入计划名称"
          clearable
          @keyup.enter="handleQuery"
        />
      </el-form-item>
      <el-form-item label="排序号" prop="sortNo">
        <el-input-number v-model="queryParams.sortNo" :min="0" :max="2147483647" :precision="0"
          :controls="false" placeholder="请输入排序号" @keyup.enter="handleQuery" />
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-select v-model="queryParams.status" style="width: 150px" placeholder="全部状态" clearable>
          <el-option
            v-for="dict in statusOptions"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
        <el-button icon="Refresh" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-row :gutter="10" class="mb8">
      <el-col :span="1.5">
        <el-button
          type="primary"
          icon="Plus"
          @click="showEditor()"
          v-hasPermi="['nursing:plan:add']"
        >添加护理计划</el-button>
      </el-col>
      <right-toolbar v-model:showSearch="showSearch" @queryTable="getList"></right-toolbar>
    </el-row>

    <el-table v-loading="loading" :data="rows">
      <template #empty>
        <ListEmpty :loading="loading" :failed="failed" description="暂无符合条件的护理计划" @retry="getList" />
      </template>
      <el-table-column label="序号" align="center" type="index" :index="rowNumber" width="68" />
      <el-table-column label="计划名称" prop="planName" min-width="160" show-overflow-tooltip />
      <el-table-column label="排序号" align="center" prop="sortNo" width="100" />
      <el-table-column label="状态" align="center" prop="status" width="85">
        <template #default="scope">
          <dict-tag :options="statusOptions" :value="scope.row.status"/>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" align="center" prop="createTime" width="178">
        <template #default="{ row }">{{ parseTime(row.createTime, '{y}-{m}-{d} {h}:{i}:{s}') }}</template>
      </el-table-column>
      <el-table-column label="操作" width="284" fixed="right" align="center" class-name="small-padding fixed-width">
        <template #default="scope">
          <el-button link type="primary" icon="View" @click="showDetail(scope.row.id)" v-hasPermi="['nursing:plan:query']">查看</el-button>
          <el-button link type="primary" icon="Edit" @click="showEditor(scope.row.id)" v-hasPermi="['nursing:plan:edit']">修改</el-button>
          <el-button link :type="Number(scope.row.status) === 1 ? 'warning' : 'success'"
            :loading="changing === scope.row.id" @click="toggleStatus(scope.row)"
            v-hasPermi="['nursing:plan:edit']">{{ Number(scope.row.status) === 1 ? '禁用' : '启用' }}</el-button>
          <el-button link type="danger" icon="Delete" @click="handleDelete(scope.row)" v-hasPermi="['nursing:plan:remove']">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <pagination
      v-show="total>0"
      :total="total"
      v-model:page="queryParams.pageNum"
      v-model:limit="queryParams.pageSize"
      @pagination="getList"
    />

    <el-dialog v-model="detailOpen" title="护理计划详情" width="min(760px, 94vw)" append-to-body destroy-on-close>
      <el-descriptions v-if="detail" :column="2" border>
        <el-descriptions-item label="计划名称">{{ detail.planName }}</el-descriptions-item>
        <el-descriptions-item label="状态"><dict-tag :value="detail.status" :options="statusOptions" /></el-descriptions-item>
        <el-descriptions-item label="备注" :span="2">{{ detail.remark || '—' }}</el-descriptions-item>
      </el-descriptions>
      <el-table class="mt20" :data="detail?.projectPlans" empty-text="此计划尚未添加护理项目">
        <el-table-column label="护理项目" prop="projectName" min-width="130" />
        <el-table-column label="执行时间" prop="executeTime" min-width="130" />
        <el-table-column label="执行周期" width="98">
          <template #default="{ row }">{{ cycles[row.executeCycle] }}</template>
        </el-table-column>
        <el-table-column label="频次" width="88">
          <template #default="{ row }">{{ row.executeFrequency }} 次</template>
        </el-table-column>
        <el-table-column label="项目备注" prop="remark" min-width="115" show-overflow-tooltip />
      </el-table>
      <template #footer><el-button @click="detailOpen = false">关闭</el-button></template>
    </el-dialog>

    <!-- 添加或修改护理计划对话框 -->
    <el-dialog :title="title" v-model="open" width="min(910px, 94vw)" top="6vh" append-to-body
      destroy-on-close :close-on-click-modal="false" :show-close="!saving" :close-on-press-escape="!saving">
      <el-form ref="editRef" :model="form" :rules="rules" label-position="top" class="plan-form">
        <div class="plan-fields">
          <el-form-item label="计划名称" prop="planName">
            <el-input v-model.trim="form.planName" maxlength="255" placeholder="请输入计划名称" />
          </el-form-item>
          <el-form-item label="排序号" prop="sortNo">
            <el-input-number v-model="form.sortNo" controls-position="right" :min="0" :max="2147483647" :precision="0" />
          </el-form-item>
          <el-form-item label="状态" prop="status">
            <el-radio-group v-model="form.status">
              <el-radio v-for="dict in statusOptions" :key="dict.value" :value="dict.value">{{ dict.label }}</el-radio>
            </el-radio-group>
          </el-form-item>
        </div>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="form.remark" type="textarea" maxlength="255" show-word-limit />
        </el-form-item>
        <div class="schedule-header">
          <strong>护理项目</strong>
          <el-button type="primary" plain icon="Plus" :disabled="projects.length <= form.projectPlans.length"
            @click="addProjectRow">添加项目</el-button>
        </div>
        <p class="schedule-empty" v-if="!form.projectPlans.length">
          {{ projects.length ? '尚未添加护理项目' : '暂无可选项目，请先在护理项目中添加服务。' }}
        </p>
        <template v-else>
          <p class="schedule-help">预览从今天起 3 天的排期（上海时间）。实际排期还受入住、合同和项目生效时间限制。</p>
          <el-form-item v-if="form.projectPlans.some(item => item.executeCycle !== 0)" label="入住参考日">
            <el-date-picker v-model="referenceDay" type="date" value-format="YYYY-MM-DD" placeholder="默认今天" />
            <span class="reference-hint">仅用于每周或每月执行一次、未指定日期的预览。</span>
          </el-form-item>
        </template>
        <div v-for="(item, i) in form.projectPlans" :key="item.id ?? item.rowKey" class="schedule-item">
          <el-form-item :label="'护理项目 ' + (i + 1)" :prop="'projectPlans.' + i + '.projectId'"
            :rules="{ required: true, message: '请选择护理项目', trigger: 'change' }">
            <el-select v-model="item.projectId" filterable placeholder="请选择项目">
              <el-option v-for="project in projects" :key="project.value" :value="project.value"
                :label="project.label + (project.status === 0 ? '（禁用）' : '')"
                :disabled="form.projectPlans.some(other => other !== item && other.projectId === project.value)" />
            </el-select>
          </el-form-item>
          <el-form-item label="执行时间" :prop="'projectPlans.' + i + '.executeTime'"
            :rules="{ required: true, whitespace: true, message: '请填写执行时间', trigger: 'blur' }">
            <el-time-picker v-if="useTimePicker(item)" v-model="item.executeTime" format="HH:mm:ss"
              value-format="HH:mm:ss" placeholder="请选择时间" style="width: 100%" />
            <el-input v-else v-model="item.executeTime" maxlength="50" placeholder="请输入执行时间" />
          </el-form-item>
          <el-form-item label="执行周期">
            <el-select v-model="item.executeCycle">
              <el-option v-for="(label, value) in cycles" :key="value" :value="value" :label="label" />
            </el-select>
          </el-form-item>
          <el-form-item label="执行频次" :prop="'projectPlans.' + i + '.executeFrequency'"
            :rules="{ required: true, message: '请填写频次', trigger: 'blur' }">
            <el-input-number v-model="item.executeFrequency" :min="1" :max="Math.max(7, item.originalFrequency || 0)" :precision="0" controls-position="right" />
          </el-form-item>
          <p v-if="!useTimePicker(item)" class="schedule-help">
            {{ timeHint(item) }} 启用前，执行时间的个数须与频次一致。
          </p>
          <el-form-item label="项目备注" class="schedule-note">
            <el-input v-model.trim="item.remark" maxlength="255" placeholder="补充执行要求（选填）" />
          </el-form-item>
          <SchedulePreview v-if="open" class="schedule-preview" :item="item" :reference-day="referenceDay" />
          <el-button class="remove-item" link type="danger" icon="Delete" :aria-label="'移除第' + (i + 1) + '个项目'"
            @click="form.projectPlans.splice(i, 1)">移除</el-button>
        </div>
      </el-form>
      <template #footer>
        <div class="dialog-footer">
          <el-button :disabled="saving" @click="open = false">取消</el-button>
          <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="Plan">
import ListEmpty from '../ListEmpty.vue'
import { ref } from 'vue'
import { listPlan, getPlan, delPlan, addPlan, updatePlan } from '@/api/nursing/plan'
import { listAllProjects } from '@/api/nursing/project'
import { useTimePicker, timeHint } from './careSchedule'
import SchedulePreview from './SchedulePreview.vue'
import { useNursingCrud } from '../useNursingCrud'

const cycles = ['每天', '每周', '每月']
const detail = ref()
const detailOpen = ref(false)
const projects = ref([])
const referenceDay = ref()

async function showDetail(id) {
  const response = await getPlan(id)
  detail.value = response.data
  detailOpen.value = true
}

const rules = {
  planName: [{ required: true, whitespace: true, message: '请输入计划名称', trigger: 'blur' }],
  status: [{ required: true, message: '请选择状态', trigger: 'change' }]
}

const {
  statusOptions, queryRef, editRef, queryParams, showSearch, rows, total, changing, loading, failed, saving, form, open, title,
  getList, handleQuery, resetQuery, rowNumber, toggleStatus, showEditor, submitForm, handleDelete
} = useNursingCrud({
  name: '护理计划',
  resource: 'plan',
  empty: () => ({ sortNo: 0, status: 0, projectPlans: [] }),
  prepare: async item => {
    projects.value = (await listAllProjects()).data
    referenceDay.value = undefined
    delete item.nursingProjectPlanList
    item.projectPlans = (item.projectPlans || []).map(row => ({
      ...row,
      executeCycle: Number(row.executeCycle),
      originalFrequency: row.executeFrequency,
      legacyTime: Boolean(row.executeTime && !/^\d{2}:\d{2}:\d{2}$/.test(row.executeTime))
    }))
  },
  list: listPlan,
  detail: getPlan,
  add: addPlan,
  // 列表切换状态时不回写可能已经过期的名称、排序和备注。
  update: data => updatePlan(data.projectPlans ? data : { id: data.id, status: data.status }),
  remove: delPlan
})

let nextRow = 0
function addProjectRow() {
  form.value.projectPlans.push({
    rowKey: 'new-' + ++nextRow, executeCycle: 0, executeFrequency: 1
  })
}
</script>

<style scoped>
.plan-form { max-height: 68vh; overflow-y: auto; padding: 0 8px; }
.plan-fields, .schedule-item {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 140px 174px;
  column-gap: 16px;
}
.plan-form .el-form-item { min-width: 0; }
.plan-form :deep(.el-input-number) { width: 100%; }
.schedule-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 0;
  border-top: 1px solid var(--qx-border);
  color: var(--qx-ink);
  font-size: 16px;
}
.schedule-empty {
  margin: 0;
  padding: 28px 10px;
  border: 1px dashed var(--el-border-color);
  border-radius: 12px;
  text-align: center;
  color: var(--qx-muted);
}
.schedule-item {
  grid-template-columns: minmax(160px, 1.3fr) minmax(150px, 1fr) 116px 118px auto;
  border: 1px solid var(--qx-border);
  border-radius: 14px;
  padding: 16px;
  align-items: start;
}
.schedule-item + .schedule-item { margin-top: 16px; }
.schedule-help, .schedule-note, .schedule-preview { grid-column: 1 / -1; }
.schedule-help, .reference-hint { color: var(--qx-muted); font-size: 13px; line-height: 1.6; }
.schedule-help { margin: 0 0 16px; }
.reference-hint { margin: 6px 0 6px 10px; }
.remove-item { grid-column: 5; grid-row: 1; margin-top: 32px; }
@media (max-width: 820px) {
  .plan-fields, .schedule-item { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .plan-fields > :first-child { grid-column: 1 / -1; }
  .remove-item { grid-column: 1 / -1; grid-row: auto; justify-self: end; margin-top: 14px; }
  .reference-hint { width: 100%; margin-left: 0; }
}
@media (max-width: 540px) {
  .plan-fields, .schedule-item { grid-template-columns: minmax(0, 1fr); }
  .plan-form { padding: 0 2px; }
}
</style>
