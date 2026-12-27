<template>
  <main class="app-container insights">
    <FolioHead title="照护分析" scene="pine">
      <p>{{ manager ? '主管视图' : '本人分工范围' }} · 北京时间</p>
    </FolioHead>
    <el-empty v-if="!canView" description="查看照护分析需要护理工作台权限，请联系管理员授权。" />
    <template v-else>
      <div class="page-actions">
        <nav aria-label="照护分析栏目">
          <button v-for="tab in tabs" :key="tab.key" type="button" :aria-pressed="tab.key === selected"
            @click="selected = tab.key">{{ tab.label }}</button>
        </nav>
        <router-link to="/nursing/arrange">护理工作台 <el-icon><ArrowRight /></el-icon></router-link>
      </div>
      <BriefPanel v-if="selected === 'shift' || selected === 'records'" :key="selected + manager + canGenerate"
        :records="selected === 'records'" :can-generate="canGenerate" />
      <HealthTrends v-else-if="selected === 'health'" :key="'health' + manager" />
      <OperationsOverview v-else-if="selected === 'operations' && canOperate" />
    </template>
  </main>
</template>

<script setup name="Insights">
import FolioHead from '@/components/FolioHead/index.vue'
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
.page-actions { margin-bottom: 18px; }
a { display: inline-flex; gap: 4px; align-items: center; color: var(--brand); min-height: 36px; }
a:hover { text-decoration: underline; text-underline-offset: 4px; }
nav { display: flex; flex-wrap: wrap; gap: 6px clamp(18px, 2.4cqi, 34px); }
@container (max-width: 560px) {
  nav { width: 100%; display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 4px; }
  a { margin-left: auto; }
}
</style>
