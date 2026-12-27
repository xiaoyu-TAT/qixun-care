<template>
  <div class="sidebar-logo-container" :class="{ 'collapse': collapse }">
    <transition name="sidebarLogoFade">
      <router-link v-if="collapse" key="collapse" class="sidebar-logo-link" to="/">
        <img :src="logo" :alt="title" class="sidebar-logo" />
      </router-link>
      <router-link v-else key="expand" class="sidebar-logo-link" to="/">
        <img :src="logo" alt="" class="sidebar-logo" />
        <span class="sidebar-title">{{ title }}</span>
      </router-link>
    </transition>
  </div>
</template>

<script setup>
import logo from '@/assets/logo/horizon.svg'
import useSettingsStore from '@/store/modules/settings'
import variables from '@/assets/styles/variables.module.scss'

defineProps({
  collapse: {
    type: Boolean,
    required: true
  }
})

const title = import.meta.env.VITE_APP_TITLE
const settingsStore = useSettingsStore()
const sideTheme = computed(() => settingsStore.sideTheme)

// 获取Logo背景色
const getLogoBackground = computed(() => {
  if (settingsStore.isDark) {
    return 'var(--sidebar-bg)'
  }
  return sideTheme.value === 'theme-dark' ? variables.menuBg : variables.menuLightBg
})

// 获取Logo文字颜色
const getLogoTextColor = computed(() => {
  if (settingsStore.isDark) {
    return 'var(--sidebar-text)'
  }
  return sideTheme.value === 'theme-dark' ? '#fff' : variables.menuLightText
})
</script>

<style scoped>
.sidebar-logo-container {
  height: var(--qx-navbar-height);
  background: v-bind(getLogoBackground);
  overflow: hidden;
}
.sidebar-logo-link {
  display: flex;
  height: 100%;
  white-space: nowrap;
  align-items: center;
  justify-content: center;
  gap: 10px;
  color: v-bind(getLogoTextColor);
}
.sidebar-logo { width: 34px; height: 34px; }
.sidebar-title { font-size: 16px; font-weight: 650; letter-spacing: .02em; }
.sidebarLogoFade-enter-active { transition: opacity .18s ease; }
.sidebarLogoFade-enter-from { opacity: 0; }
</style>
