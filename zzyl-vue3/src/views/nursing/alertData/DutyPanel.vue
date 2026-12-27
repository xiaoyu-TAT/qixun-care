<template>
  <section v-loading="loading" class="duty">
    <el-alert v-if="failed" title="暂时无法查询值班详情。" type="error" :closable="false">
      <el-button type="primary" link @click="load">重新查询</el-button>
    </el-alert>
    <template v-if="duty">
      <el-alert v-if="stale" title="报警状态已变化，请关闭后刷新列表重新查看。" type="warning" :closable="false" />
      <template v-else-if="duty.status === 2">
        <p>
          当前负责人　<strong>{{ duty.ownedByMe ? '本人' : duty.ownerName || '未知' }}</strong>
          <el-tag v-if="!duty.ownerValid" type="danger">负责人已失效，请联系主管转派</el-tag>
        </p>
        <p v-if="record.handoverPending">
          正在等待{{ duty.awaitingMe ? '你' : duty.handoverName || '接班人' }}确认。确认前仍由当前负责人处理。
        </p>
        <div v-if="duty.awaitingMe || (duty.ownedByMe && record.handoverPending)" v-hasPermi="['nursing:alertData:handle']">
          <el-button v-if="duty.awaitingMe" type="primary" :loading="saving" @click="submit('accept')">确认接班</el-button>
          <el-button v-else :loading="saving" @click="submit('withdraw')">撤回交班</el-button>
        </div>
        <el-form v-if="transfer" v-hasPermi="[transfer === 'offer' ? 'nursing:alertData:handle' : 'nursing:alertData:reassign']"
          label-position="top" @submit.prevent>
          <p v-if="!duty.candidates.length">暂无其他可接班的原收件人，请联系管理员核对账号和处理权限。</p>
          <template v-else>
            <el-form-item label="接班人">
              <el-select v-model="targetId" placeholder="请选择原收件人" filterable :disabled="saving">
                <el-option v-for="person in duty.candidates" :key="person.id" :value="person.id"
                  :label="person.name + '（员工 #' + person.id + '）'" />
              </el-select>
            </el-form-item>
            <el-form-item :label="transfer === 'offer' ? '交接说明' : '转派原因'">
              <el-input v-model.trim="reason" type="textarea" :rows="2" maxlength="300" show-word-limit
                :disabled="saving" placeholder="请记录已核实的情况和后续安排" />
            </el-form-item>
            <el-button type="primary" :loading="saving" :disabled="!targetId || !reason" @click="submit(transfer)">
              {{ transfer === 'offer' ? '发起交班' : '确认转派' }}
            </el-button>
          </template>
        </el-form>
      </template>
      <h4>处理时间线</h4>
      <el-timeline>
        <el-timeline-item v-for="(event, index) in duty.timeline" :key="index" :timestamp="parseTime(event.time)" placement="top">
          <strong>{{ labels[event.action] }}</strong>
          <span v-if="event.actor"> · {{ event.actor }}</span>
          <span v-if="event.action === 'REASSIGN'"> · 原负责人 {{ event.previousOwner || '已失效' }}</span>
          <span v-if="event.target && event.action !== 'ACCEPT'"> → {{ event.target }}</span>
          <div v-if="event.reason" class="reason">{{ event.reason }}</div>
        </el-timeline-item>
      </el-timeline>
    </template>
  </section>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { alertDuty, updateDuty } from '@/api/nursing/alert'

const props = defineProps({ record: { type: Object, required: true } })
const emit = defineEmits(['changed'])
const labels = {
  CREATED: '产生报警', CLAIMED: '首次接单', OFFER: '发起交班', WITHDRAW: '撤回交班',
  ACCEPT: '确认接班', REASSIGN: '主管转派', FOLLOW: '已安排发送处理超时提醒', RESOLVED: '完成处理'
}
const messages = { offer: '已发起交班，等待对方确认', withdraw: '已撤回交班', accept: '已确认接班', reassign: '已转派报警' }
const duty = ref()
const loading = ref(false)
const failed = ref(false)
const saving = ref(false)
const targetId = ref()
const reason = ref('')
let active = true
const stale = computed(() => duty.value?.version !== props.record.dutyVersion || duty.value?.status !== props.record.status)
const transfer = computed(() => {
  if (!duty.value?.ownerValid) return 'reassign'
  return duty.value.ownedByMe && !props.record.handoverPending ? 'offer' : null
})

async function load() {
  if (loading.value) return
  loading.value = true
  try {
    const { data } = await alertDuty(props.record.id)
    if (!active) return
    duty.value = data
    failed.value = false
  } catch {
    failed.value = true
  } finally {
    loading.value = false
  }
}

async function submit(action) {
  if (!active || !duty.value || stale.value || saving.value) return
  const data = { version: duty.value.version }
  if (action === 'offer' || action === 'reassign') {
    if (!targetId.value || !reason.value.trim()) return
    Object.assign(data, { targetId: targetId.value, reason: reason.value.trim() })
  }
  saving.value = true
  try {
    await updateDuty(props.record.id, action, data)
    if (active) emit('changed', props.record, messages[action])
  } catch {
    // 请求层已给出错误原因，保留本次选择和说明，不将旧输入带到另一次交班。
  } finally {
    saving.value = false
  }
}

onMounted(load)
onBeforeUnmount(() => { active = false })
</script>

<style scoped>
.duty { min-height: 60px; margin-top: 16px; overflow-wrap: anywhere; line-height: 1.6; }
.duty h4 { margin: 20px 0 12px; }
.duty .el-timeline { padding-left: 6px; margin-bottom: 0; max-height: 260px; overflow: auto; }
.reason { color: var(--qx-muted); white-space: pre-wrap; overflow-wrap: anywhere; margin-top: 6px; }
</style>
