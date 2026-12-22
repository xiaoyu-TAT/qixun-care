<template>
  <div class="app-container">
    <el-form :model="queryParams" ref="queryRef" :inline="true" v-show="showSearch" label-width="68px">
      <el-form-item label="排序号" prop="sortNo">
        <el-input-number v-model="queryParams.sortNo" :min="0" :max="2147483647" :precision="0"
          :controls="false" placeholder="请输入排序号" @keyup.enter="handleQuery" />
      </el-form-item>
      <el-form-item label="名称" prop="planName">
        <el-input
          v-model="queryParams.planName"
          placeholder="请输入名称"
          clearable
          @keyup.enter="handleQuery"
        />
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-select v-model="queryParams.status" style="width: 150px" placeholder="请选择状态" clearable>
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
          plain
          icon="Plus"
          @click="showEditor()"
          v-hasPermi="['nursing:plan:add']"
        >新增</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button
          type="success"
          plain
          icon="Edit"
          :disabled="ids.length !== 1"
          @click="showEditor(ids[0])"
          v-hasPermi="['nursing:plan:edit']"
        >修改</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button
          type="danger"
          plain
          icon="Delete"
          :disabled="!ids.length"
          @click="handleDelete()"
          v-hasPermi="['nursing:plan:remove']"
        >删除</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button
          type="warning"
          plain
          icon="Download"
          @click="handleExport"
          v-hasPermi="['nursing:plan:export']"
        >导出</el-button>
      </el-col>
      <right-toolbar v-model:showSearch="showSearch" @queryTable="getList"></right-toolbar>
    </el-row>

    <el-table v-loading="loading" :data="rows" @selection-change="handleSelectionChange">
      <el-table-column type="selection" width="55" align="center" />
      <el-table-column label="编号" align="center" prop="id" />
      <el-table-column label="排序号" align="center" prop="sortNo" />
      <el-table-column label="名称" align="center" prop="planName" min-width="160" show-overflow-tooltip />
      <el-table-column label="状态" align="center" prop="status">
        <template #default="scope">
          <dict-tag :options="statusOptions" :value="scope.row.status"/>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="155" fixed="right" align="center" class-name="small-padding fixed-width">
        <template #default="scope">
          <el-button link type="primary" icon="Edit" @click="showEditor(scope.row.id)" v-hasPermi="['nursing:plan:edit']">修改</el-button>
          <el-button link type="primary" icon="Delete" @click="handleDelete(scope.row)" v-hasPermi="['nursing:plan:remove']">删除</el-button>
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

    <!-- 添加或修改护理计划对话框 -->
    <el-dialog :title="title" v-model="open" width="min(910px, 94vw)" top="6vh" append-to-body
      destroy-on-close :close-on-click-modal="false" :show-close="!saving" :close-on-press-escape="!saving">
      <el-form ref="editRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="排序号" prop="sortNo">
          <el-input-number v-model="form.sortNo" controls-position="right" :min="0" :max="2147483647" :precision="0" />
        </el-form-item>
        <el-form-item label="名称" prop="planName">
          <el-input v-model.trim="form.planName" maxlength="255" placeholder="请输入名称" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio
              v-for="dict in statusOptions"
              :key="dict.value"
              :value="Number(dict.value)"
            >{{dict.label}}</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="form.remark" type="textarea" maxlength="255" show-word-limit placeholder="请输入内容" />
        </el-form-item>
        <div class="schedule-header">
          <strong>护理项目</strong>
          <el-button type="primary" plain icon="Plus" :disabled="projects.length <= form.nursingProjectPlanList.length"
            @click="addProjectRow">添加项目</el-button>
        </div>
        <p class="schedule-empty" v-if="!form.nursingProjectPlanList.length">
          {{ projects.length ? '可添加护理项目，并设置执行时间、周期和频次。' : '暂无可选项目，请先在护理项目中新增服务。' }}
        </p>
        <div v-for="(item, i) in form.nursingProjectPlanList" :key="item.id ?? item.rowKey" class="schedule-item">
          <el-form-item label="护理项目" :prop="'nursingProjectPlanList.' + i + '.projectId'"
            :rules="{ required: true, message: '请选择护理项目', trigger: 'change' }">
            <el-select v-model="item.projectId" filterable placeholder="请选择项目">
              <el-option v-for="project in projects" :key="project.id" :value="project.id"
                :label="project.name + (project.status === 0 ? '（禁用）' : '')"
                :disabled="form.nursingProjectPlanList.some(other => other !== item && other.projectId === project.id)" />
            </el-select>
          </el-form-item>
          <el-form-item label="执行时间" :prop="'nursingProjectPlanList.' + i + '.executeTime'"
            :rules="{ required: true, whitespace: true, message: '请填写执行时间', trigger: 'blur' }">
            <el-input v-model.trim="item.executeTime" maxlength="50" placeholder="如 08:00、18:00" />
          </el-form-item>
          <el-form-item label="执行周期">
            <el-select v-model="item.executeCycle">
              <el-option v-for="(label, value) in ['每天', '每周', '每月']" :key="value" :value="value" :label="label" />
            </el-select>
          </el-form-item>
          <el-form-item label="执行频次" :prop="'nursingProjectPlanList.' + i + '.executeFrequency'"
            :rules="{ required: true, message: '请填写频次', trigger: 'blur' }">
            <el-input-number v-model="item.executeFrequency" :min="1" :max="2147483647" :precision="0" controls-position="right" />
          </el-form-item>
          <el-button link type="danger" icon="Delete" :aria-label="'移除第' + (i + 1) + '个项目'"
            @click="form.nursingProjectPlanList.splice(i, 1)">移除</el-button>
        </div>
      </el-form>
      <template #footer>
        <div class="dialog-footer">
          <el-button type="primary" :loading="saving" @click="submitForm">确 定</el-button>
          <el-button :disabled="saving" @click="open = false">取 消</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="Plan">
