import request from '@/utils/request'

const path = '/nursing/care'

export function listCareTasks(params) {
  return request({ url: path + '/list', method: 'get', params })
}

export function generateToday() {
  return request({ url: path + '/generate', method: 'post' })
}
