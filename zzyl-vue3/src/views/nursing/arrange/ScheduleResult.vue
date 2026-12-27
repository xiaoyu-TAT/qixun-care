<template>
  <el-alert class="result" :closable="closable" :type="result.failed || skipped.length ? 'warning' : 'success'"
    :title="label + ' · 新增 ' + result.created + ' 项，作废 ' + result.closed + ' 项，跳过 ' +
      skipped.length + ' 个计划项目，失败 ' + result.failed + ' 条入住'" @close="$emit('close')">
    <p v-if="result.failed">
      <span v-if="result.failedStayIds?.length">入住编号 {{ result.failedStayIds.join('、') }} </span>
      排期失败，请稍后补排。若仍失败，请联系管理员。
    </p>
    <details v-if="skipped.length">
      <summary>查看跳过的项目，修正计划后请重新补排</summary>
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
.result + .result { margin-top: 8px; }
summary { cursor: pointer; font-weight: 600; }
ul { margin: 4px 0; padding-inline-start: 18px; }
p, ul { line-height: 1.7; max-height: 12em; overflow: auto; }
</style>
