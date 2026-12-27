<template>
  <el-dialog :title="labels[mode]" :model-value="true" width="min(94vw, 510px)" top="6vh"
    append-to-body :close-on-click-modal="false" :close-on-press-escape="!saving" :show-close="!saving"
    @close="close">
    <div class="content">
      <section class="task">
        <h3>{{ row.projectName }}</h3>
        <p>{{ row.elderName }} · {{ row.bedNumber }} 床</p>
        <p>计划时间　{{ time(row.scheduledAt) }}</p>
        <p>负责人　{{ row.assigneeName || '待分配' }}</p>
      </section>
      <template v-if="mode === 'detail'">
        <p>护理计划　{{ row.planName }}</p>
        <p>提醒时限　{{ time(row.dueAt) }}</p>
        <p>任务状态　{{ statuses[row.status] }}</p>
        <p v-if="row.executedAt">记录时间　{{ time(row.executedAt) }}</p>
        <p v-if="row.note" class="note">内部备注　{{ row.note }}</p>
        <h4>分配与交班记录</h4>
        <p v-if="loading">正在加载…</p>
        <p v-else-if="!history.length && !failed">暂无分配记录</p>
        <ol v-else class="history">
          <li v-for="item in history" :key="item.id">
            <strong>{{ kinds[item.kind] }} · {{ item.fromName ? item.fromName + ' → ' : '' }}{{ item.toName }}</strong>
            <p>{{ time(item.createdAt) }} · {{ item.operatorName }}</p>
            <p v-if="item.kind === 1">
              <span v-if="item.confirmedAt">已确认　{{ time(item.confirmedAt) }}</span>
              <span v-else-if="item.cancelledAt">已取消　{{ time(item.cancelledAt) }}</span>
              <span v-else>等待接班确认</span>
            </p>
          </li>
        </ol>
      </template>

      <template v-else-if="chooseNurse">
        <p v-if="mode === 'handover'">对方确认接班前，仍由你负责此任务。</p>
        <p v-if="row.pendingToId" class="warning">重新分配将取消等待中的交班申请。</p>
        <label>选择{{ mode === 'assign' ? '负责人' : '接班人' }}</label>
        <el-select v-model="form.userId" placeholder="选择护理员" filterable :disabled="saving || failed"
          :loading="loading" no-data-text="暂无可选护理员，请联系管理员核对岗位和权限。">
          <el-option v-for="nurse in nurses" :key="nurse.id" :value="nurse.id"
            :label="nurse.name + (nurse.recommended ? ' · 负责该长者报警' : '')" />
        </el-select>
        <template v-if="mode === 'assign'">
          <el-checkbox v-model="form.saveDuty" :disabled="saving">同时设为 {{ shifts[row.shiftNo] }} 默认负责人</el-checkbox>
          <p>不勾选时只分配本次任务。勾选后，本次入住后续生成的同班次任务还会按轮班安排确定值班人。</p>
        </template>
      </template>

      <template v-else-if="mode === 'execute'">
        <p v-if="row.pendingToId" class="warning">提交执行记录将取消等待中的交班申请。</p>
        <el-radio-group v-model="form.abnormal" :disabled="saving" aria-label="执行结果">
          <el-radio :value="false">正常完成</el-radio>
          <el-radio :value="true">执行异常</el-radio>
        </el-radio-group>
        <label>内部备注{{ form.abnormal ? '（必填）' : '（选填）' }}</label>
        <el-input v-model="form.note" type="textarea" :rows="4" :disabled="saving" maxlength="500" show-word-limit
          placeholder="请简述本次护理情况，不填写证件号和联系方式" />
        <p>提交后家属可见项目、时间和结果，内部备注仅供员工查看。</p>
      </template>

      <p v-else-if="mode === 'confirm'">接班后由你负责这项任务，原负责人将不再有权执行。</p>
      <p v-else-if="mode === 'withdraw'">撤回后仍由你负责该任务，{{ row.pendingName }} 将无法继续接班。</p>
      <el-button v-if="failed" type="primary" plain @click="load">重新加载</el-button>
      <p v-if="error" class="warning" role="alert">{{ error }}</p>
    </div>
    <template #footer>
      <div class="buttons">
        <el-button :disabled="saving" @click="close">{{ mode === 'detail' ? '关闭' : '取消' }}</el-button>
        <el-button v-if="mode !== 'detail'" type="primary" :loading="saving" :disabled="loading || failed"
          @click="submit">{{ mode === 'execute' ? '提交记录' : labels[mode] }}</el-button>
      </div>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, getCurrentInstance, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { careHistory, careNurses, updateCareTask } from '@/api/nursing/care'
