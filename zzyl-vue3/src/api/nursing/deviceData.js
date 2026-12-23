import request from '@/utils/request'

export const listDeviceData = params => request({ url: '/nursing/data/list', params })
export const getSeries = params => request({ url: '/nursing/data/series', params })
