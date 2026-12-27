import { reactive, ref, watch } from 'vue'
import { listAlerts } from '@/api/nursing/alert'

// 仅合并列表刷新，收件和回执仍逐条处理。
export function useAlertList(range) {
  const defaults = {
    id: undefined, deviceName: '', status: undefined, type: undefined,
    mine: undefined, awaitingMe: undefined, overdue: undefined, seriesOf: undefined
  }
  const query = reactive({ pageNum: 1, pageSize: 10, ...defaults })
  const rows = ref([])
  const total = ref(0)
  const loading = ref(false)
  const loadFailed = ref(false)
  const lastSuccess = ref(null)
  let current

  function invalidate() {
    current = undefined
    loading.value = false
    rows.value = []
    total.value = 0
    loadFailed.value = false
    lastSuccess.value = null
  }

  // 即使筛选条件从 A 切到 B 又切回 A，也不能复用第一次请求。
  watch(() => JSON.stringify([query, range.value]), invalidate, { flush: 'sync' })

  async function refresh() {
    const request = current = { again: false }
    loading.value = true
    try {
      const result = await listAlerts({ ...query, startTime: range.value?.[0], endTime: range.value?.[1] })
      if (current !== request) return
      if (!Array.isArray(result.rows) || !Number.isFinite(result.total)) throw new Error()
      rows.value = result.rows
      total.value = result.total
      loadFailed.value = false
      lastSuccess.value = new Date()
    } catch {
      if (current === request) loadFailed.value = true
    } finally {
      if (current === request) {
        current = undefined
        if (request.again) await refresh()
        else loading.value = false
      }
    }
  }

  function pushed() {
    if (current) current.again = true
    else refresh()
  }

  function search() {
    query.pageNum = 1
    return refresh()
  }

  function reset(filters = {}) {
    range.value = []
    Object.assign(query, { ...defaults, ...filters })
    return search()
  }

  return { query, rows, total, loading, loadFailed, lastSuccess, refresh, search, reset, pushed, invalidate }
}
