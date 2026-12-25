export class AssistantError extends Error {}

function fail(code, msg) {
  if (code === 401) throw new AssistantError('登录已过期，请重新登录。')
  if (code === 403) throw new AssistantError('你没有使用护理助手的权限，请联系管理员授权。')
  throw new AssistantError(msg || '护理助手暂时不可用，请稍后重试。')
}

function parseEvent(block) {
  const data = block.split(/\r?\n/)
    .filter(line => line.startsWith('data:'))
    .map(line => line.slice(5).trimStart())
    .join('\n')
  if (!data) return
  const event = JSON.parse(data)
  if (event.event === 'error') fail(event.code, event.msg)
  return event
}

export async function readAssistantStream(response, onEvent) {
  const type = response.headers.get('content-type') || ''
  if (!response.ok || !type.includes('text/event-stream') || !response.body) {
    const body = type.includes('application/json') ? await response.json() : {}
    fail(body.code || response.status, body.code ? body.msg : undefined)
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''
  try {
    while (true) {
      const { done, value } = await reader.read()
      // 网络分片可能截断一个汉字或一个事件，保留尚未完成的部分。
      buffer += decoder.decode(value, { stream: !done })
      const blocks = buffer.split(/\r?\n\r?\n/)
      buffer = done ? '' : blocks.pop()
      for (const block of blocks) {
        const event = parseEvent(block)
        if (!event) continue
        onEvent(event)
        if (event.event === 'end') return
      }
      if (done) throw new AssistantError('回复中断，请重新提问。')
    }
  } finally {
    await reader.cancel().catch(() => {})
  }
}
