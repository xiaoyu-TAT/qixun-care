<template>
  <div class="app-container">
    <el-form :model="queryParams" ref="queryRef" :inline="true" v-show="showSearch" label-width="68px">
      <el-form-item label="等级名称" prop="name">
        <el-input
          v-model="queryParams.name"
          placeholder="请输入等级名称"
          clearable
          @keyup.enter="handleQuery"
        />
      </el-form-item>
      <el-form-item label="护理计划" prop="planId">
        <el-select v-model="queryParams.planId" filterable clearable placeholder="请选择护理计划"
          style="width: 185px" @visible-change="refreshPlans">
          <el-option v-for="plan in plans" :key="plan.id" :label="plan.name" :value="plan.id" />
        </el-select>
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
          v-hasPermi="['nursing:level:add']"
        >新增</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button
          type="success"
          plain
          icon="Edit"
          :disabled="ids.length !== 1"
          @click="showEditor(ids[0])"
          v-hasPermi="['nursing:level:edit']"
        >修改</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button
          type="danger"
          plain
          icon="Delete"
          :disabled="!ids.length"
          @click="handleDelete()"
          v-hasPermi="['nursing:level:remove']"
        >删除</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button
          type="warning"
          plain
          icon="Download"
          @click="handleExport"
          v-hasPermi="['nursing:level:export']"
        >导出</el-button>
      </el-col>
      <right-toolbar v-model:showSearch="showSearch" @queryTable="getList"></right-toolbar>
    </el-row>

    <el-table v-loading="loading" :data="rows" @selection-change="handleSelectionChange">
      <el-table-column type="selection" width="55" align="center" />
      <el-table-column label="编号" align="center" prop="id" />
      <el-table-column label="等级名称" align="center" prop="name" min-width="120" show-overflow-tooltip />
      <el-table-column label="护理计划" align="center" prop="planName" min-width="145" show-overflow-tooltip />
      <el-table-column label="护理费用（元）" align="center" prop="fee" min-width="130">
        <template #default="{ row }">{{ row.fee.toFixed(2) }}</template>
      </el-table-column>
      <el-table-column label="状态" align="center" prop="status">
        <template #default="scope">
          <dict-tag :options="statusOptions" :value="scope.row.status"/>
        </template>
      </el-table-column>
      <el-table-column label="等级说明" align="center" prop="description" min-width="160" show-overflow-tooltip />
      <el-table-column label="操作" width="155" fixed="right" align="center" class-name="small-padding fixed-width">
        <template #default="scope">
          <el-button link type="primary" icon="Edit" @click="showEditor(scope.row.id)" v-hasPermi="['nursing:level:edit']">修改</el-button>
          <el-button link type="primary" icon="Delete" @click="handleDelete(scope.row)" v-hasPermi="['nursing:level:remove']">删除</el-button>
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

    <!-- 添加或修改护理等级对话框 -->
    <el-dialog :title="title" v-model="open" width="min(540px, 94vw)" top="6vh" append-to-body
      destroy-on-close :close-on-click-modal="false" :show-close="!saving" :close-on-press-escape="!saving">
      <el-form ref="editRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="等级名称" prop="name">
          <el-input v-model.trim="form.name" maxlength="50" placeholder="请输入等级名称" />
        </el-form-item>
        <el-form-item label="护理计划" prop="planId">
          <el-select v-model="form.planId" filterable placeholder="请选择护理计划" no-data-text="请先创建护理计划">
            <el-option v-for="plan in plans" :key="plan.id" :value="plan.id" :label="plan.name"
              :disabled="isBound(plan)">
              {{ plan.name }}{{ isBound(plan) ? '（已绑定）' : plan.status === 0 ? '（禁用）' : '' }}
            </el-option>
          </el-select>
        </el-form-item>
        <el-form-item label="护理费用" prop="fee">
          <el-input-number v-model="form.fee" :min="0" :max="99999999.99" :precision="2"
            controls-position="right" placeholder="请输入护理费用" />
          <span class="ml5">元</span>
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
        <el-form-item label="等级说明" prop="description">
          <el-input v-model="form.description" type="textarea" maxlength="255" show-word-limit placeholder="请输入内容" />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="form.remark" type="textarea" maxlength="255" show-word-limit placeholder="请输入内容" />
        </el-form-item>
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

<script setup name="Level">
import { listLevel, getLevel, delLevel, addLevel, updateLevel, getPlanOptions } from '@/api/nursing/level'
import { useNursingCrud } from '../useNursingCrud'

const plans = ref([])
const rules = {
  name: [{ required: true, whitespace: true, message: '请输入等级名称', trigger: 'blur' }],
  planId: [{ required: true, message: '请选择护理计划', trigger: 'change' }],
  fee: [{ required: true, message: '请输入护理费用', trigger: 'blur' }],
  status: [{ required: true, message: '请选择状态', trigger: 'change' }]
}

async function loadPlans() {
  plans.value = (await getPlanOptions()).data
}

function refreshPlans(visible) {
  if (visible) loadPlans().catch(() => { plans.value = [] })
}

function isBound(plan) {
  return plan.levelId != null && plan.levelId !== form.value.id
}

const {
  statusOptions, queryRef, editRef, queryParams, showSearch, rows, total, ids, loading, saving, form, open, title,
  getList, handleQuery, resetQuery, handleSelectionChange, showEditor, submitForm, handleDelete, handleExport
} = useNursingCrud({
  name: '护理等级',
  resource: 'level',
  empty: () => ({ status: 1 }),
  prepare: loadPlans,
  list: listLevel,
  detail: getLevel,
  add: addLevel,
  update: updateLevel,
  remove: delLevel
})
</script>
