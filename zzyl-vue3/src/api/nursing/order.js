import request from '@/utils/request'

export const careOrders = params => request({ url: '/nursing/order/list', method: 'get', params })

// 完成记录不进入请求拦截器的浏览器缓存。前端锁住按钮，后端按订单状态防重。
export const completeOrder = (id, note) => request({
  url: '/nursing/order/' + id + '/complete', method: 'put', data: { note }, headers: { repeatSubmit: false }
})

export const cancelOrder = id => request({ url: '/nursing/order/' + id + '/cancel', method: 'put' })