import { listPlan, getPlan, delPlan, addPlan, updatePlan, getProjectOptions } from '@/api/nursing/plan'
import { useNursingCrud } from '../useNursingCrud'

const projects = ref([])
const rules = {
  planName: [{ required: true, whitespace: true, message: '请输入计划名称', trigger: 'blur' }],
  status: [{ required: true, message: '请选择状态', trigger: 'change' }]
}

const {
  statusOptions, queryRef, editRef, queryParams, showSearch, rows, total, ids, loading, saving, form, open, title,
  getList, handleQuery, resetQuery, handleSelectionChange, showEditor, submitForm, handleDelete, handleExport
} = useNursingCrud({
  name: '护理计划',
  resource: 'plan',
  empty: () => ({ sortNo: 0, status: 0, nursingProjectPlanList: [] }),
  prepare: async item => {
    projects.value = (await getProjectOptions()).data
    item.nursingProjectPlanList ??= []
  },
  list: listPlan,
  detail: getPlan,
  add: addPlan,
  update: updatePlan,
  remove: delPlan
})

let nextRow = 0
function addProjectRow() {
  form.value.nursingProjectPlanList.push({
    rowKey: 'new-' + ++nextRow, executeCycle: 0, executeFrequency: 1
  })
}
</script>

<style scoped>
.schedule-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 0;
  border-top: 1px solid var(--el-border-color-lighter);
}
.schedule-empty {
  color: var(--el-text-color-secondary);
  text-align: center;
}
.schedule-item {
  display: grid;
  grid-template-columns: minmax(160px, 1.4fr) minmax(146px, 1fr) 118px 124px 74px;
  align-items: center;
  gap: 0 12px;
}
.schedule-item .el-form-item {
  display: block;
  min-width: 0;
}
.schedule-item :deep(.el-form-item__label) {
  width: auto !important;
  justify-content: flex-start;
}
.schedule-item :deep(.el-input-number) {
  width: 100%;
}
@media (max-width: 810px) {
  .schedule-item {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    border-top: 1px solid var(--el-border-color-lighter);
    padding: 10px 0;
  }
}
</style>
