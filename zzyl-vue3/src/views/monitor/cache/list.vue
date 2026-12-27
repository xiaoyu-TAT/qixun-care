<template>
  <div class="app-container monitor-sheet">
    <div class="sections browser">
      <section>
        <header>
          <h2>缓存列表</h2>
          <el-button link type="primary" icon="Refresh" aria-label="刷新缓存列表" @click="refreshCacheNames()" />
        </header>
        <el-table
          v-loading="loading"
          :data="cacheNames"
          height="100%"
          highlight-current-row
          @row-click="getCacheKeys"
        >
          <el-table-column label="序号" width="54" type="index" />
          <el-table-column label="缓存名称" prop="cacheName" :show-overflow-tooltip="true" :formatter="nameFormatter" />
          <el-table-column label="备注" prop="remark" :show-overflow-tooltip="true" />
          <el-table-column label="操作" width="58" align="center">
            <template #default="scope">
              <el-button link type="danger" icon="Delete" aria-label="清理该名称下的缓存" @click="handleClearCacheName(scope.row)" />
            </template>
          </el-table-column>
        </el-table>
      </section>
      <section>
        <header>
          <h2>键名列表</h2>
          <el-button link type="primary" icon="Refresh" aria-label="刷新键名列表" @click="refreshCacheKeys()" />
        </header>
        <el-table
          v-loading="subLoading"
          :data="cacheKeys"
          height="100%"
          highlight-current-row
          @row-click="handleCacheValue"
        >
          <el-table-column label="序号" width="54" type="index" />
          <el-table-column label="缓存键名" :show-overflow-tooltip="true" :formatter="keyFormatter" />
          <el-table-column label="操作" width="58" align="center">
            <template #default="scope">
              <el-button link type="danger" icon="Delete" aria-label="清理该缓存键" @click="handleClearCacheKey(scope.row)" />
            </template>
          </el-table-column>
        </el-table>
      </section>
      <section>
        <header>
          <h2>缓存内容</h2>
          <el-button link type="danger" icon="Delete" @click="handleClearCacheAll()">清理全部缓存</el-button>
        </header>
        <el-form :model="cacheForm" label-position="top">
          <el-form-item label="缓存名称" prop="cacheName">
            <el-input v-model="cacheForm.cacheName" :readOnly="true" />
          </el-form-item>
          <el-form-item label="缓存键名" prop="cacheKey">
            <el-input v-model="cacheForm.cacheKey" :readOnly="true" />
          </el-form-item>
          <el-form-item label="缓存内容" prop="cacheValue">
            <el-input v-model="cacheForm.cacheValue" type="textarea" :rows="8" :readOnly="true" />
          </el-form-item>
        </el-form>
      </section>
    </div>
  </div>
</template>

<script setup name="CacheList">
import { listCacheName, listCacheKey, getCacheValue, clearCacheName, clearCacheKey, clearCacheAll } from "@/api/monitor/cache"

const { proxy } = getCurrentInstance()

const cacheNames = ref([])
const cacheKeys = ref([])
const cacheForm = ref({})
const loading = ref(true)
const subLoading = ref(false)
const nowCacheName = ref("")

/** 查询缓存名称列表 */
function getCacheNames() {
  loading.value = true
  listCacheName().then(response => {
    cacheNames.value = response.data
    loading.value = false
  })
}

/** 刷新缓存名称列表 */
function refreshCacheNames() {
  getCacheNames()
  proxy.$modal.msgSuccess("刷新缓存列表成功")
}

/** 清理指定名称缓存 */
function handleClearCacheName(row) {
  clearCacheName(row.cacheName).then(response => {
    proxy.$modal.msgSuccess("清理缓存名称[" + row.cacheName + "]成功")
    getCacheKeys()
  })
}

/** 查询缓存键名列表 */
function getCacheKeys(row) {
  const cacheName = row !== undefined ? row.cacheName : nowCacheName.value
  if (cacheName === "") {
    return
  }
  subLoading.value = true
  listCacheKey(cacheName).then(response => {
    cacheKeys.value = response.data
    subLoading.value = false
    nowCacheName.value = cacheName
  })
}

/** 刷新缓存键名列表 */
function refreshCacheKeys() {
  getCacheKeys()
  proxy.$modal.msgSuccess("刷新键名列表成功")
}

/** 清理指定键名缓存 */
function handleClearCacheKey(cacheKey) {
  clearCacheKey(cacheKey).then(response => {
    proxy.$modal.msgSuccess("清理缓存键名[" + cacheKey + "]成功")
    getCacheKeys()
  })
}

/** 列表前缀去除 */
function nameFormatter(row) {
  return row.cacheName.replace(":", "")
}

/** 键名前缀去除 */
function keyFormatter(cacheKey) {
  return cacheKey.replace(nowCacheName.value, "")
}

/** 查询缓存内容详细 */
function handleCacheValue(cacheKey) {
  getCacheValue(nowCacheName.value, cacheKey).then(response => {
    cacheForm.value = response.data
  })
}

/** 清理全部缓存 */
function handleClearCacheAll() {
  clearCacheAll().then(response => {
    proxy.$modal.msgSuccess("清理全部缓存成功")
  })
}

getCacheNames()
</script>

<style scoped lang="scss">
@use '../panels';

.monitor-sheet .browser {
  grid-template-columns: minmax(0, 1.16fr) minmax(0, 1fr) minmax(0, 1fr);
  gap: clamp(22px, 2.6cqi, 50px);
}
.browser section {
  display: grid;
  grid-template-rows: auto minmax(0, 1fr);
  height: max(440px, calc(100vh - var(--qx-header-height) - 245px));
}
.browser section:last-child { height: auto; }
.browser header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
  gap: 10px;
}
.browser h2 { margin: 0; }
.browser :deep(.el-table__row) { cursor: pointer; }
.browser :deep(.el-table__body tr.current-row > td.el-table__cell) {
  background: var(--qx-tint);
  color: var(--brand);
}
@container monitor (max-width: 1000px) {
  .monitor-sheet .browser { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .browser section:last-child { grid-column: 1 / -1; }
}
@container monitor (max-width: 670px) {
  .monitor-sheet .browser { grid-template-columns: minmax(0, 1fr); }
  .browser section { height: clamp(300px, 45vh, 400px); }
}
</style>
