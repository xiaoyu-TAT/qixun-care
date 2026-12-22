import request from '@/utils/request'

export function getDashboard() {
  return request({ url: '/nursing/dashboard', method: 'get' })
}
