export function summarize(rows) {
  const totals = {
    total: 0, waitingCount: 0, responseSeconds: 0, responseCount: 0, handlingSeconds: 0,
    handlingCount: 0, completionSeconds: 0, completedCount: 0, timedCount: 0, overdueCount: 0
  }
  for (const row of rows) {
    for (const key of Object.keys(totals)) totals[key] += Number(row[key] ?? 0)
  }
  return totals
}

export function duration(seconds, count) {
  if (!count) return '—'
  const average = Math.round(seconds / count)
  if (!average) return '0秒'
  const hours = Math.floor(average / 3600)
  const minutes = Math.floor(average / 60) % 60
  const rest = average % 60
  return (hours ? hours + '时' : '') + (minutes ? minutes + '分' : '') + (rest ? rest + '秒' : '')
}

export function timeoutRate({ overdueCount, timedCount }) {
  return timedCount ? Math.round(1000 * overdueCount / timedCount) / 10 + '%' : '—'
}
