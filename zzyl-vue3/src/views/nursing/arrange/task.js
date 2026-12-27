export const labels = {
  detail: '护理任务详情',
  assign: '分配负责人',
  execute: '记录执行',
  handover: '交班',
  withdraw: '撤回交班',
  confirm: '确认接班'
}
export const statuses = ['待执行', '已完成', '执行异常', '已作废']
export const shifts = ['00:00–08:00', '08:00–16:00', '16:00–24:00']
export const time = value => value.replace('T', ' ').slice(0, 19)
export const today = () => new Date(Date.now() + 8 * 3600000).toISOString().slice(0, 10)
