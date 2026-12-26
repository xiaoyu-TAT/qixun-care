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

const attributes = {
  BodyTemp: ['体温', '℃'],
  xueyang: ['血氧', '%'],
  HeartRate: ['心率', '次/分'],
  BatteryPercentage: ['电量', '%'],
  CurrentHumidity: ['湿度', '%'],
  IndoorTemperature: ['温度', '℃'],
  SmokeSensorState: ['烟雾状态'],
  BedTime: ['离床时间'],
  BedExitCount: ['离床次数', '次'],
  SleepPhaseState: ['睡眠状态'],
  RespiratoryRate: ['呼吸率', '次/分']
}

// 样例没有云端物模型。缺失项保留名称和单位，不代填数值或上报时间。
export function sampleBandReadings(values) {
  const serviceId = 'watch_services'
  return ['HeartRate', 'xueyang', 'BodyTemp'].map(functionId => {
    const [name, unit] = attributes[functionId]
    const item = values.find(row => row.serviceId === serviceId && row.functionId === functionId)
    return { ...item, serviceId, functionId, name, unit }
  })
}

export function readingLabel(key) {
  return attributes[key]?.[0] || key
}

const stateLabels = {
  SmokeSensorState: { 0: '正常', 1: '检测到烟雾', false: '正常', true: '检测到烟雾' }
}
export function displayValue(item) {
  if (item.value == null || item.value === '') return '—'
  if (item.functionId === 'BedTime' && /^\d{8}T\d{6}Z$/.test(item.value)) {
    const iso = item.value.replace(/^(\d{4})(\d\d)(\d\d)T(\d\d)(\d\d)(\d\d)Z$/, '$1-$2-$3T$4:$5:$6Z')
    return new Date(iso).toLocaleString('zh-CN', { timeZone: 'Asia/Shanghai', hour12: false })
  }
  const unit = item.unit || attributes[item.functionId]?.[1] || ''
  return stateLabels[item.functionId]?.[item.value] ?? String(item.value) + unit
}
