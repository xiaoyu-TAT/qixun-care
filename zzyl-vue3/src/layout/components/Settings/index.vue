<template>
  <el-drawer v-model="showSettings" title="界面设置" direction="rtl" size="min(340px, 100vw)">
    <h3 class="drawer-title">侧栏外观</h3>
    <div class="theme-options">
      <button v-for="item in themes" :key="item.key" type="button" :aria-pressed="sideTheme === item.key"
        @click="handleTheme(item.key)">
        <img :src="item.image" alt="" width="54" />
        {{ item.label }}
      </button>
    </div>
    <div class="drawer-item">
      <span>主题颜色</span>
      <span class="comp-style">
        <el-color-picker v-model="theme" :predefine="predefineColors" @change="themeChange"/>
      </span>
    </div>
    <el-divider />

    <h3 class="drawer-title">界面布局</h3>

    <div class="drawer-item">
      <span>使用顶部导航</span>
      <span class="comp-style">
        <el-switch aria-label="使用顶部导航" v-model="settingsStore.topNav" @change="topNavChange" class="drawer-switch" />
      </span>
    </div>

    <div class="drawer-item">
      <span>显示页面标签栏</span>
      <span class="comp-style">
        <el-switch aria-label="显示页面标签栏" v-model="settingsStore.tagsView" class="drawer-switch" />
      </span>
    </div>

    <div class="drawer-item">
      <span>固定顶部栏</span>
      <span class="comp-style">
        <el-switch aria-label="固定顶部栏" v-model="settingsStore.fixedHeader" class="drawer-switch" />
      </span>
    </div>

    <div class="drawer-item">
      <span>显示平台标识</span>
      <span class="comp-style">
        <el-switch aria-label="显示平台标识" v-model="settingsStore.sidebarLogo" class="drawer-switch" />
      </span>
    </div>

    <div class="drawer-item">
      <span>浏览器标题显示页面名称</span>
      <span class="comp-style">
        <el-switch aria-label="浏览器标题显示页面名称" v-model="settingsStore.dynamicTitle" @change="dynamicTitleChange" class="drawer-switch" />
      </span>
    </div>

    <el-divider />

    <el-button type="primary" @click="saveSetting">保存设置</el-button>
    <el-button @click="resetSetting">恢复默认</el-button>
  </el-drawer>

</template>

<script setup>
import useAppStore from '@/store/modules/app'
import dark from '@/assets/images/dark.svg'
import light from '@/assets/images/light.svg'
import useSettingsStore from '@/store/modules/settings'
import usePermissionStore from '@/store/modules/permission'
import { handleThemeStyle } from '@/utils/theme'

const themes = [
  { key: 'theme-light', label: '浅色', image: light },
  { key: 'theme-dark', label: '深色', image: dark }
]
const { proxy } = getCurrentInstance()
const appStore = useAppStore()
const settingsStore = useSettingsStore()
const permissionStore = usePermissionStore()
const showSettings = ref(false)
const theme = ref(settingsStore.theme)
const sideTheme = ref(settingsStore.sideTheme)
const storeSettings = computed(() => settingsStore)
const predefineColors = ref(["#409EFF", "#ff4500", "#ff8c00", "#ffd700", "#90ee90", "#00ced1", "#1e90ff", "#c71585"])

/** 是否需要topnav */
function topNavChange(val) {
  if (!val) {
    appStore.toggleSideBarHide(false)
    permissionStore.setSidebarRouters(permissionStore.defaultRoutes)
  }
}

/** 是否需要dynamicTitle */
function dynamicTitleChange() {
  useSettingsStore().setTitle(useSettingsStore().title)
}

function themeChange(val) {
  settingsStore.theme = val
  handleThemeStyle(val)
}

function handleTheme(val) {
  settingsStore.sideTheme = val
  sideTheme.value = val
}

function saveSetting() {
  proxy.$modal.loading("正在保存设置…")
  let layoutSetting = {
    "topNav": storeSettings.value.topNav,
    "tagsView": storeSettings.value.tagsView,
    "fixedHeader": storeSettings.value.fixedHeader,
    "sidebarLogo": storeSettings.value.sidebarLogo,
    "dynamicTitle": storeSettings.value.dynamicTitle,
    "sideTheme": storeSettings.value.sideTheme,
    "theme": storeSettings.value.theme
  }
  localStorage.setItem("layout-setting", JSON.stringify(layoutSetting))
  proxy.$modal.closeLoading()
  proxy.$modal.msgSuccess("已在此浏览器保存设置")
}

function resetSetting() {
  proxy.$modal.loading("正在恢复默认设置…")
  localStorage.removeItem("layout-setting")
  setTimeout("window.location.reload()", 1000)
}

function openSetting() {
  showSettings.value = true
}

defineExpose({
  openSetting
})
</script>

<style scoped>
.drawer-title { margin: 0 0 12px; font-size: 16px; font-weight: 600; }
.theme-options { display: flex; gap: 12px; margin-bottom: 14px; }
.theme-options button {
  flex: 1;
  display: flex;
  gap: 12px;
  align-items: center;
  justify-content: center;
  border-radius: 10px;
  border: 1px solid var(--qx-border);
  color: var(--qx-ink);
  background: var(--qx-surface);
  padding: 12px 8px;
  cursor: pointer;
}
.theme-options [aria-pressed="true"] { border-color: var(--qx-accent); background: var(--qx-tint); }
.drawer-item { display: flex; justify-content: space-between; align-items: center; font-size: 14px; padding: 6px 0; }
</style>
