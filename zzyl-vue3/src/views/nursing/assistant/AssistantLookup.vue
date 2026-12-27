<template>
  <el-drawer v-model="visible" title="院内只读查询" size="min(100%, 480px)" append-to-body
    destroy-on-close @close="reset">
    <p class="notice">直接查询栖巡业务数据，不经过模型，不写入对话。时间按北京时间计算。</p>
    <el-form label-position="top" @submit.prevent="search">
      <el-form-item label="查询内容">
        <el-select v-model="key" aria-label="查询内容" @change="switchTool">
          <el-option v-for="t in tools" :key="t.key" :label="t.label" :value="t.key" />
        </el-select>
      </el-form-item>
      <el-form-item v-if="key === 'reservations'" label="探访日期">
        <el-input v-model="date" placeholder="今天、明天或 YYYY-MM-DD" maxlength="10" @input="edit(keyword)" />
      </el-form-item>
      <el-form-item v-else :label="tool?.list ? '老人 ID 或全部可见记录' : '完整姓名或老人 ID'">
        <el-input :model-value="keyword" :maxlength="tool?.list ? 10 : 50" clearable
          :placeholder="tool?.list ? '请输入已确认的老人 ID' : '同名时请按老人 ID 确认'" @input="edit" />
        <el-button v-if="tool?.list" link type="primary" @click="edit('全部')">选择全部可见记录</el-button>
      </el-form-item>
      <el-button type="primary" native-type="submit" :loading="loading" :disabled="!valid">查询</el-button>
      <el-button @click="reset">清空条件</el-button>
    </el-form>

    <section v-if="result" class="results" aria-live="polite">
      <p>{{ result.msg }}</p>
      <p v-if="result.data.date">查询日期 {{ result.data.date }}</p>
      <div v-if="result.data.candidates">
        <el-button v-for="item in result.data.candidates" :key="item.id" @click="choose(item.id)">
          {{ item.name }} · ID {{ item.id }}
        </el-button>
      </div>
      <template v-else>
        <dl v-for="(row, i) in result.data.items || [result.data]" :key="i">
          <template v-for="(label, field) in fields" :key="field">
            <template v-if="row[field] != null">
              <dt>{{ label }}</dt><dd>{{ row[field] }}</dd>
            </template>
          </template>
        </dl>
      </template>
    </section>
  </el-drawer>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { lookup } from '@/api/nursing/assistant'
import { useLookup } from './useLookup'

const props = defineProps({ tools: { type: Array, required: true } })
const visible = defineModel({ type: Boolean, default: false })
const key = ref(props.tools[0]?.key)
const tool = computed(() => props.tools.find(t => t.key === key.value))
const date = ref('今天')
const { keyword, result, loading, edit, clear, run, choose } = useLookup(lookup)
const valid = computed(() => {
  if (!tool.value) return false
  if (key.value === 'reservations') return !!date.value.trim()
  if (tool.value.list) return /^(全部|[1-9]\d{0,9})$/.test(keyword.value.trim())
  return !!keyword.value.trim() && keyword.value.trim() !== '全部'
})
const fields = computed(() => ({
  id: tool.value?.list ? '记录 ID' : '老人 ID', elderId: '老人 ID', name: '姓名', elderName: '老人',
  visitorName: '访客', visitTime: '探访时间', age: '年龄', sex: '性别', roomCode: '房间',
  nursingLevel: '护理等级', checkInTime: '入住时间', healthScore: '健康评分', riskLevel: '风险等级',
  assessmentTime: '评估时间', summary: '摘要', projectName: '护理项目', scheduledAt: '计划执行',
  category: '报警类型', createdAt: '报警时间', status: '状态', expiresAt: '合同到期'
}))

function search() {
  if (valid.value) run(key.value, date.value)
}

function reset() {
  date.value = '今天'
  clear()
}

function switchTool() {
  // “全部”只对本次选择有效，切换后仅保留明确的老人编号。
  edit(/^[1-9]\d{0,9}$/.test(keyword.value) ? keyword.value : '')
}

watch(() => props.tools, () => {
  reset()
  key.value = props.tools[0]?.key
})
</script>

<style scoped>
.notice { margin: 0 0 20px; line-height: 1.7; color: var(--el-text-color-secondary); }
.results { margin-top: 20px; border-top: 1px solid var(--el-border-color-light); }
.results .el-button { margin: 0 8px 8px 0; }
dl { display: grid; grid-template-columns: 6em 1fr; gap: 8px; background: var(--el-fill-color-light); padding: 14px; border-radius: 8px; }
dt { color: var(--el-text-color-secondary); }
dd { margin: 0; overflow-wrap: anywhere; }
</style>
