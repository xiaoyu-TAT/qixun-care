<template>
  <div class="app-container">
    <el-form :model="queryParams" ref="queryRef" :inline="true" v-show="showSearch" label-width="68px">
      <el-form-item label="名称" prop="name">
        <el-input
          v-model.trim="queryParams.name"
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
          v-hasPermi="['nursing:project:add']"
        >新增</el-button>
      </el-col>
      <right-toolbar v-model:showSearch="showSearch" @queryTable="getList"></right-toolbar>
    </el-row>

    <el-table v-loading="loading" :data="rows">
      <template #empty>
        <ListEmpty :loading="loading" :failed="failed" description="暂无符合条件的护理项目" @retry="getList" />
      </template>
      <el-table-column label="序号" align="center" type="index" :index="rowNumber" width="54" />
      <el-table-column label="项目图片" align="center" prop="image" width="94" class-name="small-padding">
        <template #default="{ row }">
          <image-preview v-if="row.image" :src="row.image" :alt="row.name" :width="68" :height="60" />
          <span v-else>—</span>
        </template>
      </el-table-column>
      <el-table-column label="名称" align="center" prop="name" min-width="110" show-overflow-tooltip />
      <el-table-column label="排序号" align="center" prop="orderNo" width="68" />
      <el-table-column label="单位" align="center" prop="unit" width="54" show-overflow-tooltip />
      <el-table-column label="价格（元）" align="center" prop="price" width="94">
        <template #default="{ row }">{{ row.price == null ? '—' : row.price.toFixed(2) }}</template>
      </el-table-column>
      <el-table-column label="护理要求" prop="nursingRequirement" min-width="186" class-name="small-padding" show-overflow-tooltip>
        <template #default="{ row }"><div class="description">{{ row.nursingRequirement || '—' }}</div></template>
      </el-table-column>
      <el-table-column label="状态" align="center" prop="status" width="68">
        <template #default="scope">
          <dict-tag :options="statusOptions" :value="scope.row.status"/>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" align="center" prop="createTime" width="108">
        <template #default="{ row }">
          <div>{{ parseTime(row.createTime, '{y}-{m}-{d}') }}</div>
          <span>{{ parseTime(row.createTime, '{h}:{i}:{s}') }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="190" fixed="right" align="center" class-name="small-padding fixed-width">
        <template #default="scope">
          <el-button link type="primary" icon="Edit" @click="showEditor(scope.row.id)" v-hasPermi="['nursing:project:edit']">修改</el-button>
          <el-button link :type="Number(scope.row.status) === 1 ? 'warning' : 'success'"
            :loading="changing === scope.row.id" @click="toggleStatus(scope.row)"
            v-hasPermi="['nursing:project:edit']">{{ Number(scope.row.status) === 1 ? '禁用' : '启用' }}</el-button>
          <el-button link type="danger" icon="Delete" @click="handleDelete(scope.row)" v-hasPermi="['nursing:project:remove']">删除</el-button>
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

    <!-- 添加或修改护理项目对话框 -->
    <el-dialog :title="title" v-model="open" width="min(540px, 94vw)" top="6vh" append-to-body destroy-on-close :close-on-click-modal="false" :show-close="!saving" :close-on-press-escape="!saving">
      <el-form ref="editRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="名称" prop="name">
          <el-input v-model.trim="form.name" maxlength="100" placeholder="请输入名称" />
        </el-form-item>
        <el-form-item label="排序号" prop="orderNo">
          <el-input-number v-model="form.orderNo" :min="0" :max="2147483647" :precision="0" controls-position="right" />
        </el-form-item>
        <el-form-item label="单位" prop="unit">
          <el-input v-model.trim="form.unit" maxlength="50" placeholder="请输入单位" />
        </el-form-item>
        <el-form-item label="价格" prop="price">
          <el-input-number v-model="form.price" :min="0" :max="99999999.99" :precision="2" controls-position="right" />
          <span class="ml5">元</span>
        </el-form-item>
        <el-form-item label="图片" prop="image">
          <image-upload v-model="form.image" :limit="1" :data="{ category: 'nursing-project' }" />
        </el-form-item>
        <el-form-item label="护理要求" prop="nursingRequirement">
          <el-input v-model="form.nursingRequirement" type="textarea" maxlength="255" show-word-limit placeholder="请输入内容" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio
              v-for="dict in statusOptions"
              :key="dict.value"
              :value="dict.value"
            >{{dict.label}}</el-radio>
          </el-radio-group>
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

<script setup name="Project">
import ListEmpty from '../ListEmpty.vue'
import { listProject, getProject, delProject, addProject, updateProject } from '@/api/nursing/project'
import { useNursingCrud } from '../useNursingCrud'

const rules = {
  name: [{ required: true, whitespace: true, message: '请输入护理项目名称', trigger: 'blur' }],
  status: [{ required: true, message: '请选择状态', trigger: 'change' }]
}

const {
  statusOptions, queryRef, editRef, queryParams, showSearch, rows, total, changing, loading, failed, saving, form, open, title,
  getList, handleQuery, resetQuery, rowNumber, toggleStatus, showEditor, submitForm, handleDelete
} = useNursingCrud({
  name: '护理项目',
  resource: 'project',
  empty: () => ({ orderNo: 0, status: 1 }),
  list: listProject,
  detail: getProject,
  add: addProject,
  update: updateProject,
  remove: delProject
})
</script>

<style scoped>
.description {
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 3;
  overflow: hidden;
  white-space: normal;
  line-height: 20px;
}
</style>
