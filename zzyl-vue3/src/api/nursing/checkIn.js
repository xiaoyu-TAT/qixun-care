import request from '@/utils/request'

export function listCheckIn({ pageNum, pageSize, elderName, idNumber, scope }) {
  return request({
    url: '/nursing/checkIn/search', method: 'post', params: { pageNum, pageSize },
    data: { elderName, idNumber, scope }, headers: { repeatSubmit: false }
  })
}

export function applyCheckIn(data) {
  // 入住申请由按钮和后端事务共同防重。
  return request({ url: '/nursing/checkIn/apply', method: 'post', headers: { repeatSubmit: false }, data })
}

export function getCheckInInfo(id) {
  return request({ url: '/nursing/checkIn/detail/' + id, method: 'get' })
}

export function revealCheckIn(id) {
  return request({ url: '/nursing/checkIn/detail/' + id + '/sensitive', method: 'get' })
}

export function getOccupiedBed(bedId) {
  return request({ url: '/nursing/checkIn/bed/' + bedId, method: 'get' })
}

export function getStayTimeline(id) {
  return request({ url: '/nursing/checkIn/' + id + '/timeline', method: 'get' })
}

export function reviewCheckout(id) {
  return request({ url: '/nursing/checkIn/' + id + '/review', method: 'get' })
}

export function changeStay(id, action, data) {
  return request({ url: '/nursing/checkIn/' + id + '/' + action, method: 'post', data, headers: { repeatSubmit: false } })
}
