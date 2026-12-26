import request from '@/utils/request'

export function listHealthResidents() {
  return request({ url: '/nursing/insights/health', method: 'get' })
}

export function getHealthTrend(checkInId, days) {
  return request({ url: '/nursing/insights/health', method: 'get', params: { checkInId, days } })
}

export function getOperations(days) {
  return request({ url: '/nursing/insights/operations', method: 'get', params: { days } })
}
