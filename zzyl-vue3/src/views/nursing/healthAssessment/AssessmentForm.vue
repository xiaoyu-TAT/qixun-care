<template>
  <el-dialog :model-value="true" title="发起健康评估" width="min(570px, 95vw)" top="6vh" append-to-body
    :close-on-click-modal="false" :close-on-press-escape="!busy" :show-close="!busy" @closed="emit('close')">
    <el-form ref="formRef" :model="form" :disabled="busy" label-position="top" @submit.prevent>
      <el-form-item label="长者姓名" prop="elderName" :rules="required('长者姓名')">
        <el-input v-model.trim="form.elderName" placeholder="请输入长者姓名" maxlength="50" autocomplete="off" />
      </el-form-item>
      <el-form-item label="身份证号" prop="idCard" :rules="cardRules">
        <el-input v-model.trim="form.idCard" placeholder="请输入 18 位身份证号" maxlength="18" autocomplete="off"
          @input="clearUpload" />
      </el-form-item>
      <el-form-item label="体检机构" prop="physicalExamInstitution" :rules="required('体检机构')">
        <el-input v-model.trim="form.physicalExamInstitution" placeholder="请输入体检机构" maxlength="100" />
      </el-form-item>
      <el-form-item label="体检报告" required>
        <el-upload ref="upload" drag accept=".pdf,application/pdf" class="report-file"
          :auto-upload="false" :show-file-list="false" :on-change="choose">
          <el-icon size="24" color="var(--el-color-primary)"><UploadFilled /></el-icon>
          <div>{{ file ? file.name : '选择或拖入脱敏 PDF' }}</div>
          <span>{{ file ? '更换报告' : '单个文件不超过 10 MB，须含可提取的文字' }}</span>
        </el-upload>
      </el-form-item>
      <p>请使用脱敏资料，勿录入真实身份信息。系统会保存报告，并将提取的文字发送至百度千帆。评估结果须由专业人员复核。</p>
      <el-checkbox v-model="confirmed" :disabled="!file">已确认报告脱敏，同意上传并发送评估</el-checkbox>
      <el-alert v-if="failed" type="warning" :closable="false" show-icon
        title="请先核对评估列表，避免重复提交。如报告已过期，请重新选择文件。" />
    </el-form>
    <template #footer>
      <el-button :disabled="busy" @click="emit('close')">取消</el-button>
      <el-button type="primary" :disabled="!confirmed" :loading="busy" @click="submit">
        {{ stage || (failed ? '重新评估' : '确认评估') }}
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, onBeforeUnmount, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { createAssessment, uploadReport } from '@/api/nursing/healthAssessment'
import { changeIdCard, required } from '../checkIn/fields'
import { fileError } from './report'

const emit = defineEmits(['saved', 'close'])
const formRef = ref()
const upload = ref()
const form = reactive({ elderName: '', idCard: '', physicalExamInstitution: '' })
const file = ref(null)
const confirmed = ref(false)
const failed = ref(false)
const stage = ref('')
const busy = computed(() => !!stage.value)
const cardRules = [...required('身份证号'), {
  trigger: 'blur',
  validator: (_, value, done) => done(changeIdCard({}, value, false).birthday ? undefined : new Error('请检查证件号的位数和出生日期'))
}]
let physicalReportUrl = ''
let active = true
onBeforeUnmount(() => { active = false })

function clearUpload() {
  physicalReportUrl = ''
  confirmed.value = false
  failed.value = false
}

function choose({ raw }) {
  upload.value.clearFiles()
  clearUpload()
  const error = fileError(raw)
  file.value = error ? null : raw
  if (error) ElMessage.warning(error)
}

async function submit() {
  if (busy.value || !file.value || !confirmed.value) return
  stage.value = '正在校验'
  try {
    if (!await formRef.value.validate().catch(() => false) || !active) return
    const idCard = form.idCard.toUpperCase()
    if (!physicalReportUrl) {
      stage.value = '正在上传报告'
      const result = await uploadReport(file.value, idCard)
      if (!active) return
      physicalReportUrl = result.url
      if (!physicalReportUrl) return ElMessage.error('未收到上传结果，请重新选择报告')
    }
    stage.value = '正在评估'
    const { data } = await createAssessment({ ...form, idCard, physicalReportUrl })
    if (!active) return
    ElMessage.success('健康评估已完成')
    emit('saved', data)
  } catch {
    // 上传成功后可直接重试评估，更换报告或证件则必须重新上传。
    failed.value = !!physicalReportUrl
  } finally {
    stage.value = ''
  }
}
</script>

<style scoped>
.report-file { width: 100%; min-width: 0; }
.report-file :deep(.el-upload-dragger) { padding: 18px 12px; background: var(--qx-canvas); border-radius: 12px; line-height: 1.6; overflow-wrap: anywhere; }
.report-file span, p { color: var(--el-text-color-regular); font-size: 13px; }
p { line-height: 1.6; margin: 0; }
.el-checkbox { height: auto; margin: 12px 0; }
.el-checkbox :deep(.el-checkbox__label) { white-space: normal; line-height: 1.5; }
</style>
