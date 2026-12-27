<template>
  <el-alert class="result" :closable="closable" :type="result.failed || skipped.length ? 'warning' : 'success'"
    show-icon @close="$emit('close')">
    <template #title>
      <span class="summary">
        <strong>{{ label }}</strong>
        <span>新增 {{ result.created }} 项</span>
        <span>作废 {{ result.closed }} 项</span>
        <span v-if="skipped.length">跳过 {{ skipped.length }} 个计划项目</span>
        <span v-if="result.failed">{{ result.failed }} 条入住排期失败</span>
      </span>
    </template>
    <p v-if="result.failed">
      <span v-if="result.failedStayIds?.length">入住编号 {{ result.failedStayIds.join('、') }} </span>
      请稍后补排。若仍失败，请联系管理员。
    </p>
    <details v-if="skipped.length">
      <summary>查看跳过的项目及原因</summary>
      <p>请修正护理计划后重新补排。</p>
      <ul>
        <li v-for="row in skipped" :key="typeof row === 'string' ? row : row.planId + '-' + row.projectId">
          <template v-if="typeof row === 'string'">{{ row }}</template>
          <template v-else>
            {{ row.planName }}（计划 {{ row.planId }}） · {{ row.projectName }}（项目 {{ row.projectId }}）
            {{ row.reason }}
          </template>
        </li>
      </ul>
    </details>
  </el-alert>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({ label: String, result: { type: Object, required: true }, closable: Boolean })
defineEmits(['close'])
const skipped = computed(() => props.result.skipped || props.result.invalid || [])
</script>

<style scoped>
.result { border-radius: 12px; }
.summary { display: flex; flex-wrap: wrap; align-items: center; gap: 4px 18px; font-size: 13px; line-height: 1.6; }
.summary span { color: var(--el-text-color-regular); }
.result + .result { margin-top: 8px; }
summary { cursor: pointer; font-weight: 600; }
ul { margin: 4px 0; padding-inline-start: 18px; }
p, ul { line-height: 1.7; max-height: 12em; overflow: auto; }
</style>
