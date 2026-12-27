import { ref } from 'vue'

const tools = [
  { key: 'basic', permission: 'basic', label: '在住档案' },
  { key: 'health', permission: 'health', label: '最近评估' },
  { key: 'tasks', permission: 'tasks', label: '今日护理任务', list: true, requires: 'nursing:care:list' },
  { key: 'alerts', permission: 'alerts', label: '我的未完成报警', list: true, requires: 'nursing:alertData:list' },
  { key: 'contracts', permission: 'contracts', label: '近 30 天到期合同', list: true, requires: 'nursing:checkIn:query' },
  { key: 'reservations', permission: 'reservation', label: '待探访预约' }
]

export function availableTools(has) {
  if (!has('nursing:assistant:chat')) return []
  return tools.filter(t => has('nursing:assistant:' + t.permission) && (!t.requires || has(t.requires))
    && (t.key !== 'tasks' || has('nursing:care:execute') || has('nursing:care:manage')))
}

export function useLookup(fetchData) {
  const keyword = ref('')
  const result = ref(null)
  const loading = ref(false)
  let round = 0

  // 切换对象、会话或关闭时使上一次请求失效，包括同一编号的再次查询。
  function edit(value) {
    round++
    result.value = null
    loading.value = false
    keyword.value = value
  }

  async function run(action, date) {
    const tool = tools.find(t => t.key === action)
    const value = (action === 'reservations' ? date : keyword.value)?.trim()
    if (!tool || !value || loading.value) return
    if (tool.list && !/^(全部|[1-9]\d{0,9})$/.test(value)) return
    if (!tool.list && value === '全部') return
    const current = ++round
    result.value = null
    loading.value = true
    try {
      const { data, msg } = await fetchData(action, { keyword: value })
      if (current !== round) return
      result.value = { action, data, msg }
      // 档案和评估只有唯一匹配时才保留编号，禁止把同名名单的第一项当作选择。
      if (action === 'basic' || action === 'health') keyword.value = data.id ? String(data.id) : ''
    } catch {
      // 失败提示由统一请求拦截器处理。
    } finally {
      if (current === round) loading.value = false
    }
  }

  function choose(id) {
    const previous = result.value
    if (!previous?.data.candidates?.some(item => item.id === id)) return
    edit(String(id))
    return run(previous.action)
  }

  return { keyword, result, loading, edit, run, choose, clear: () => edit('') }
}
