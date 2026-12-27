export const risks = {
  healthy: { label: '健康', type: 'success', color: 'var(--positive)' },
  caution: { label: '提示', type: 'primary', color: 'var(--risk-note)' },
  risk: { label: '风险', type: 'warning', color: 'var(--risk-warning)' },
  danger: { label: '危险', type: 'danger', color: 'var(--risk-high)' },
  severeDanger: { label: '严重危险', type: 'danger', color: 'var(--risk-severe)' }
}
export const admission = ['已入住', '未入住']
export const suggestion = ['建议入住', '不建议入住']
export const systems = {
  breathingSystem: '呼吸系统', digestiveSystem: '消化系统', endocrineSystem: '内分泌系统',
  immuneSystem: '免疫系统', circulatorySystem: '循环系统', urinarySystem: '泌尿系统',
  motionSystem: '运动系统', senseSystem: '感官系统'
}

export function fileError(file) {
  if (!file || !/\.pdf$/i.test(file.name) || (file.type && file.type !== 'application/pdf')) return '请选择 PDF 文件'
  if (!file.size || file.size > 10 * 1024 * 1024) return '文件不能为空，大小不能超过 10 MB'
  return ''
}

function parse(value) {
  try {
    return JSON.parse(value)
  } catch {
    return null
  }
}

// 异常或缺失的数据不能解释为零分或“未检出异常”。
export function scores(json, labels) {
  const data = parse(json)
  return Object.entries(labels).map(([key, label]) => {
    const value = data?.[key]
    return { key, label, value: Number.isFinite(value) && value >= 0 && value <= 100 ? value : null }
  })
}

export function abnormalItems(json) {
  const data = parse(json)
  return Array.isArray(data) && data.every(item => item?.examinationItem) ? data : null
}
