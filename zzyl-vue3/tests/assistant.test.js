import test from 'node:test'
import assert from 'node:assert/strict'
import { readAssistantStream } from '../src/api/nursing/assistantStream.js'
import { useAssistant } from '../src/views/nursing/assistant/useAssistant.js'
import AnswerContent from '../src/views/nursing/assistant/AnswerContent.js'

function stream(text) {
  const bytes = new TextEncoder().encode(text)
  const body = new ReadableStream({
    start(controller) {
      for (const byte of bytes) controller.enqueue(Uint8Array.of(byte))
      controller.close()
    }
  })
  return new Response(body, { headers: { 'Content-Type': 'text/event-stream;charset=UTF-8' } })
}

test('逐字节读取中文、注释、跨行事件和末尾来源', async () => {
  const received = []
  await readAssistantStream(stream(
    ': keepalive\r\n\r\ndata:{"event":"delta",\r\ndata: "answer":"护理"}\r\n\r\n' +
    'data: {"event":"end","messageId":"1","sources":["手册.pdf"]}\n\n'
  ), event => received.push(event))
  assert.deepEqual(received, [
    { event: 'delta', answer: '护理' },
    { event: 'end', messageId: '1', sources: ['手册.pdf'] }
  ])
})

test('会话过期、权限不足、业务错误与断流分别提示，非 JSON 响应不展示服务端内容', async () => {
  for (const [response, expected] of [
    [Response.json({ code: 401 }), /重新登录/],
    [new Response('', { status: 403 }), /没有.*权限/],
    [Response.json({ code: 500, msg: '请先配置护理助手。' }), /请先配置护理助手/],
    [stream('data: {"event":"error","msg":"请稍后重试。"}\n\n'), /请稍后重试/],
    [stream('data: {"event":"delta","answer":"片段"}\n\n'), /中断/],
    [new Response('<title>内部错误</title>', { status: 500 }), /暂时不可用/]
  ]) await assert.rejects(readAssistantStream(response, () => {}), expected)
})

test('切换会话后旧请求和迟到的回复都不能覆盖新消息', async () => {
  let finishFirst, emit, finishChat, signal
  const app = useAssistant({
    listMessages: id => id === 'a'
      ? new Promise(resolve => { finishFirst = resolve })
      : Promise.resolve({ data: { items: [{ id, query: '问题', answer: '回答' }], hasMore: false } }),
    chat: (_, cancel, onEvent) => new Promise(resolve => {
      signal = cancel
      emit = onEvent
      finishChat = resolve
    })
  })
  const slow = app.openConversation('a')
  await app.openConversation('b')
  finishFirst({ data: { items: [{ id: 'a' }] } })
  await slow
  assert.equal(app.messages.value[0].id, 'b')
  const reply = app.send('新的问题')
  emit({ event: 'delta', answer: '一' })
  assert.equal(app.messages.value[1].answer, '一')
  await app.openConversation('c')
  assert.equal(signal.aborted, true)
  emit({ event: 'delta', conversationId: 'b', answer: '二' })
  finishChat()
  await reply
  assert.equal(app.activeId.value, 'c')
  assert.deepEqual(app.messages.value.map(m => m.id), ['c'])
})

test('新会话从流获取编号，追问携带编号，停止后保留部分答案和草稿', async () => {
  const sent = []
  const app = useAssistant({
    chat: async (payload, signal, emit) => {
      sent.push(payload)
      emit({ event: 'delta', answer: '内容' })
      if (sent.length === 1) emit({ event: 'end', conversationId: 'a', messageId: 'm', sources: ['手册.pdf'] })
      else await new Promise(resolve => signal.addEventListener('abort', resolve))
    }
  })
  await app.send('交班')
  assert.deepEqual(app.messages.value[0].sources, ['手册.pdf'])
  assert.equal(app.history.value[0].id, 'a')
  const second = app.send('记录')
  app.draft.value = '未发送'
  await app.send('重复问题')
  app.stop()
  await second
  assert.deepEqual(sent, [{ query: '交班' }, { query: '记录', conversationId: 'a' }])
  assert.equal(app.sending.value, false)
  assert.equal(app.draft.value, '未发送')
  assert.equal(app.messages.value[1].answer, '内容')
  assert.equal(app.messages.value[1].stopped, true)
})

test('Markdown 保留表格和强调，HTML、链接和图片均不能生成活动节点', () => {
  const tags = []
  function visit(node) {
    if (Array.isArray(node)) return node.forEach(visit)
    if (!node?.type) return
    tags.push(node.type)
    assert.equal(node.props?.innerHTML, undefined)
    visit(node.children)
  }
  visit(AnswerContent({ text: '| **项目** | 要点 |\n| --- | --- |\n| 交班 | 记录 |\n\n<img src="x">\n\n![图](x) [链接](x)' }))
  for (const tag of ['table', 'th', 'td', 'strong']) assert.ok(tags.includes(tag))
  for (const tag of ['img', 'a']) assert.ok(!tags.includes(tag))
})

test('删除末尾会话后使用剩余游标继续分页，历史消息按先后顺序合并', async () => {
  const cursors = []
  const app = useAssistant({
    listConversations: async last => {
      cursors.push(last)
      const items = last ? [{ id: 'c' }] : [{ id: 'a' }, { id: 'b' }]
      return { data: { items, hasMore: !last } }
    },
    listMessages: async (conversationId, first) => {
      assert.equal(conversationId, 'b')
      const items = first === '2' ? [{ id: '1' }] : [{ id: '2' }, { id: '3' }]
      return { data: { items, hasMore: !first } }
    },
    removeConversation: async id => assert.equal(id, 'b')
  })
  await app.loadHistory()
  await app.openConversation('b')
  await app.loadMessages()
  assert.deepEqual(app.messages.value.map(item => item.id), ['1', '2', '3'])
  assert.equal(app.moreMessages.value, false)
  await app.remove('b')
  assert.equal(app.activeId.value, '')
  assert.equal(app.messages.value.length, 0)
  await app.loadHistory()
  assert.deepEqual(cursors, [undefined, 'a'])
  assert.deepEqual(app.history.value.map(item => item.id), ['a', 'c'])
  assert.equal(app.moreHistory.value, false)
})

test('失败后恢复提问内容，隐藏非业务错误，删除被拒时保留会话', async () => {
  const app = useAssistant({
    listConversations: async () => ({ data: { items: [{ id: 'a' }] } }),
    chat: async () => { throw new Error('内部连接异常') },
    removeConversation: async () => { throw new Error('拒绝') }
  })
  await app.loadHistory()
  app.draft.value = '护理要求'
  await app.send()
  assert.equal(app.draft.value, '护理要求')
  assert.equal(app.sending.value, false)
  assert.doesNotMatch(app.messages.value[0].error, /内部/)
  assert.equal(await app.remove('a'), false)
  assert.equal(app.history.value.length, 1)
  assert.equal(app.deleting.value, '')
})

test('新建对话在首段正文后停止，仍可在原会话继续提问', async () => {
  const ids = []
  const app = useAssistant({
    chat: async ({ conversationId }, signal, emit) => {
      ids.push(conversationId)
      emit({ event: 'delta', conversationId: 'same', answer: '首段' })
      if (!conversationId) await new Promise(resolve => signal.addEventListener('abort', resolve))
      else emit({ event: 'end', conversationId: 'same' })
    }
  })
  const first = app.send('问题')
  app.stop()
  await app.send('追问')
  await first
  assert.deepEqual(ids, [undefined, 'same'])
  assert.equal(app.history.value.length, 1)
  assert.equal(app.messages.value.length, 2)
})
