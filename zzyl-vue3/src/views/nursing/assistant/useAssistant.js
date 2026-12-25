import { computed, reactive, ref } from 'vue'
import { AssistantError } from '../../../api/nursing/assistantStream.js'

export function useAssistant(api) {
  const history = ref([])
  const historyLoading = ref(false)
  const historyFailed = ref(false)
  const moreHistory = ref(false)
  const deleting = ref('')
  const activeId = ref('')
  const messages = ref([])
  const loading = ref(false)
  const loadFailed = ref(false)
  const moreMessages = ref(false)
  const draft = ref('')
  const sending = ref(false)
  const busy = computed(() => loading.value || (loadFailed.value && !messages.value.length)
    || (!!deleting.value && deleting.value === activeId.value))
  let page = 0
  let stream

  async function loadHistory() {
    if (historyLoading.value) return
    historyLoading.value = true
    historyFailed.value = false
    try {
      const { data } = await api.listConversations(history.value.at(-1)?.id)
      const ids = new Set(history.value.map(item => item.id))
      history.value.push(...data.items.filter(item => !ids.has(item.id)))
      moreHistory.value = data.hasMore && data.items.length > 0
    } catch {
      historyFailed.value = true
    } finally {
      historyLoading.value = false
    }
  }

  async function loadMessages() {
    if (!activeId.value || loading.value || sending.value) return
    const current = ++page
    loading.value = true
    loadFailed.value = false
    try {
      const { data } = await api.listMessages(activeId.value, messages.value[0]?.id)
      if (current !== page) return
      messages.value.unshift(...data.items)
      moreMessages.value = data.hasMore && data.items.length > 0
      return true
    } catch {
      if (current === page) loadFailed.value = true
    } finally {
      if (current === page) loading.value = false
    }
  }

  function openConversation(id = '') {
    stop()
    page++
    activeId.value = id
    draft.value = ''
    messages.value = []
    loading.value = loadFailed.value = moreMessages.value = false
    if (id) return loadMessages()
  }

  async function remove(id) {
    if (deleting.value) return
    deleting.value = id
    if (id === activeId.value) stop()
    try {
      await api.removeConversation(id)
      history.value = history.value.filter(item => item.id !== id)
      if (id === activeId.value) openConversation()
      return true
    } catch {
      // 普通请求错误由统一拦截器提示，失败时保留原会话。
      return false
    } finally {
      deleting.value = ''
    }
  }

  function stop() {
    if (!sending.value) return
    stream.abort()
    messages.value.at(-1).stopped = true
    sending.value = false
  }

  async function send(question = draft.value) {
    const query = question.trim()
    if (!query || sending.value || busy.value) return
    const payload = { query }
    if (activeId.value) payload.conversationId = activeId.value
    const item = reactive({ query, answer: '', sources: [] })
    messages.value.push(item)
    if (query === draft.value.trim()) draft.value = ''
    sending.value = true
    stream = new AbortController()
    const { signal } = stream
    try {
      await api.chat(payload, signal, event => {
        if (signal.aborted) return
        if (!activeId.value && event.conversationId) {
          activeId.value = event.conversationId
          if (!history.value.some(record => record.id === activeId.value)) {
            history.value.unshift({ id: activeId.value, name: query })
          }
        }
        if (event.messageId) item.id = event.messageId
        if (event.event === 'delta') item.answer += event.answer || ''
        if (event.sources) item.sources = event.sources
      })
      if (!signal.aborted && !item.answer.trim()) throw new AssistantError('未能生成回复，请重新提问。')
    } catch (error) {
      if (signal.aborted) return
      item.error = error instanceof AssistantError ? error.message : '回复中断，请稍后重新提问。'
      if (!draft.value) draft.value = query
    } finally {
      if (!signal.aborted) sending.value = false
    }
  }

  return {
    history, historyLoading, historyFailed, moreHistory, loadHistory, deleting, remove,
    activeId, messages, loading, loadFailed, moreMessages, loadMessages, openConversation,
    draft, busy, sending, stop, send
  }
}
