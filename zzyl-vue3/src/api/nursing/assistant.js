import request from '@/utils/request'
import { getToken } from '@/utils/auth'
import { readAssistantStream } from './assistantStream'

const base = '/nursing/assistant'

export function lookup(action, data) {
  return request({ url: base + '/lookup/' + action, method: 'post', data, headers: { repeatSubmit: false } })
}

export function listConversations(lastId) {
  return request({ url: base + '/conversations', method: 'get', params: { lastId, limit: 20 } })
}

export function listMessages(conversationId, firstId) {
  return request({ url: base + '/messages', method: 'get', params: { conversationId, firstId, limit: 20 } })
}

export function removeConversation(id) {
  return request({ url: base + '/conversations/' + encodeURIComponent(id), method: 'delete' })
}

// 浏览器端 Axios 会等待整个响应结束，流式请求使用相同的代理前缀和管理端登录凭据。
export async function chat(payload, signal, onEvent) {
  const response = await fetch(import.meta.env.VITE_APP_BASE_API + base + '/chat', {
    method: 'POST',
    headers: {
      Authorization: 'Bearer ' + getToken(),
      'Content-Type': 'application/json',
      Accept: 'text/event-stream, application/json'
    },
    body: JSON.stringify(payload),
    signal
  })
  await readAssistantStream(response, onEvent)
}
