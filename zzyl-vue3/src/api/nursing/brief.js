import request from '@/utils/request'

const url = '/nursing/insights/brief'

export function getBrief(params) {
  return request({ url, method: 'get', params })
}

export function composeBrief(params) {
  return request({
    url, method: 'post', timeout: 105000,
    data: new URLSearchParams(params).toString(),
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' }
  })
}