import { labels, shifts, statuses, time } from './task'

const props = defineProps({ row: { type: Object, required: true }, mode: { type: String, required: true } })
const emit = defineEmits(['close', 'saved'])
const { proxy } = getCurrentInstance()
const kinds = ['主管分配', '交班', '按班次分工']
const chooseNurse = computed(() => ['assign', 'handover'].includes(props.mode))
const nurses = ref([])
const history = ref([])
const loading = ref(false)
const failed = ref(false)
const attempted = ref(false)
const saving = ref(false)
const form = reactive({ userId: undefined, saveDuty: false, abnormal: undefined, note: '' })
const error = computed(() => {
  if (!attempted.value) return ''
  if (chooseNurse.value && !nurses.value.some(n => n.id === form.userId)) return '请选择一位护理员。'
  if (props.mode === 'execute') {
    if (form.abnormal == null) return '请选择执行结果。'
    if (form.abnormal && !form.note.trim()) return '请填写异常情况，再提交记录。'
  }
  return ''
})
let active = true

async function load() {
  if (loading.value || (!chooseNurse.value && props.mode !== 'detail')) return
  loading.value = true
  failed.value = false
  try {
    if (chooseNurse.value) {
      const { data } = await careNurses(props.row.id)
      nurses.value = props.mode === 'handover' ? data.filter(n => n.id !== props.row.assigneeId) : data
    } else {
      history.value = (await careHistory(props.row.id)).data
    }
  } catch {
    failed.value = true
  } finally {
    loading.value = false
  }
}

function close() {
  if (saving.value || !active) return
  active = false
  emit('close')
}

function payload() {
  const data = { version: props.row.version }
  if (chooseNurse.value) {
    data.userId = form.userId
    if (props.mode === 'assign') data.saveDuty = form.saveDuty
  } else if (props.mode === 'execute') {
    data.abnormal = form.abnormal
    data.note = form.note.trim()
  }
  return data
}

async function submit() {
  if (!active || saving.value || loading.value || failed.value || props.mode === 'detail') return
  attempted.value = true
  if (error.value) return
  const data = payload()
  saving.value = true
  try {
    await updateCareTask(props.row.id, props.mode, data)
    if (!active) return
    proxy.$modal.msgSuccess('任务已更新')
    active = false
    emit('saved')
  } catch {
    // 保留任务快照和输入，冲突时由用户关闭弹窗后重新核对最新任务。
  } finally {
    saving.value = false
  }
}

onMounted(load)
onBeforeUnmount(() => { active = false })
</script>

<style scoped>
.content { line-height: 1.6; overflow-wrap: anywhere; }
.task { padding: 16px; margin-bottom: 16px; background: var(--el-fill-color-light); border-radius: 10px; }
h3, h4 { margin: 0; color: var(--el-text-color-primary); }
h4 { margin-top: 18px; }
p { margin: 7px 0; }
label { display: block; font-weight: 500; margin: 12px 0 6px; }
.content :deep(.el-checkbox) { max-width: 100%; height: auto; margin-top: 16px; }
.content :deep(.el-checkbox__label) { white-space: normal; }
.note { white-space: pre-wrap; }
.warning { color: var(--el-color-danger); }
.history { margin: 0; padding-left: 22px; }
.history li { margin: 12px 0; }
.history p { margin: 2px 0; font-size: 13px; }
@media (max-width: 680px) {
  .buttons :deep(.el-button), .content :deep(.el-radio), .content :deep(.el-select__wrapper) { min-height: 44px; }
  .content :deep(.el-radio) { margin-right: 18px; }
}
</style>
