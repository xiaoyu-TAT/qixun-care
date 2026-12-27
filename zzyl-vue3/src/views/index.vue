<template>
  <main class="app-container home">
    <Dashboard v-if="canView">
      <HomeActions :links="visibleLinks" />
    </Dashboard>
    <template v-else>
      <h1>工作台</h1>
      <HomeActions :links="visibleLinks" />
    </template>
  </main>
</template>

<script setup name="Index">
import { computed } from 'vue'
import { checkPermi } from '@/utils/permission'
import Dashboard from './dashboard/index.vue'
import HomeActions from './dashboard/HomeActions.vue'

const links = [
  { to: '/nursing/arrange', label: '护理工作台', icon: 'List', permission: 'nursing:care:list' },
  { to: '/enterQuit/checkIn', label: '入住办理', icon: 'EditPen', permission: 'nursing:checkIn:list', overview: true },
  { to: '/liveIn/floor', label: '床位预览', icon: 'OfficeBuilding', permission: 'elder:floor:list', overview: true },
  { to: '/enterQuit/healthAssessment', label: '健康评估', icon: 'FirstAidKit', permission: 'nursing:healthAssessment:list' },
  { to: '/iot/alertData', label: '报警记录', icon: 'Bell', permission: 'nursing:alertData:list' },
  { to: '/nursing/plan', label: '护理计划', icon: 'Calendar', permission: 'nursing:plan:list', overview: true },
  { to: '/nursing/project', label: '护理项目', icon: 'Tickets', permission: 'nursing:project:list', overview: true },
  { to: '/nursing/level', label: '护理等级', icon: 'Histogram', permission: 'nursing:level:list', overview: true },
  { to: '/liveIn/houseSet', label: '房型设置', icon: 'House', permission: 'elder:roomType:list' },
  { to: '/system/user', label: '用户管理', icon: 'User', permission: 'system:user:list' },
  { to: '/monitor/server', label: '服务监控', icon: 'Monitor', permission: 'monitor:server:list' },
  { to: '/tool/gen', label: '代码生成', icon: 'Setting', permission: 'tool:gen:list' }
]
const visibleLinks = computed(() => links.filter(link => checkPermi([link.permission])))
const canView = computed(() => visibleLinks.value.some(link => link.overview))
</script>

<style scoped>
.home {
  --panel-gap: 16px;
  --panel-padding: clamp(16px, 1.6vw, 24px);
  color: var(--qx-ink);
  background: var(--qx-canvas);
  font-size: 14px;
  font-variant-numeric: tabular-nums;
}
h1 { font-size: 24px; font-weight: 650; margin: 0 0 var(--panel-gap); }
@media (max-width: 600px) {
  .home { --panel-gap: 12px; }
}
</style>
