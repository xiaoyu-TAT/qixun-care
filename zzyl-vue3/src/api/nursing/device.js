import request from '@/utils/request'

const url = '/nursing/device'

export const listDevices = params => request({ url: url + '/list', params })
export const syncProducts = () => request({ url: url + '/syncProductList', method: 'post', timeout: 30000 })
export const listProducts = () => request({ url: url + '/allProduct' })
export const getProduct = key => request({ url: url + '/queryProduct/' + key })
export const listBindings = type => request({ url: url + '/bindings', params: { type } })
export const registerDevice = data => request({ url: url + '/register', method: 'post', data })
export const updateDevice = data => request({ url, method: 'put', data })
export const removeDevice = id => request({ url: url + '/' + id, method: 'delete' })
export const getDevice = id => request({ url: url + '/' + id })
export const getProperties = id => request({ url: url + '/queryServiceProperties/' + id })
export const getCommands = (id, hours) => request({ url: url + '/commands/' + id, params: { hours } })
export const openDoor = id => request({ url: url + '/open/' + id, method: 'post' })
