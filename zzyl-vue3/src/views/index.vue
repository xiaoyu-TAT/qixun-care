<template>
  <main class="app-container home">
    <header class="welcome">
      <div>
        <h1>{{ userStore.nickName || userStore.name }}，欢迎回来</h1>
        <p>{{ title }} · {{ today }}</p>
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
.welcome, .profile, .shortcuts, .shortcuts a { display: flex; align-items: center; }
.welcome { justify-content: space-between; gap: 10px; flex-wrap: wrap; margin: 4px 2px 18px; }
.welcome h1 { font-size: 22px; margin: 0 0 8px; font-weight: 600; }
.welcome p { color: var(--el-text-color-regular); margin: 0; font-size: 14px; }
.profile { gap: 8px; font-size: 14px; }
.shortcuts { flex-wrap: wrap; gap: 8px; margin-bottom: 18px; }
.shortcuts:empty { display: none; }
.shortcuts a { padding: 10px 14px; border-radius: 8px; gap: 7px; font-size: 14px; background: var(--el-bg-color); border: 1px solid var(--el-border-color-lighter); }
.shortcuts a .svg-icon, .profile:hover { color: var(--el-color-primary); }
.shortcuts a:hover { border-color: var(--el-color-primary); color: var(--el-color-primary); }
</style>
