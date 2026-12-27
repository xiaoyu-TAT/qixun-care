import request from '@/utils/request'

export const careOrders = params => request({ url: '/nursing/order/list', method: 'get', params })

export const startOrder = id => request({ url: '/nursing/order/' + id + '/start', method: 'put' })

// 完成记录和中止原因不进入请求拦截器的浏览器缓存。前端锁住按钮，后端按订单状态防重。
export const completeOrder = (id, note) => request({
  url: '/nursing/order/' + id + '/complete', method: 'put', data: { note }, headers: { repeatSubmit: false }
})

export const abortOrder = (id, reason) => request({
  url: '/nursing/order/' + id + '/abort', method: 'put', data: { reason }, headers: { repeatSubmit: false }
})

export const cancelOrder = id => request({ url: '/nursing/order/' + id + '/cancel', method: 'put' })
