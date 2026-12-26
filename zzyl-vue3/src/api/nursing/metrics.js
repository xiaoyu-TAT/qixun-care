import request from '@/utils/request'

export function listHealthResidents() {
  return request({ url: '/nursing/insights/health', method: 'get' })
}

export function getHealthTrend(checkInId, days) {
  return request({ url: '/nursing/insights/health', method: 'get', params: { checkInId, days } })
}
