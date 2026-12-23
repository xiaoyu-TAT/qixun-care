// 同名属性可能出现在多个服务中，按服务和属性共同匹配。
export function describeProperties(model, values) {
  const keys = new Map()
  for (const service of model) {
    for (const field of service.properties) {
      const key = service.service_id + ':' + field.property_name
      keys.set(key, {
        serviceId: service.service_id,
        functionId: field.property_name,
        name: field.description || field.property_name,
        unit: field.unit,
        dataType: field.data_type
      })
    }
  }
  for (const item of values) {
    const key = item.serviceId + ':' + item.functionId
    keys.set(key, { name: item.functionId, ...keys.get(key), ...item })
  }
  return [...keys.values()]
}

const stateLabels = {
  SmokeSensorState: { 0: '正常', 1: '检测到烟雾', false: '正常', true: '检测到烟雾' }
}
export function displayValue(item) {
  if (item.value == null || item.value === '') return '—'
  return stateLabels[item.functionId]?.[item.value] ?? String(item.value) + (item.unit || '')
}
