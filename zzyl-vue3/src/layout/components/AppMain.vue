<template>
  <section class="app-main">
    <h1 v-if="route.meta.title" class="page-title">{{ route.meta.title }}</h1>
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
import iframeToggle from "./IframeToggle/index"
import useTagsViewStore from '@/store/modules/tagsView'

const route = useRoute()
const tagsViewStore = useTagsViewStore()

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

/* 只有普通列表补充路由标题，独立工作区沿用自己的标题和操作栏。 */
.page-title { display: none; }
.app-main:has(> .app-container):not(:has(> .home, > .qx-workspace, > .app-container h1)) .page-title {
  display: block;
  margin: var(--qx-gutter) var(--qx-gutter) 16px;
  font-size: 22px;
  line-height: 1.4;
  font-weight: 650;
  color: var(--qx-ink);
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

