<template>
  <el-dialog :model-value="true" title="补发报警提醒" width="min(620px, 96vw)" append-to-body
    @closed="$emit('closed')">
    <p class="hint">以下提醒多次发送后仍未收到浏览器回执。重新排队后由下一轮调度补发，紧急情况请直接联系值班人员。</p>
    <section v-loading="loading" class="notices">
      <el-result v-if="failed" icon="warning" title="暂时无法获取提醒">
        <template #extra><el-button @click="load">重试</el-button></template>
      </el-result>
      <el-empty v-else-if="!loading && !rows.length" description="暂无需要补发的提醒" />
      <div v-for="row in rows" :key="row.id" class="item">
        <div>
          <strong>{{ kinds[row.notifyType] || (row.type === 0 ? '老人异常' : '设备异常') }}</strong>
          <span>报警 #{{ row.alertId }} · {{ row.receiver }}</span>
          <small>{{ parseTime(row.nextRetryAt) }} 已重试 {{ row.attempts }} 次</small>
        </div>
        <el-button plain type="primary" :loading="busy === row.id" :disabled="!!busy || loading"
          @click="retry(row)">重新排队</el-button>
      </div>
    </section>
    <template #footer>
      <div class="footer">
        <span>仅显示本人收件范围内最早的 100 条</span>
        <el-button icon="Refresh" :disabled="loading || !!busy" @click="load">刷新</el-button>
      </div>
    </template>
  </el-dialog>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { failedNotices, retryNotice } from '@/api/nursing/alert'
import { parseTime } from '@/utils/ruoyi'

defineEmits(['closed'])
const kinds = { 4: '接单超时', 5: '处理超时', 6: '交班申请', 7: '转派提醒' }
const rows = ref([])
const loading = ref(false)
const failed = ref(false)
const busy = ref(null)

async function load() {
  if (loading.value) return
  loading.value = true
  failed.value = false
  try {
    rows.value = (await failedNotices()).data
  } catch {
    rows.value = []
    failed.value = true
  } finally {
    loading.value = false
  }
}

async function retry(row) {
  if (busy.value || loading.value) return
  busy.value = row.id
  try {
    await retryNotice(row.id)
    ElMessage.success('已加入补发队列，请稍后查看。')
  } catch {
    // 请求层已提示失败原因，重新核对这条提醒是否仍可补发。
  } finally {
    busy.value = null
    await load()
  }
}
onMounted(load)
</script>

<style scoped>
.hint { margin: 0 0 12px; line-height: 1.7; }
.notices { max-height: 48vh; min-height: 100px; overflow: auto; }
.item, .footer { display: flex; align-items: center; justify-content: space-between; gap: 10px; text-align: left; }
.item { padding: 14px 0; border-top: 1px solid var(--el-border-color-lighter); }
.item > div { display: flex; flex-wrap: wrap; align-items: baseline; gap: 6px 12px; }
.item strong { color: var(--el-text-color-primary); }
.item small { flex-basis: 100%; line-height: 1.6; }
.item small, .footer span { color: var(--el-text-color-secondary); font-size: 12px; }
</style>
