import { computed, ref } from 'vue'

const query = 'nursing:checkIn:query'
const care = 'nursing:care:list'
const tabs = [
  { key: 'profile', title: '基本资料', permissions: [query] },
  { key: 'contract', title: '合同', permissions: [query], alternate: 'changes' },
  { key: 'care', title: '护理和交接', permissions: [care], alternate: 'transfers' },
  { key: 'watch', title: '手表趋势与缺测', permissions: [care, 'nursing:insights:list'] },
  { key: 'alerts', title: '报警和处置', permissions: ['nursing:alertData:list'], alternate: 'personalAlerts' },
  { key: 'assessments', title: '健康评估', permissions: ['nursing:healthAssessment:list'] },
  { key: 'orders', title: '订单及账单', permissions: ['nursing:order:list'] }
]

export function orderStatus(status) {
  return ['待服务', '已完成', '已取消', '服务中', '已中止'][status] ?? '请到护理订单核对'
}

export function billStatus(row) {
  if (row.status !== 1 || !row.billId) return '暂无账单'
  return row.confirmedAt ? time(row.confirmedAt) + ' 已核对' : '待家属核对'
}

export function dutyStatus(row) {
  if (row.status !== 2) return ''
  const owner = row.ownedByMe ? '本人负责' : '其他员工负责'
  if (!row.handoverPending) return owner
  return owner + (row.awaitingMe ? ' · 待我接班' : ' · 交班中')
}

export function trendDays(report) {
  const days = new Map()
  for (const item of report.indicators) {
    for (const { day, average } of item.days) {
      if (!days.has(day)) days.set(day, { day })
      days.get(day)[item.key] = day < report.since.slice(0, 10) ? '时段外' : average ?? '缺测'
    }
  }
  return [...days.values()].reverse()
}

export function useArchive(api, has) {
  const allowed = computed(() => has('nursing:archive:list') && has('nursing:checkIn:list'))
  const canHistory = computed(() => allowed.value && has(query))
  const panels = computed(() => tabs.map(tab => ({
    ...tab, enabled: allowed.value && tab.permissions.every(has)
  })))
  const directory = ref([])
  const directoryTotal = ref(0)
  const directoryPage = ref(1)
  const directoryBusy = ref(false)
  const directoryFailed = ref(false)
  const scope = ref('')
  const anchor = ref(null)
  const selected = ref(null)
  const section = ref('')
  const detail = ref(null)
  const rows = ref([])
  const total = ref(0)
  const current = ref(1)
  const days = ref(7)
  const loading = ref(false)
  const failed = ref(false)
  const active = computed(() => panels.value.find(t => t.key === section.value || t.alternate === section.value))
  const historicalWatch = computed(() => section.value === 'watch' && selected.value?.stayState !== 'ACTIVE')
  let keyword = ''
  let directoryVersion = 0
  let contentVersion = 0

  // 目录和栏目分别计数，同一个入住编号再次被选中时旧请求仍会失效。
  function resetContent() {
    contentVersion++
    detail.value = null
    rows.value = []
    total.value = 0
    loading.value = failed.value = false
  }

  function deselect() {
    resetContent()
    selected.value = null
    section.value = ''
    days.value = 7
    current.value = 1
  }

  function clear() {
    directoryVersion++
    directory.value = []
    directoryTotal.value = 0
    directoryPage.value = 1
    directoryFailed.value = directoryBusy.value = false
    keyword = ''
    scope.value = ''
    anchor.value = null
    deselect()
  }

  function search(name) {
    const state = scope.value
    clear()
    if (canHistory.value) scope.value = state
    keyword = name.trim()
    return list(1)
  }

  function filter(state) {
    if (!canHistory.value) return
    deselect()
    scope.value = state
    return list(1)
  }

  function history() {
    if (!canHistory.value || !selected.value) return
    anchor.value = selected.value
    return list(1)
  }

  async function list(page) {
    if (!allowed.value || (anchor.value && !canHistory.value)) return clear()
    const version = ++directoryVersion
    directory.value = []
    directoryTotal.value = 0
    directoryPage.value = page
    directoryBusy.value = true
    directoryFailed.value = false
    const params = { pageNum: page, pageSize: 6 }
    if (canHistory.value && scope.value) params.scope = scope.value
    try {
      const result = anchor.value
        ? await api.load(anchor.value.checkInId, 'stays', params)
        : await api.search(keyword, params)
      if (version !== directoryVersion) return
      directory.value = result.rows
      directoryTotal.value = result.total
    } catch {
      if (version !== directoryVersion) return
      directoryFailed.value = true
      deselect()
    } finally {
      if (version === directoryVersion) directoryBusy.value = false
    }
  }

  function choose(stay) {
    if (directoryBusy.value) clear()
    else deselect()
    if (!allowed.value || (stay.stayState !== 'ACTIVE' && !canHistory.value)) return
    selected.value = stay
    const first = panels.value.find(t => t.enabled)
    if (first) return open(first.key)
  }

  function open(key) {
    if (!selected.value || !panels.value.some(t => t.enabled && (t.key === key || t.alternate === key))) return
    section.value = key
    return refresh(1)
  }

  async function refresh(page = 1) {
    resetContent()
    current.value = page
    if (!selected.value || !active.value?.enabled || historicalWatch.value) return
    const version = contentVersion
    loading.value = true
    const key = section.value
    const params = key === 'watch' ? { days: days.value }
      : ['profile', 'contract'].includes(key) ? {} : { pageNum: page, pageSize: 10 }
    try {
      const result = await api.load(selected.value.checkInId, key, params)
      if (version !== contentVersion) return
      detail.value = result.data ?? null
      rows.value = result.rows ?? []
      total.value = result.total ?? 0
    } catch {
      if (version === contentVersion) failed.value = true
    } finally {
      if (version === contentVersion) loading.value = false
    }
  }

  return {
    allowed, canHistory, panels, directory, directoryTotal, directoryPage, directoryBusy, directoryFailed,
    anchor, selected, section, active, detail, rows, total, current, days, historicalWatch, loading, failed,
    scope, filter, search, list, choose, history, open, refresh, clear
  }
}

export const time = value => value ? value.replace('T', ' ').slice(0, 16) : '—'
export const money = value => value == null ? '—' : '¥' + value
