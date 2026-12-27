<template>
  <nav class="directory" aria-label="常用功能">
    <div v-if="links.length" id="work-links">
      <router-link v-for="link in links.slice(0, expanded ? links.length : limit)" :key="link.to" :to="link.to">
        <el-icon><component :is="link.icon" /></el-icon>{{ link.label }}
      </router-link>
      <button v-if="links.length > limit" type="button" :aria-expanded="expanded" aria-controls="work-links" @click="expanded = !expanded">
        {{ expanded ? '收起' : '更多' }}
        <el-icon><ArrowUp v-if="expanded" /><ArrowDown v-else /></el-icon>
      </button>
    </div>
    <router-link class="profile" to="/user/profile">个人中心 <el-icon><TopRight /></el-icon></router-link>
  </nav>
</template>

<script setup>
import { ref } from 'vue'
defineProps({ links: { type: Array, required: true } })
const limit = 5
const expanded = ref(false)
</script>

<style scoped>
.directory, #work-links, a, button { display: flex; align-items: center; }
.directory { gap: 16px; padding: 11px 0; border-bottom: 1px solid var(--rule); }
#work-links { flex-wrap: wrap; gap: 2px clamp(15px, 3.4cqi, 48px); }
a, button { gap: 9px; min-height: 43px; white-space: nowrap; font-size: 15px; }
.el-icon { font-size: 18px; color: var(--brand); }
.profile, button { color: var(--secondary); font-size: 14px; gap: 5px; }
.profile { margin-left: auto; align-self: flex-start; }
button { border: 0; background: transparent; padding: 0; cursor: pointer; }
button .el-icon, .profile .el-icon { font-size: 14px; color: inherit; }
a:hover, button:hover { color: var(--brand); text-decoration: underline; text-underline-offset: 5px; }
@container (max-width: 810px) {
  #work-links { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); flex: 1; }
}
@container (max-width: 600px) {
  .directory { display: block; }
  #work-links { grid-template-columns: 1fr 1fr; gap: 0 14px; }
  a, button { font-size: 14px; }
  .profile { justify-content: space-between; border-top: 1px solid var(--rule); margin-top: 6px; }
}
</style>
