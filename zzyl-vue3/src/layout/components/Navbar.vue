<template>
  <div class="navbar">
    <hamburger id="hamburger-container" :is-active="appStore.sidebar.opened" class="hamburger-container" @toggleClick="toggleSideBar" />
    <breadcrumb v-if="!settingsStore.topNav" id="breadcrumb-container" class="breadcrumb-container" />
    <top-nav v-if="settingsStore.topNav" id="topmenu-container" class="topmenu-container" />

    <div class="right-menu">
      <header-search id="header-search" class="right-menu-item" />
      <template v-if="appStore.device !== 'mobile'">
        <screenfull id="screenfull" class="right-menu-item hover-effect" />

        <el-tooltip :content="settingsStore.isDark ? '切换到浅色模式' : '切换到深色模式'" effect="dark" placement="bottom">
          <button type="button" :aria-label="settingsStore.isDark ? '切换到浅色模式' : '切换到深色模式'" class="right-menu-item hover-effect theme-switch-wrapper" @click="toggleTheme">
            <svg-icon v-if="settingsStore.isDark" icon-class="sunny" />
            <svg-icon v-if="!settingsStore.isDark" icon-class="moon" />
          </button>
        </el-tooltip>

        <el-tooltip content="控件大小" effect="dark" placement="bottom">
          <size-select id="size-select" class="right-menu-item hover-effect" />
        </el-tooltip>
      </template>

      <el-dropdown @command="handleCommand" class="avatar-container right-menu-item hover-effect" trigger="click">
        <div class="avatar-wrapper">
          <img :src="userStore.avatar" class="user-avatar" alt="" />
          <span class="user-nickname"> {{ userStore.nickName || userStore.name }} </span>
          <el-icon><ArrowDown /></el-icon>
        </div>
        <template #dropdown>
          <el-dropdown-menu>
            <router-link to="/user/profile">
              <el-dropdown-item>个人中心</el-dropdown-item>
            </router-link>
            <el-dropdown-item divided command="logout">
              <span>退出登录</span>
            </el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
      <button type="button" aria-label="界面设置" title="界面设置" class="right-menu-item hover-effect setting" @click="setLayout" v-if="settingsStore.showSettings">
        <el-icon><Setting /></el-icon>
      </button>
    </div>
  </div>
</template>

<script setup>
import { ElMessageBox } from 'element-plus'
import Breadcrumb from '@/components/Breadcrumb'
import TopNav from '@/components/TopNav'
import Hamburger from '@/components/Hamburger'
import Screenfull from '@/components/Screenfull'
import SizeSelect from '@/components/SizeSelect'
import HeaderSearch from '@/components/HeaderSearch'
import useAppStore from '@/store/modules/app'
import useUserStore from '@/store/modules/user'
import useSettingsStore from '@/store/modules/settings'

const appStore = useAppStore()
const userStore = useUserStore()
const settingsStore = useSettingsStore()

function toggleSideBar() {
  appStore.toggleSideBar()
}

function handleCommand(command) {
  switch (command) {
    case "setLayout":
      setLayout()
      break
    case "logout":
      logout()
      break
    default:
      break
  }
}

function logout() {
  ElMessageBox.confirm('退出后需要重新登录。', '退出登录？', {
    confirmButtonText: '退出登录',
    cancelButtonText: '取消',
    type: 'warning'
  }).then(() => {
    userStore.logOut().then(() => {
      location.href = '/index'
    })
  }).catch(() => { })
}

const emits = defineEmits(['setLayout'])
function setLayout() {
  emits('setLayout')
}

function toggleTheme() {
  settingsStore.toggleTheme()
}
</script>

<style lang="scss" scoped>
.navbar {
  display: flex;
  align-items: center;
  gap: 12px;
  height: var(--qx-navbar-height);
  padding: 0 var(--qx-gutter) 0 calc(var(--qx-gutter) - 6px);
  background: var(--qx-surface);
  border-bottom: 1px solid var(--qx-border);
  color: var(--qx-ink);

  .breadcrumb-container, .topmenu-container { flex: 1; min-width: 0; }
  .right-menu { display: flex; align-items: center; gap: 4px; margin-left: auto; }
  .right-menu-item, .hamburger-container {
    display: inline-flex;
    justify-content: center;
    align-items: center;
    min-width: 34px;
    height: 34px;
    border: 0;
    background: transparent;
    color: var(--qx-muted);
    border-radius: 8px;
    font-size: 18px;
  }
  .hover-effect, .hamburger-container {
    cursor: pointer;
    &:hover { background: var(--qx-soft); color: var(--qx-accent); }
  }
  .avatar-container { padding: 0 6px; margin-left: 6px; }
  .avatar-wrapper { display: flex; align-items: center; gap: 8px; }
  .user-avatar { width: 32px; height: 32px; border-radius: 50%; object-fit: cover; }
  .user-nickname {
    max-width: 110px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    font-weight: 550;
    font-size: 14px;
    color: var(--qx-ink);
  }
  .avatar-wrapper .el-icon { font-size: 12px; }
}
@media (max-width: 750px) {
  .navbar { gap: 4px; }
  .navbar .avatar-container { margin: 0; padding: 0; }
  .navbar .user-nickname, .navbar .avatar-wrapper .el-icon { display: none; }
}
</style>
