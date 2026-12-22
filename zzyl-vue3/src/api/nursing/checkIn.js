import request from '@/utils/request'

export function listCheckIn(params) {
  return request({ url: '/nursing/checkIn/pageQuery', method: 'get', params })
}

export function applyCheckIn(data) {
  // 禁止通用防重逻辑把申请正文缓存到 sessionStorage，按钮和后端事务都防止重复办理。
  return request({ url: '/nursing/checkIn/apply', method: 'post', headers: { repeatSubmit: false }, data })
}

export function getCheckInInfo(id) {
  return request({ url: '/nursing/checkIn/detail/' + id, method: 'get' })
}

export function getOccupiedBed(bedId) {
  return request({ url: '/nursing/checkIn/bed/' + bedId, method: 'get' })
}
