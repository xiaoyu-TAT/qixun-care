import request from '@/utils/request'

const rules = '/alert-rule'
const alerts = '/alert-data'

export const listRules = params => request({ url: rules + '/get-page', params })
export const getRule = id => request({ url: rules + '/read/' + id })
export const addRule = data => request({ url: rules + '/create', method: 'post', data })
export const editRule = (id, data) => request({ url: rules + '/update/' + id, method: 'put', data })
export const setRuleStatus = (id, status) => request({ url: rules + '/status/' + id, method: 'put', params: { status } })
export const removeRule = id => request({ url: rules + '/delete/' + id, method: 'delete' })
export const ruleDevices = productKey => request({ url: rules + '/devices', params: { productKey } })
export const recipients = () => request({ url: rules + '/receivers' })
export const assignNurses = (id, nurseIds) => request({ url: rules + '/receivers/' + id, method: 'put', data: { nurseIds } })

export const listAlerts = params => request({ url: alerts + '/pageQuery', params })
export const alertResponse = days => request({ url: alerts + '/response', params: { days } })
export const pendingAlerts = () => request({ url: alerts + '/notices' })
export const failedNotices = () => request({ url: alerts + '/notices/failed' })
export const retryNotice = id => request({ url: alerts + '/notices/' + id + '/retry', method: 'put' })
export const receiveAlerts = ids => request({
  url: alerts + '/notices/ack', method: 'put', data: { ids }, headers: { repeatSubmit: false }
})
export const claimAlert = id => request({
  url: alerts + '/claim/' + id, method: 'put', headers: { repeatSubmit: false }
})
export const resolveAlert = (id, processingResult) => request({
  url: alerts + '/handleAlertData/' + id, method: 'put', data: { processingResult }, headers: { repeatSubmit: false }
})
export const alertTicket = () => request({ url: alerts + '/ticket', method: 'post', headers: { repeatSubmit: false } })

export const alertDuty = id => request({ url: alerts + '/duty/' + id })
export const updateDuty = (id, action, data) => request({
  url: alerts + '/duty/' + id + '/' + action, method: 'put', data, headers: { repeatSubmit: false }
})
