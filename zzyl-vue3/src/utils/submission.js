// 只保留本窗口最近一次提交，过期及时释放，登录和护理资料都不写入浏览器存储。
export function createSubmissionGuard(schedule = setTimeout) {
  let previous
  return ({ method, url, data }) => {
    const body = typeof data === 'object' ? JSON.stringify(data) : data
    if (body?.length >= 5 * 1024 * 1024) return false
    const now = Date.now()
    if (previous && previous.method === method && previous.url === url &&
        previous.body === body && now - previous.time < 1000) return true
    const entry = { method, url, body, time: now }
    previous = entry
    schedule(() => {
      if (previous === entry) previous = undefined
    }, 1000)
    return false
  }
}
