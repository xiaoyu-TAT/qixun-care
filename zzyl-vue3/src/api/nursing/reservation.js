import request from '@/utils/request'

const base = '/nursing/reservation'

export const visitSlots = date => request({ url: base + '/slots', method: 'get', params: { date } })
export const saveVisitSlot = data => request({ url: base + '/slots', method: 'put', data })
export const reservations = params => request({ url: base + '/list', method: 'get', params })
export const confirmVisit = id => request({ url: base + '/' + id + '/complete', method: 'put' })
