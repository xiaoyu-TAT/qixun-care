import { reactive, ref } from 'vue'

// 监测页共用分页与筛选。连续切换设备、指标时只接受最后一次请求。
export function useMonitorList(fetchPage, defaults = {}) {
  const query = reactive({ pageNum: 1, pageSize: 10, ...defaults })
  const rows = ref([])
  const total = ref(0)
  const loading = ref(false)
  const failed = ref(false)
  let version = 0

  async function refresh() {
    const current = ++version
    loading.value = true
    failed.value = false
    try {
      const result = await fetchPage({ ...query })
      if (current !== version) return
      rows.value = result.rows
      total.value = result.total
    } catch {
      if (current !== version) return
      failed.value = true
      rows.value = []
      total.value = 0
    } finally {
      if (current === version) loading.value = false
    }
  }

  function search() {
    query.pageNum = 1
    return refresh()
  }

  function reset() {
    Object.assign(query, defaults)
    return search()
  }

  function afterRemove() {
    if (rows.value.length === 1 && query.pageNum > 1) query.pageNum--
    return refresh()
  }

  return { query, rows, total, loading, failed, refresh, search, reset, afterRemove }
}
