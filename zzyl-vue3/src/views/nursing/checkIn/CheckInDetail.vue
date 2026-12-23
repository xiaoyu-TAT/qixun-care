<template>
  <el-dialog v-model="visible" title="入住详情" width="min(940px, 95vw)" top="5vh" append-to-body
    destroy-on-close @closed="record = null">
    <div v-if="record" class="detail">
      <BasicInfo :model-value="record.checkInElderVo" readonly />
      <FamilyInfo v-if="record.elderFamilyVoList.length" :model-value="record.elderFamilyVoList" readonly />
      <CheckInConfig :model-value="record.checkInConfigVo" readonly />
      <ContractForm :model-value="record.contract" readonly />
    </div>
    <template #footer><el-button type="primary" @click="visible = false">关闭</el-button></template>
  </el-dialog>
</template>

<script setup>
import { onDeactivated, ref } from 'vue'
import { getCheckInInfo, getOccupiedBed } from '@/api/nursing/checkIn'
import BasicInfo from './components/BasicInfo.vue'
import FamilyInfo from './components/FamilyInfo.vue'
import CheckInConfig from './components/CheckInConfig.vue'
import ContractForm from './components/ContractForm.vue'

const record = ref(null)
const visible = ref(false)
let sequence = 0

async function show(request) {
  const ticket = ++sequence
  try {
    const { data } = await request
    if (sequence !== ticket) return
    record.value = data
    visible.value = true
  } catch {
    // 请求失败时不显示旧住户信息。
    if (sequence === ticket) record.value = null
  }
}

onDeactivated(() => {
  sequence++
  visible.value = false
  record.value = null
})

defineExpose({
  open: id => show(getCheckInInfo(id)),
  openBed: bedId => show(getOccupiedBed(bedId))
})
</script>

<style scoped>
.detail { max-height: 69vh; overflow-y: auto; padding-right: 12px; }
.detail :deep(section) { margin-bottom: 20px; }
.detail :deep(h3) { padding-left: 10px; margin: 0 0 14px; border-left: 3px solid var(--el-color-primary); color: #233e44; }
.detail :deep(dl) { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(240px, 100%), 1fr)); gap: 18px; margin: 0; }
.detail :deep(dt) { color: #677882; font-size: 13px; }
.detail :deep(dd) { margin: 5px 0 0; color: #21353e; overflow-wrap: anywhere; }
.detail :deep(.wide) { grid-column: 1 / -1; }
.detail :deep(.document-preview) { border-radius: 0; }
.detail :deep(.document-preview .el-image__inner:hover) { transform: none; }
</style>
