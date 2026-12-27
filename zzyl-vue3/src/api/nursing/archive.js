import request from '@/utils/request'

const path = '/nursing/archive'

export function search(elderName, params) {
  return request({
    url: path + '/search', method: 'post', params,
    data: { elderName }, headers: { repeatSubmit: false }
  })
}

export function load(checkInId, section, params) {
  return request({ url: path + '/' + checkInId + '/' + section, method: 'get', params })
}
