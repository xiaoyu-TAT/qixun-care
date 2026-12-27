import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElNotification } from 'element-plus'
import { alertTicket, pendingAlerts, receiveAlerts } from '@/api/nursing/alert'
import { createReceipts } from './alertReceipts'
import { checkPermi } from '@/utils/permission'
import { getToken } from '@/utils/auth'

export const alertsConnected = ref(false)
export const voiceEnabled = ref(localStorage.getItem('zzyl:alert-voice') === '1')

export function useAlertSocket() {
  const router = useRouter()
  let active = false
  let socket
  let heartbeat
  let retry
  let delay = 2000
  const receive = createReceipts({
    pending: pendingAlerts,
    acknowledge: receiveAlerts,
    active: () => active && alertsConnected.value && !!getToken() && checkPermi(['nursing:alertData:list']),
    display
  })

  function reconnect() {
    clearTimeout(retry)
    if (!active || !getToken()) return
    retry = setTimeout(connect, delay)
    delay = Math.min(delay * 2, 60000)
  }

  function dispatch(event) {
    if (event.data === 'pong') return
    const notice = JSON.parse(event.data)
    if (notice.isAllConsumer) {
      window.dispatchEvent(new Event('zzyl:smart-change'))
      return
    }
    window.dispatchEvent(new Event('zzyl:alert-change'))
    if ([1, 4, 5, 6, 7].includes(notice.notifyType)) receive()
  }

  function display(notices) {
    const notice = notices[0]
    const overdue = notices.filter(item => [4, 5].includes(item.notifyType)).length
    const includesDuty = notices.some(item => item.notifyType >= 5)
    let title = notice.type === 0 ? '收到老人异常报警' : '收到设备异常报警'
    if (notice.notifyType === 4) title = '报警超时未接单'
    if (notice.notifyType === 5) title = '报警处理超时，请跟进'
    if (notice.notifyType === 6) title = '有报警等待你确认接班'
    if (notice.notifyType === 7) title = '有报警已转派给你'
    if (notices.length > 1) title = '收到 ' + notices.length + ' 条报警提醒' + (overdue ? '，含 ' + overdue + ' 条超时' : '')
    const alert = ElNotification({
      title, type: 'warning', message: notices.length > 1 ? '点击查看报警记录' : '点击查看并处理这条报警', duration: 12000,
      onClick() {
        alert.close()
        router.push({ path: '/iot/alertData', query: notices.length > 1 ? { pending: includesDuty ? 'all' : '1' } : { id: notice.alertId } })
      }
    })
    if (voiceEnabled.value && 'speechSynthesis' in window && !window.speechSynthesis.speaking) {
      const speech = new SpeechSynthesisUtterance(title + '，请及时查看。')
      speech.lang = 'zh-CN'
      window.speechSynthesis.speak(speech)
    }
  }

  async function connect() {
    if (!active || !getToken()) return
    try {
      const { data } = await alertTicket()
      if (!active) return
      const url = new URL(import.meta.env.VITE_APP_BASE_API + '/ws/alerts', window.location.origin)
      url.protocol = url.protocol === 'https:' ? 'wss:' : 'ws:'
      socket = new WebSocket(url, ['zzyl.alerts', data.ticket])
      socket.onopen = () => {
        alertsConnected.value = true
        delay = 2000
        window.dispatchEvent(new Event('zzyl:alert-change'))
        window.dispatchEvent(new Event('zzyl:smart-change'))
        receive()
        heartbeat = setInterval(() => {
          if (socket.readyState === WebSocket.OPEN) socket.send('ping')
        }, 25000)
      }
      socket.onmessage = dispatch
      socket.onclose = () => {
        clearInterval(heartbeat)
        alertsConnected.value = false
        reconnect()
      }
    } catch {
      reconnect()
    }
  }

  onMounted(() => {
    active = checkPermi(['nursing:alertData:list', 'elder:floor:smart'])
    if (active) connect()
  })
  onBeforeUnmount(() => {
    active = false
    alertsConnected.value = false
    clearTimeout(retry)
    clearInterval(heartbeat)
    if (socket) {
      socket.onclose = null
      socket.onmessage = null
      socket.onopen = null
      socket.close()
    }
  })
}
