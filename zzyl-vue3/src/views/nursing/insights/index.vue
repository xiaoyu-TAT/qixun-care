<template>
  <main class="app-container insights">
    <header>
      <div>
        <h1>照护分析</h1>
        <p>{{ manager ? '主管视图' : '本人分工范围' }} · 按北京时间统计</p>
      </div>
      <router-link v-if="canView" to="/nursing/arrange">返回护理工作台</router-link>
    </header>
    <el-empty v-if="!canView" description="查看分析还需要护理工作台权限，请联系管理员授权。" />
    <template v-else>
      <nav aria-label="照护分析栏目">
        <button v-for="tab in tabs" :key="tab.key" type="button" :aria-pressed="tab.key === selected"
          @click="selected = tab.key">{{ tab.label }}</button>
      </nav>
      <BriefPanel v-if="selected === 'shift' || selected === 'records'" :key="selected + manager + canGenerate"
        :records="selected === 'records'" :can-generate="canGenerate" />
      <HealthTrends v-else-if="selected === 'health'" :key="'health' + manager" />
      <OperationsOverview v-else-if="selected === 'operations' && canOperate" />
    </template>
  </main>
</template>

<script setup name="Insights">
import { computed, ref, watch } from 'vue'
import { checkPermi } from '@/utils/permission'
import BriefPanel from './BriefPanel.vue'
import HealthTrends from './HealthTrends.vue'
import OperationsOverview from './OperationsOverview.vue'

const selected = ref('shift')
const canView = computed(() => checkPermi(['nursing:insights:list']) && checkPermi(['nursing:care:list']))
const manager = computed(() => checkPermi(['nursing:care:manage']))
const canGenerate = computed(() => checkPermi(['nursing:insights:summarize']))
const canOperate = computed(() => manager.value && checkPermi(['nursing:insights:operations']))
const tabs = computed(() => [
  { key: 'shift', label: '交接班摘要' },
  { key: 'records', label: '护理记录' },
  { key: 'health', label: '健康趋势' },
  ...(canOperate.value ? [{ key: 'operations', label: '运营统计' }] : [])
])
watch(canOperate, allowed => {
  if (!allowed && selected.value === 'operations') selected.value = 'shift'
})
</script>

<style scoped>
.insights { max-width: 1460px; margin: 0 auto; color: var(--el-text-color-primary); }
header { display: flex; gap: 12px; justify-content: space-between; align-items: center; flex-wrap: wrap; }
h1 { margin: 0; font-size: 22px; font-weight: 600; }
p { margin: 7px 0 0; font-size: 13px; color: var(--el-text-color-regular); }
a { color: var(--el-color-primary); font-size: 14px; }
a:hover { text-decoration: underline; }
nav { display: flex; flex-wrap: wrap; gap: 6px 24px; margin: 20px 0; border-bottom: 1px solid var(--el-border-color-light); }
nav button { cursor: pointer; font-size: 15px; padding: 10px 3px 12px; background: none; border: 0; color: var(--el-text-color-regular); border-bottom: 3px solid transparent; }
nav button[aria-pressed="true"] { color: var(--el-color-primary); font-weight: 600; border-color: currentColor; }
@media (max-width: 560px) {
  .insights { padding: 16px 12px; }
  nav { margin: 16px 0; display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 6px; }
  nav button { font-size: 14px; }
}
</style>
