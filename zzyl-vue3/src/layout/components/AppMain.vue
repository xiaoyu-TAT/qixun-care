<template>
  <section class="app-main">
    <div v-if="route.meta.title" class="page-title">
      <FolioHead :title="route.meta.title" :scene="scene" />
    </div>
    <router-view v-slot="{ Component, route }">
      <transition name="fade-transform" mode="out-in">
        <keep-alive :include="tagsViewStore.cachedViews">
          <component v-if="!route.meta.link" :is="Component" :key="route.path"/>
        </keep-alive>
      </transition>
    </router-view>
    <iframe-toggle />
  </section>
</template>

<script setup>
import FolioHead from '@/components/FolioHead/index.vue'
import iframeToggle from "./IframeToggle/index"
import useTagsViewStore from '@/store/modules/tagsView'

const route = useRoute()
const tagsViewStore = useTagsViewStore()

// 同一业务目录沿用相同取景，编辑页跟随菜单所在的目录。
const scene = computed(() => {
  const path = route.meta.activeMenu || route.path
  if (path.startsWith('/system/')) return 'pine'
  if (path.startsWith('/monitor/') || path.startsWith('/iot/')) return 'reeds'
  if (path.startsWith('/enterQuit/') || path.startsWith('/liveIn/')) return 'lake'
  if (path.startsWith('/tool/') || /\/(order|reservation)$/.test(path)) return 'bridge'
  return 'ginkgo'
})

onMounted(() => {
  addIframe()
})

watchEffect(() => {
  addIframe()
})

function addIframe() {
  if (route.meta.link) {
    useTagsViewStore().addIframeView(route)
  }
}
</script>

<style lang="scss" scoped>
.app-main {
  width: 100%;
  position: relative;
  min-height: calc(100vh - var(--qx-header-height));
  overflow: hidden;
}

.fixed-header + .app-main {
  padding-top: var(--qx-header-height);
  min-height: 100vh;
}

/* 工作区自带标题，普通列表和编辑页复用路由标题。 */
.page-title {
  display: none;
  container-type: inline-size;
  padding-inline: var(--gutter);
}
.app-main:has(> .app-container):not(:has(> .app-container > .folio-head, > .app-container.assistant)) > .page-title {
  display: block;
}
</style>

<style lang="scss">
// fix css style bug in open el-dialog
.el-popup-parent--hidden {
  .fixed-header {
    padding-right: 6px;
  }
}

::-webkit-scrollbar {
  width: 6px;
  height: 6px;
}

::-webkit-scrollbar-track {
  background-color: transparent;
}

::-webkit-scrollbar-thumb {
  background-color: var(--el-border-color-darker);
  border-radius: 3px;
}
</style>

