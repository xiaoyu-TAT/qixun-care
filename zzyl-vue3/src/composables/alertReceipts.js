// 同一窗口只在首次展示时弹窗。回执丢失可重发，不把收到通知当成员工接单。
export function createReceipts({ pending, acknowledge, display, active }) {
  const shown = new Set()
  let running = false
  let requested = false
  return async function flush() {
    if (!active()) return
    requested = true
    if (running) return
    running = true
    try {
      let lastPage
      while (requested && active()) {
        requested = false
        const { data } = await pending()
        if (!active()) break
        if (!data.length) continue
        const ids = data.map(item => item.id)
        const key = ids.join(',')
        if (key === lastPage) break
        lastPage = key
        const fresh = data.filter(item => !shown.has(item.id))
        if (fresh.length) display(fresh)
        for (const id of ids) shown.add(id)
        while (shown.size > 200) shown.delete(shown.values().next().value)
        if (!active()) break
        await acknowledge(ids)
        if (data.length === 50) requested = true
      }
    } catch {
      // 网络错误由请求层提示。未收到回执的记录留给下一次推送或重连。
    } finally {
      running = false
    }
  }
}
