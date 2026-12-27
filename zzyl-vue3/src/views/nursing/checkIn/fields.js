export const kinships = ['子女', '配偶', '亲属', '朋友', '社工', '其他']
export const photos = [
  { field: 'image', title: '一寸照片', category: 'elder-photo' },
  { field: 'idCardPortraitImg', title: '身份证人像面', category: 'identity' },
  { field: 'idCardNationalEmblemImg', title: '身份证国徽面', category: 'identity' }
]
export const fees = [
  { field: 'nursingFee', title: '护理费', locked: true },
  { field: 'bedFee', title: '床位费', locked: true },
  { field: 'deposit', title: '押金' },
  { field: 'otherFees', title: '其他费用' },
  { field: 'insurancePayment', title: '医保支付' },
  { field: 'governmentSubsidy', title: '政府补贴' }
]
export const currency = value => '¥' + Number(value || 0).toFixed(2)

export const required = label => [{ required: true, message: '请填写' + label, trigger: 'change' }]
export const phoneRule = [...required('联系电话'), { pattern: /^[+]?[0-9][0-9 -]{5,18}$/, message: '电话格式不正确', trigger: 'blur' }]

export const idCardPattern = /^\d{17}[\dXx]$/

// 证件变更时清除旧的自动日期，手动选择的生日由登记人确认。
export function changeIdCard(elder, value, manualBirthday) {
  const idCardNo = value.trim()
  const next = { ...elder, idCardNo }
  if (manualBirthday) return next

  next.birthday = null
  if (!idCardPattern.test(idCardNo)) return next
  const birthday = [idCardNo.slice(6, 10), idCardNo.slice(10, 12), idCardNo.slice(12, 14)].join('-')
  const [year, month, day] = birthday.split('-').map(Number)
  const date = new Date(year, month - 1, day)
  if (date <= new Date() && date.getFullYear() === year && date.getMonth() + 1 === month && date.getDate() === day) {
    next.birthday = birthday
  }
  return next
}

export const stayStates = {
  ACTIVE: '当前在住', RESERVED: '已登记预留', EXPIRED: '到期待办', TERMINATED: '合同已终止',
  REVIEW: '资料待核对', CLOSED: '已退住'
}

export function reminder(row) {
  if (!['ACTIVE', 'RESERVED'].includes(row.stayState) || row.daysLeft == null || row.daysLeft > 30) return ''
  return row.daysLeft === 0 ? '今日到期' : row.daysLeft + ' 天后到期'
}
