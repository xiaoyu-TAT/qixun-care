import request from '@/utils/request'

const path = '/nursing/care'

export function listCareTasks(params) {
  return request({ url: path + '/list', method: 'get', params })
}

export function generateToday() {
  return request({ url: path + '/generate', method: 'post' })
}

export function automaticSchedule() {
  return request({ url: path + '/schedule', method: 'get' })
}

export function getCareRotation() {
  return request({ url: path + '/rotation', method: 'get' })
}

export function saveCareRotation(data) {
  return request({ url: path + '/rotation', method: 'put', data })
}

export function careNurses(id) {
  return request({ url: path + '/' + id + '/nurses', method: 'get' })
}

export function careHistory(id) {
  return request({ url: path + '/' + id + '/history', method: 'get' })
}

export function updateCareTask(id, action, data) {
  // 执行备注不写入请求层的会话缓存。重复写入由提交状态及服务端任务版本控制。
  return request({
    url: path + '/' + id + '/' + action,
    method: 'put',
    headers: action === 'execute' ? { repeatSubmit: false } : {},
    data
  })
}
