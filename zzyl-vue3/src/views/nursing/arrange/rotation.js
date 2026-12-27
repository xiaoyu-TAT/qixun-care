import { shifts } from './task.js'

export const weekdays = ['周一', '周二', '周三', '周四', '周五', '周六', '周日']

// 日期已按上海日历确定，只在 UTC 下做日历运算，避免浏览器时区改变星期。
export function weekOf(day) {
  const date = new Date(day + 'T00:00:00Z')
  const monday = date.getTime() - ((date.getUTCDay() + 6) % 7) * 86400000
  return weekdays.map((_, i) => new Date(monday + i * 86400000).toISOString().slice(0, 10))
}

export function copyRow({ shiftNo, baseUserId, days }) {
  return { shiftNo, baseUserId, days: [...days] }
}

export function reliefs(row) {
  const byUser = new Map()
  row.days.forEach((id, i) => {
    if (id === row.baseUserId) return
    if (!byUser.has(id)) byUser.set(id, [])
    byUser.get(id).push(weekdays[i])
  })
  return byUser
}

// 按整周检查，允许先暂存一边的换班，双方调整完毕才能一起保存。
export function rotationIssues(rows, staff) {
  const issues = new Map()
  const bases = new Set()
  const owners = weekdays.map(() => new Map())
  for (const row of rows) {
    const { baseUserId: base, days, shiftNo } = row
    if (!staff.has(base)) issues.set(base, '原岗人员已不可用，请移除此岗。')
    else if (bases.has(base)) issues.set(base, '原岗重复，请保留一个班次。')
    else if (!shifts[shiftNo] || days.length !== 7) issues.set(base, '请补全班次和七天的安排。')
    bases.add(base)
    weekdays.forEach((label, i) => {
      const user = days[i]
      if (!staff.has(user)) {
        if (!issues.has(base)) issues.set(base, label + '值班人不可用，请重新选择。')
        return
      }
      const other = owners[i].get(user)
      if (other) {
        const reason = label + '的' + staff.get(user) + '已在另一岗值班，请调整。'
        if (!issues.has(other)) issues.set(other, reason)
        if (!issues.has(base)) issues.set(base, reason)
      }
      owners[i].set(user, base)
    })
  }
  return issues
}
