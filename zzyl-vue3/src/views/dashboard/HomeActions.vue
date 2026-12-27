<template>
  <nav class="actions" aria-label="常用功能">
    <h2 v-if="links.length">常用功能</h2>
    <div v-if="links.length" class="entries">
      <router-link v-for="link in links.slice(0, limit)" :key="link.to" :to="link.to">
        <el-icon :class="{ alert: link.icon === 'Bell' }"><component :is="link.icon" /></el-icon>
        {{ link.label }}
      </router-link>
      <button v-if="links.length > limit" type="button" :aria-expanded="expanded" aria-controls="more-actions"
        @click="expanded = !expanded">
        {{ expanded ? '收起' : '更多' }}
        <el-icon><ArrowUp v-if="expanded" /><ArrowDown v-else /></el-icon>
      </button>
    </div>
    <router-link to="/user/profile" class="profile">
      <el-avatar :src="userStore.avatar" :size="26" />
      个人中心 <el-icon><ArrowRight /></el-icon>
    </router-link>
    <div v-if="links.length > limit" v-show="expanded" id="more-actions" class="entries more">
      <router-link v-for="link in links.slice(limit)" :key="link.to" :to="link.to">
        <el-icon><component :is="link.icon" /></el-icon>
        {{ link.label }}
      </router-link>
    </div>
  </nav>
</template>

<script setup>
import { ref } from 'vue'
import useUserStore from '@/store/modules/user'

defineProps({ links: { type: Array, required: true } })
const userStore = useUserStore()
const limit = 5
const expanded = ref(false)
</script>

<style scoped>
.actions {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  align-items: center;
  gap: 10px clamp(12px, 1.6vw, 24px);
  padding: 13px var(--panel-padding);
  background: var(--qx-surface);
  border: 1px solid var(--qx-border);
  border-radius: 14px;
  box-shadow: var(--qx-shadow);
}
h2 { margin: 0; font-size: 15px; font-weight: 600; }
.entries, a, button { display: flex; align-items: center; }
.entries { flex-wrap: wrap; gap: 5px clamp(4px, 1vw, 18px); }
a, button {
  background: transparent;
  border: 0;
  border-radius: 8px;
  padding: 0 8px;
  min-height: 36px;
  gap: 7px;
  color: inherit;
  font: inherit;
  white-space: nowrap;
  cursor: pointer;
  transition: background-color .18s, color .18s;
}
.entries a .el-icon { color: var(--qx-accent); font-size: 18px; }
.entries a .alert { color: #c77b2c; }
.profile, button { color: var(--qx-muted); }
.profile { grid-column: 3; padding-right: 0; }
.profile:only-child { grid-column: 1 / -1; justify-self: start; }
button { gap: 4px; }
a:hover, button:hover { color: var(--qx-accent); background: var(--qx-tint); }
a:focus-visible, button:focus-visible { outline: 2px solid var(--qx-accent); outline-offset: 2px; }
.more { grid-column: 2 / -1; padding-top: 10px; border-top: 1px solid var(--qx-border); }
@media (max-width: 1230px) {
  .actions { grid-template-columns: minmax(0, 1fr) auto; }
  .entries, .more { grid-column: 1 / -1; margin-inline: -8px; }
  .profile { grid-area: 1 / 2; }
}
@media (max-width: 760px) {
  .entries { display: grid; grid-template-columns: repeat(auto-fit, minmax(106px, 1fr)); }
  .actions { row-gap: 6px; }
  .entries a, button { min-height: 40px; }
}
</style>
