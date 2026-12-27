<template>
  <el-dialog v-model="visible" title="入住详情" width="min(940px, 95vw)" top="5vh" append-to-body
    destroy-on-close @close="clear">
    <div v-if="record" class="detail">
      <div class="visibility">
        <span>{{ complete ? '正在查看完整资料，核对后请及时隐藏。' : '已隐藏证件、联系方式、家庭住址和附件。' }}</span>
        <el-button v-if="record.checkInConfigVo?.checkInId" v-hasPermi="['nursing:checkIn:sensitive']"
          :loading="loading" plain type="primary" size="small" @click="toggle">
          {{ complete ? '隐藏完整资料' : '查看完整资料' }}
        </el-button>
      </div>
      <BasicInfo :model-value="record.checkInElderVo" readonly />
      <FamilyInfo v-if="record.elderFamilyVoList.length" :model-value="record.elderFamilyVoList" readonly />
      <CheckInConfig :model-value="record.checkInConfigVo" readonly />
      <ContractForm :model-value="record.contract" readonly />
    </div>
    <template #footer><el-button type="primary" @click="visible = false">关闭</el-button></template>
  </el-dialog>
</template>

<script setup>
import { computed, onDeactivated, onBeforeUnmount, ref, shallowRef } from 'vue'
import { getCheckInInfo, getOccupiedBed, revealCheckIn } from '@/api/nursing/checkIn'
import BasicInfo from './components/BasicInfo.vue'
import FamilyInfo from './components/FamilyInfo.vue'
import CheckInConfig from './components/CheckInConfig.vue'
import ContractForm from './components/ContractForm.vue'

const masked = shallowRef(null)
const complete = shallowRef(null)
const record = computed(() => complete.value || masked.value)
const loading = ref(false)
const visible = ref(false)
let sequence = 0

function clear() {
  sequence++
  masked.value = null
  complete.value = null
  loading.value = false
}

async function show(request) {
  clear()
  const ticket = ++sequence
  try {
    const { data } = await request
    if (sequence !== ticket) return
    masked.value = data
    visible.value = true
  } catch {
    // 请求失败时不显示旧住户信息。
    if (sequence === ticket) visible.value = false
  }
}

async function toggle() {
  if (complete.value) {
    complete.value = null
    return
  }
  const id = masked.value?.checkInConfigVo?.checkInId
  if (!id || loading.value) return
  const ticket = ++sequence
  loading.value = true
  try {
    const { data } = await revealCheckIn(id)
    if (ticket === sequence && visible.value && data?.checkInConfigVo?.checkInId === id) {
      complete.value = data
    }
  } catch {
    // 请求层提示原因，保留脱敏详情。
  } finally {
    if (ticket === sequence) loading.value = false
  }
}

onDeactivated(() => {
  visible.value = false
  clear()
})
onBeforeUnmount(clear)

defineExpose({
  open: id => show(getCheckInInfo(id)),
  openBed: bedId => show(getOccupiedBed(bedId))
})
</script>

<style scoped>
.detail { max-height: 69vh; overflow-y: auto; padding-right: 12px; }
.visibility {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 18px;
  padding: 10px 12px;
  background: var(--el-fill-color-light);
  color: var(--el-text-color-regular);
  font-size: 13px;
  border-radius: 12px;
}
.detail :deep(section) { margin-bottom: 24px; }
.detail :deep(h3) { padding-bottom: 10px; margin: 0 0 16px; border-bottom: 1px solid var(--qx-border); color: var(--qx-ink); font-size: 16px; }
.detail :deep(dl) { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(240px, 100%), 1fr)); gap: 18px; margin: 0; }
.detail :deep(dt) { color: var(--qx-muted); font-size: 13px; }
.detail :deep(dd) { margin: 5px 0 0; color: var(--qx-ink); line-height: 1.55; overflow-wrap: anywhere; }
.detail :deep(.wide) { grid-column: 1 / -1; }
.detail :deep(.document-preview) { border-radius: 0; }
.detail :deep(.document-preview .el-image__inner:hover) { transform: none; }
</style>
