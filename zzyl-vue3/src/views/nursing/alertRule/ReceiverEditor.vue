<template>
  <el-dialog :model-value="true" title="设置报警接收人" width="min(700px, 94vw)" append-to-body @close="emit('close')">
    <section v-loading="loading">
      <el-alert show-icon :closable="false" type="info"
        title="管理员接收全部报警。老人异常同时通知负责护理员，设备异常同时通知维修工。" />
      <p>维修工　{{ repairers.map(r => r.name).join('、') || '暂未分配，请在用户管理中分配维修工角色。' }}</p>
      <p v-if="!loading && !nurses.length">暂无护理员，请在用户管理中分配护理员角色。</p>
      <el-table :data="rows" max-height="410" row-key="elderId" empty-text="暂无在住长者">
        <el-table-column label="床位" prop="bedNumber" width="96" />
        <el-table-column label="在住长者" prop="elderName" min-width="115" />
        <el-table-column label="负责护理员" min-width="230">
          <template #default="{ row }">
            <el-select v-model="row.nurseIds" multiple filterable clearable placeholder="请选择护理员">
              <el-option v-for="n in nurses" :key="n.id" :value="n.id" :label="n.name" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="82">
          <template #default="{ row }">
            <el-button link type="primary" :loading="saving === row.elderId" :disabled="saving !== null" @click="save(row)">保存</el-button>
          </template>
        </el-table-column>
      </el-table>
    </section>
  </el-dialog>
</template>

<script setup>
import { getCurrentInstance, ref } from 'vue'
import { recipients, assignNurses } from '@/api/nursing/alert'

const emit = defineEmits(['close'])
const { proxy } = getCurrentInstance()
const loading = ref(false)
const nurses = ref([])
const repairers = ref([])
const rows = ref([])
const saving = ref(null)

async function load() {
  loading.value = true
  try {
    const { data } = await recipients()
    nurses.value = data.nurses
    repairers.value = data.repairers
    rows.value = data.assignments
  } finally {
    loading.value = false
  }
}

async function save(row) {
  saving.value = row.elderId
  try {
    await assignNurses(row.elderId, row.nurseIds)
    proxy.$modal.msgSuccess('已保存该长者的负责护理员')
  } finally {
    saving.value = null
  }
}

load()
</script>

<style scoped>
p { color: var(--qx-muted); font-size: 14px; line-height: 1.65; overflow-wrap: anywhere; }
</style>
