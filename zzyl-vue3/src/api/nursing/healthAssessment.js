import request from '@/utils/request'

const url = '/nursing/healthAssessment'

export function listAssessments(params) {
  return request({ url: url + '/list', method: 'get', params })
}

export function getAssessment(id) {
  return request({ url: url + '/' + id, method: 'get' })
}

// 两次提交都由页面防重，避免通用拦截器把证件号和报告引用写入 sessionStorage。
export function uploadReport(file, idCardNo) {
  const data = new FormData()
  data.append('file', file, 'report.pdf')
  data.append('idCardNo', idCardNo)
  return request({
    url: url + '/upload', method: 'post', data, timeout: 120000,
    headers: { 'Content-Type': 'multipart/form-data', repeatSubmit: false }
  })
}

export function createAssessment(data) {
  return request({ url, method: 'post', data, timeout: 120000, headers: { repeatSubmit: false } })
}
