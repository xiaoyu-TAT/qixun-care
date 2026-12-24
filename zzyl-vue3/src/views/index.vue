<template>
  <main class="app-container home">
    <header class="welcome">
      <div>
        <h1>{{ userStore.nickName || userStore.name }}，欢迎回来</h1>
        <p>{{ title }}<span>{{ today }}</span></p>
      </div>
      <router-link to="/user/profile" class="profile">
        <el-avatar :src="userStore.avatar" :size="36" />
        个人中心 <el-icon><ArrowRight /></el-icon>
      </router-link>
    </header>

    <nav aria-label="常用功能" class="shortcuts">
      <router-link v-for="link in visibleLinks" :key="link.to" :to="link.to">
        <svg-icon :icon-class="link.icon" />{{ link.label }}
      </router-link>
    </nav>
    <Dashboard v-if="canView" />
  </main>
</template>

<script setup name="Index">
import { computed } from 'vue'
import { checkPermi } from '@/utils/permission'
import useUserStore from '@/store/modules/user'
import Dashboard from './dashboard/index.vue'

const title = import.meta.env.VITE_APP_TITLE
const userStore = useUserStore()
const today = new Date().toLocaleDateString('zh-CN', { year: 'numeric', month: 'long', day: 'numeric', weekday: 'long' })
const businessLinks = [
  { to: '/enterQuit/checkIn', label: '入住办理', icon: 'form', permission: 'nursing:checkIn:list' },
  { to: '/liveIn/floor', label: '床位预览', icon: 'tree-table', permission: 'elder:floor:list' },
  { to: '/nursing/project', label: '护理项目', icon: 'list', permission: 'nursing:project:list' },
  { to: '/nursing/plan', label: '护理计划', icon: 'date', permission: 'nursing:plan:list' },
  { to: '/nursing/level', label: '护理等级', icon: 'chart', permission: 'nursing:level:list' }
]
const links = [
  ...businessLinks,
  { to: '/enterQuit/healthAssessment', label: '健康评估', icon: 'clipboard', permission: 'nursing:healthAssessment:list' },
  { to: '/iot/alertData', label: '报警记录', icon: 'message', permission: 'nursing:alertData:list' },
  { to: '/liveIn/houseSet', label: '房型设置', icon: 'component', permission: 'elder:roomType:list' },
  { to: '/system/user', label: '用户管理', icon: 'peoples', permission: 'system:user:list' },
  { to: '/monitor/server', label: '服务监控', icon: 'server', permission: 'monitor:server:list' },
  { to: '/tool/gen', label: '代码生成', icon: 'code', permission: 'tool:gen:list' }
]
const visibleLinks = computed(() => links.filter(link => checkPermi([link.permission])))
const canView = computed(() => checkPermi(businessLinks.map(link => link.permission)))
</script>

<style scoped>
.home { background: var(--el-fill-color-extra-light); color: var(--el-text-color-primary); min-height: calc(100vh - 85px); }
html:not(.dark) .home { background: #f4f8f7; color: #153f3c; }
.welcome, .profile, .shortcuts, .shortcuts a { display: flex; align-items: center; }
.welcome { justify-content: space-between; gap: 10px; flex-wrap: wrap; margin: 4px 2px 18px; }
.welcome > div { min-width: 0; overflow-wrap: anywhere; }
.welcome p span { display: inline-block; margin-left: 14px; padding-left: 14px; border-left: 1px solid var(--el-border-color); }
.welcome h1 { font-size: 23px; margin: 0 0 10px; font-weight: 600; }
.welcome p { color: var(--el-text-color-regular); margin: 0; font-size: 14px; }
.profile { gap: 8px; font-size: 14px; }
.shortcuts { flex-wrap: wrap; gap: 8px; margin-bottom: 18px; }
.shortcuts:empty { display: none; }
.shortcuts a { padding: 10px 12px; border-radius: 8px; gap: 7px; font-size: 14px; background: var(--el-bg-color); border: 1px solid var(--el-border-color-lighter); }
.shortcuts a .svg-icon, .profile:hover { color: var(--el-color-primary); }
.shortcuts a:hover { border-color: var(--el-color-primary); color: var(--el-color-primary); }
@media (max-width: 560px) {
  .welcome p span { display: block; border: 0; margin: 5px 0 0; padding: 0; }
  .shortcuts a { padding: 9px 10px; }
}
</style>
