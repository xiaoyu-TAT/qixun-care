<template>
  <div class="header-search">
    <button type="button" class="open-search" aria-label="搜索菜单" @click.stop="click">
      <el-icon :size="17"><Search /></el-icon><span>搜索菜单</span>
    </button>
    <el-dialog
      v-model="show"
      width="min(560px, 92vw)"
      title="搜索菜单"
      @opened="headerSearchSelectRef?.focus()"
      @close="close"
      append-to-body
    >
      <el-input
        v-model="search"
        ref="headerSearchSelectRef"
        size="large"
        aria-label="菜单名称或路径"
        @input="querySearch"
        prefix-icon="Search"
        placeholder="输入菜单名称或路径"
        clearable
        @keyup.enter="selectActiveResult"
        @keydown.up.prevent="navigateResult('up')"
        @keydown.down.prevent="navigateResult('down')"
      >
      </el-input>

      <div ref="results" class="result-wrap">
        <el-scrollbar>
          <p v-if="!options.length" class="no-match">未找到菜单，请换个关键词。</p>
          <button v-for="(item, index) in options" :key="item.path" type="button"
            class="search-item" :class="{ current: index === activeIndex }"
            @mouseenter="activeIndex = index" @mouseleave="activeIndex = -1" @click="change(item)">
            <svg-icon :icon-class="item.icon || 'menu'" />
            <span>{{ item.title.join(' / ') }}</span>
            <el-icon v-show="index === activeIndex"><Right /></el-icon>
          </button>
        </el-scrollbar>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import Fuse from 'fuse.js'
import { getNormalPath } from '@/utils/ruoyi'
import { isHttp } from '@/utils/validate'
import usePermissionStore from '@/store/modules/permission'

const search = ref('')
const options = ref([])
const results = ref(null)
const searchPool = ref([])
const activeIndex = ref(-1)
const show = ref(false)
const fuse = ref(undefined)
const headerSearchSelectRef = ref(null)
const router = useRouter()
const routes = computed(() => usePermissionStore().defaultRoutes)

function click() {
  show.value = !show.value
  if (show.value) {
    options.value = searchPool.value
  }
}

function close() {
  headerSearchSelectRef.value && headerSearchSelectRef.value.blur()
  search.value = ''
  options.value = []
  show.value = false
  activeIndex.value = -1
}

function change(val) {
  const path = val.path
  const query = val.query
  if (isHttp(path)) {
    // http(s):// 路径新窗口打开
    const pindex = path.indexOf("http")
    window.open(path.substr(pindex, path.length), "_blank")
  } else {
    if (query) {
      router.push({ path: path, query: JSON.parse(query) })
    } else {
      router.push(path)
    }
  }

  search.value = ''
  options.value = []
  nextTick(() => {
    show.value = false
  })
}

function initFuse(list) {
  fuse.value = new Fuse(list, {
    shouldSort: true,
    threshold: 0.4,
    location: 0,
    distance: 100,
    minMatchCharLength: 1,
    keys: [{
      name: 'title',
      weight: 0.7
    }, {
      name: 'path',
      weight: 0.3
    }]
  })
}

// Filter out the routes that can be displayed in the sidebar
// And generate the internationalized title
function generateRoutes(routes, basePath = '', prefixTitle = []) {
  let res = []

  for (const r of routes) {
    // skip hidden router
    if (r.hidden) { continue }
    const p = r.path.length > 0 && r.path[0] === '/' ? r.path : '/' + r.path
    const data = {
      path: !isHttp(r.path) ? getNormalPath(basePath + p) : r.path,
      title: [...prefixTitle],
      icon: ''
    }

    if (r.meta && r.meta.title) {
      data.title = [...data.title, r.meta.title]
      data.icon = r.meta.icon
      if (r.redirect !== "noRedirect") {
        // only push the routes with title
        // special case: need to exclude parent router without redirect
        res.push(data)
      }
    }
    if (r.query) {
      data.query = r.query
    }

    // recursive child routes
    if (r.children) {
      const tempRoutes = generateRoutes(r.children, data.path, data.title)
      if (tempRoutes.length >= 1) {
        res = [...res, ...tempRoutes]
      }
    }
  }
  return res
}

function querySearch(query) {
  activeIndex.value = -1
  if (query !== '') {
    options.value = fuse.value.search(query).map((item) => item.item) ?? searchPool.value
  } else {
    options.value = searchPool.value
  }
}

function navigateResult(direction) {
  if (direction === "up") {
    activeIndex.value = activeIndex.value <= 0 ? options.value.length - 1 : activeIndex.value - 1
  } else if (direction === "down") {
    activeIndex.value = activeIndex.value >= options.value.length - 1 ? 0 : activeIndex.value + 1
  }
}

watch(activeIndex, index => {
  if (index >= 0) nextTick(() => results.value?.querySelector('.current')?.scrollIntoView({ block: 'nearest' }))
})

function selectActiveResult() {
  if (options.value.length > 0 && activeIndex.value >= 0) {
    change(options.value[activeIndex.value])
  }
}

onMounted(() => {
  searchPool.value = generateRoutes(routes.value)
})

watch(searchPool, (list) => {
  initFuse(list)
})
</script>

<style scoped>
.open-search, .search-item {
  display: flex;
  align-items: center;
  color: var(--qx-muted);
  cursor: pointer;
  font: inherit;
  font-size: 14px;
  border: 0;
  border-radius: 8px;
}
.open-search {
  gap: 8px;
  padding: 0 14px;
  background: var(--qx-soft);
  height: 34px;
  margin-right: 8px;
}
.open-search:hover, .search-item.current, .search-item:focus-visible {
  color: var(--qx-accent);
  background: var(--qx-tint);
}
.search-item {
  width: 100%;
  background: none;
  gap: 12px;
  min-height: 44px;
  text-align: left;
  padding: 10px 12px;
  overflow-wrap: anywhere;
}
.search-item span { flex: 1; }
.result-wrap { height: min(320px, 54vh); margin-top: 12px; }
.no-match { color: var(--qx-muted); text-align: center; margin: 44px 0; }
@media (max-width: 1120px) {
  .open-search { background: transparent; margin: 0; padding: 8px; }
  .open-search span { display: none; }
}
</style>
