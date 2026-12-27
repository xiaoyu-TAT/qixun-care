// 旧计划允许自由文本。切换周期、减少频次时保留原文，避免选择器清空未解析的时间。
export function useTimePicker(item) {
  return !item.legacyTime && item.executeCycle === 0 && item.executeFrequency === 1 &&
    (!item.executeTime || /^([01]\d|2[0-3]):[0-5]\d:[0-5]\d$/.test(item.executeTime))
}

export function timeHint(item) {
  if (item.executeCycle === 1) return '每周按周一至周日填写 1–7，例如 1/3@08:30 表示周一、周三各一次。单次只填时间时沿用入住日的星期。'
  if (item.executeCycle === 2) return '每月按日号填写 1–31，例如 1/15@08:30 表示每月 1 日和 15 日各一次。指定日号在短月不存在时跳过。单次只填时间时沿用入住日号，短月取月末。'
  return '每天多个时点用顿号分隔，例如 08:00、18:00 表示每天两次。'
}

// 每一行独立编号，同样的输入再次出现时也不接收前一次的响应。
export function previewLoader(request, publish) {
  let version = 0
  return {
    clear() {
      version++
      publish({})
    },
    async load(data) {
      const current = ++version
      publish({ loading: true })
      try {
        const response = await request(data)
        if (current === version) publish(response.data ? { data: response.data } : { failed: true })
      } catch {
        if (current === version) publish({ failed: true })
      }
    }
  }
}
