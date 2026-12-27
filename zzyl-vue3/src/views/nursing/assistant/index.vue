<template>
  <main v-if="allowed" class="assistant app-container" @keydown.esc="showHistory = false">
    <div class="workspace" :class="{ expanded: showHistory }">
      <button v-if="showHistory" class="mobile mask" aria-label="收起历史对话" @click="showHistory = false" />
      <nav class="history" aria-label="历史对话">
        <div class="history-tools">
          <el-button type="primary" icon="Plus" @click="select()">新建对话</el-button>
          <el-button class="mobile" text icon="Close" aria-label="收起历史对话" @click="showHistory = false" />
        </div>
        <h2>历史对话</h2>
        <div class="history-list">
          <div v-for="item in history" :key="item.id" class="record" :class="{ selected: item.id === activeId }">
            <button class="record-name" :title="item.name" :aria-current="item.id === activeId" @click="select(item.id)">
              <el-icon><ChatLineRound /></el-icon><span>{{ item.name || '未命名对话' }}</span>
            </button>
            <button class="delete" title="删除对话" :aria-label="'删除对话 ' + item.name" :disabled="!!deleting" @click="confirmRemove(item)">
              <el-icon><Delete /></el-icon>
            </button>
          </div>
          <div v-if="historyLoading || moreHistory || historyFailed" class="more">
            <el-button link type="primary" :loading="historyLoading" @click="loadHistory">
              {{ historyFailed ? '重新加载' : '加载更多对话' }}
            </el-button>
          </div>
          <p v-else-if="!history.length" class="hint">暂无历史对话</p>
        </div>
      </nav>

      <section class="chat" aria-label="栖巡护理助手">
        <header class="topic">
          <el-button class="mobile" text icon="Fold" aria-label="查看历史对话" @click="showHistory = true" />
          <span>{{ title }}</span>
          <el-button v-if="tools.length" link type="primary" icon="Search" @click="showLookup = true">院内只读查询</el-button>
          <el-button class="mobile" text icon="Plus" aria-label="新建对话" @click="select()" />
        </header>
        <div ref="thread" class="thread" @scroll.passive="trackPosition">
          <div v-if="loadFailed && !messages.length" class="placeholder">
            <span>对话加载失败</span>
            <el-button link type="primary" icon="Refresh" @click="select(activeId)">重新加载</el-button>
          </div>
          <div v-else-if="loading && !messages.length" class="placeholder" role="status">正在加载对话…</div>
          <div v-else-if="!messages.length" class="welcome content">
            <img :src="logo" width="60" height="60" alt="" />
            <h1>你好，我是栖巡护理助手</h1>
            <p>{{ capabilities }}</p>
            <div class="suggestions">
              <button v-for="suggestion in suggestions" :key="suggestion.title" @click="ask(suggestion.query)">
                <span class="category">
                  <el-icon><component :is="suggestion.icon" /></el-icon>
                  {{ suggestion.title }}
                  <el-icon class="arrow"><Right /></el-icon>
                </span>
                {{ suggestion.query }}
              </button>
            </div>
          </div>
          <div v-else class="content messages" :aria-busy="sending">
            <div v-if="moreMessages" class="more">
              <el-button link type="primary" :disabled="sending" :loading="loading" @click="older">
                {{ loadFailed ? '重新加载' : '查看更早的消息' }}
              </el-button>
            </div>
            <article v-for="(item, i) in messages" :key="item.id || i">
              <div class="query">{{ item.query }}</div>
              <div class="author"><img :src="logo" width="26" height="26" alt="" />栖巡护理助手</div>
              <div class="reply">
                <AnswerContent v-if="item.answer" :text="item.answer" />
                <div v-if="sending && i === messages.length - 1" class="status" role="status">
                  <el-icon class="is-loading"><Loading /></el-icon>{{ item.answer ? '正在生成…' : '正在查找资料…' }}
                </div>
                <div v-else-if="item.stopped" class="status">已停止生成</div>
                <div v-else-if="item.error" class="status error" role="alert">{{ item.error }}
                  <el-button v-if="tools.length" link type="primary" @click="showLookup = true">改用院内查询</el-button>
                </div>
                <div v-if="item.sources?.length" class="sources">
                  <span>参考资料</span>
                  <span v-for="name in item.sources" :key="name"><el-icon><Document /></el-icon>{{ name }}</span>
                </div>
                <el-button v-if="!sending && i === messages.length - 1" link icon="Refresh" :disabled="busy" @click="ask(item.query)">
                  重新提问
                </el-button>
              </div>
            </article>
          </div>
        </div>

        <footer class="content footer">
          <el-button v-if="!following && messages.length" class="latest" round icon="ArrowDown" @click="toBottom">回到最新消息</el-button>
          <div class="composer">
            <el-input
              ref="editor" v-model="draft" type="textarea" :autosize="{ minRows: 2, maxRows: 5 }"
              :maxlength="1000" resize="none" aria-label="输入护理问题" placeholder="输入护理问题，请先将个人信息脱敏"
              @keydown.enter="onEnter"
            />
            <div class="send-row">
              <span class="shortcut">Enter 发送，Shift + Enter 换行</span>
              <span class="counter">{{ draft.length }} / 1000</span>
              <el-button v-if="sending" icon="VideoPause" @click="stop">停止生成</el-button>
              <el-button v-else v-hasPermi="['nursing:assistant:chat']" type="primary" icon="Promotion"
                :disabled="busy || !draft.trim()" @click="ask()">发送</el-button>
            </div>
          </div>
          <div class="hint">AI 回复仅供参考，请以院内制度和医护人员意见为准。</div>
        </footer>
      </section>
    </div>
    <AssistantLookup v-if="tools.length && showLookup" v-model="showLookup" :tools="tools" />
  </main>
  <el-empty v-else description="你没有使用护理助手的权限，请联系管理员授权。" />
</template>

<script setup name="Assistant">
import { computed, nextTick, onBeforeUnmount, onDeactivated, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { checkPermi } from '@/utils/permission'
import * as api from '@/api/nursing/assistant'
import logo from '@/assets/logo/qixun.svg'
import AnswerContent from './AnswerContent'
import { useAssistant } from './useAssistant'
import AssistantLookup from './AssistantLookup.vue'
import { availableTools } from './useLookup'

const tools = computed(() => availableTools(permission => checkPermi([permission])))
const showLookup = ref(false)

const canQuery = action => checkPermi([`nursing:assistant:${action}`])
const capabilities = computed(() => {
  const topics = ['护理规范']
  if (canQuery('reservation')) topics.push('探访预约')
  if (canQuery('basic')) topics.push('在住老人档案')
  if (canQuery('health')) topics.push('最近一次健康评估')
  if (tools.value.some(t => t.key === 'tasks')) topics.push('今日护理任务')
  if (tools.value.some(t => t.key === 'alerts')) topics.push('未完成报警')
  if (tools.value.some(t => t.key === 'contracts')) topics.push('即将到期合同')
  return '可以帮你查询' + topics.join('、') + '。'
})
const suggestions = computed(() => [
  { title: '交接班', icon: 'DocumentChecked', query: '护理员交接班时要交接哪些内容？' },
  { title: '日常监测', icon: 'FirstAidKit', query: '给老人测量血压时要注意什么？' },
  canQuery('reservation')
    ? { title: '探访预约', icon: 'Calendar', query: '今天有哪些待探访预约？请按时间列出。' }
    : { title: '职业规范', icon: 'Reading', query: '护理人员应遵守哪些职业道德要求？' }
])
const {
  history, historyLoading, historyFailed, moreHistory, loadHistory, deleting, remove,
  activeId, messages, loading, loadFailed, moreMessages, loadMessages, openConversation,
  draft, busy, sending, stop, send
} = useAssistant(api)
const allowed = computed(() => checkPermi(['nursing:assistant:chat']))
const title = computed(() => history.value.find(item => item.id === activeId.value)?.name || '新对话')
const showHistory = ref(false)
const thread = ref()
const editor = ref()
const following = ref(true)

function trackPosition({ currentTarget: el }) {
  following.value = el.scrollHeight - el.scrollTop - el.clientHeight < 64
}

function toBottom() {
  following.value = true
  if (thread.value) thread.value.scrollTop = thread.value.scrollHeight
}

async function select(id) {
  showLookup.value = false
  showHistory.value = false
  if (id && id === activeId.value && !loadFailed.value) return
  await openConversation(id)
  await nextTick()
  if ((id || '') !== activeId.value) return
  toBottom()
  if (!id) editor.value?.focus()
}

async function older() {
  const el = thread.value
  const before = el.scrollHeight
  if (await loadMessages()) {
    await nextTick()
    el.scrollTop += el.scrollHeight - before
  }
}

async function confirmRemove(item) {
  try {
    await ElMessageBox.confirm('删除后将无法恢复这段对话及其全部消息。', '删除对话', {
      type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消', confirmButtonClass: 'el-button--danger'
    })
  } catch {
    return
  }
  if (await remove(item.id)) ElMessage.success('对话已删除')
}

function ask(question) {
  if (!allowed.value || busy.value || sending.value) return
  following.value = true
  send(question)
}

function onEnter(event) {
  if (event.isComposing || event.keyCode === 229 || event.shiftKey) return
  event.preventDefault()
  if (!event.repeat) ask()
}

watch([sending, () => messages.value.at(-1)?.answer], () => {
  if (following.value) toBottom()
}, { flush: 'post' })
if (allowed.value) loadHistory()
onDeactivated(() => {
  showLookup.value = false
  stop()
  showHistory.value = false
})
onBeforeUnmount(stop)
</script>

<style scoped>
.assistant {
  --header-height: 50px;
  --ink: #153f3c;
  --muted: #617673;
  --accent: #08756b;
  --wash: #f4f8f7;
  --tint: #e4f4ef;
  --line: #dce8e4;
  height: calc(100vh - var(--header-height));
  height: calc(100dvh - var(--header-height));
  min-height: 420px;
  background: var(--wash);
  color: var(--ink);
  font-size: 14px;
}
.hasTagsView .assistant { --header-height: 84px; }
html.dark .assistant {
  --ink: var(--el-text-color-primary);
  --muted: var(--el-text-color-secondary);
  --accent: #86dbc3;
  --wash: var(--el-fill-color-extra-light);
  --tint: #1d433d;
  --line: var(--el-border-color);
}
.workspace, .history, .chat, .history-tools, .record, .record-name, .topic, .author, .category,
.status, .sources, .sources span, .send-row, .thread, .placeholder { display: flex; }
.history-tools, .record, .record-name, .topic, .author, .category, .status, .sources, .sources span,
.send-row, .placeholder { align-items: center; gap: 8px; }
.workspace { height: 100%; position: relative; overflow: hidden; background: var(--el-bg-color); border: 1px solid var(--line); border-radius: 14px; }
.history, .chat, .thread { flex-direction: column; min-width: 0; min-height: 0; }
.history { width: clamp(210px, 21%, 280px); padding: 20px 12px; border-right: 1px solid var(--line); background: var(--wash); }
.history-tools { margin: 0 5px; }
.history-tools .el-button:first-child { flex: 1; height: 38px; border-radius: 8px; }
.history h2 { font-size: 13px; font-weight: 500; margin: 25px 10px 12px; color: var(--muted); }
.history-list, .thread { overflow-y: auto; overscroll-behavior: contain; overflow-anchor: none; }
button:not(.el-button) { font: inherit; border: 0; background: none; color: inherit; padding: 0; cursor: pointer; }
.record { gap: 0; margin-bottom: 4px; border-radius: 8px; }
.record:hover, .record:focus-within { background: var(--el-bg-color); }
.record.selected { color: var(--accent); background: var(--tint); }
.record .record-name { padding: 12px 2px 12px 10px; flex: 1; min-width: 0; }
.record-name span, .topic span { white-space: nowrap; text-overflow: ellipsis; overflow: hidden; }
.record .delete { display: grid; place-items: center; width: 32px; height: 36px; color: var(--muted); }
.record .delete:hover { color: var(--el-color-danger); }
@media (hover: hover) {
  .record:not(:hover):not(:focus-within) .delete { opacity: 0; }
}
.more, .hint { text-align: center; margin-top: 12px; }
.hint, .send-row { font-size: 12px; color: var(--muted); line-height: 1.5; }
.chat { flex: 1; position: relative; }
.topic { min-height: 56px; justify-content: center; font-size: 15px; font-weight: 600; padding: 0 24px; border-bottom: 1px solid var(--line); }
.topic span { min-width: 0; }
.topic .el-button { margin-left: 0; }
.thread { flex: 1; padding: 0 24px; }
.content { width: min(100%, 800px); margin-inline: auto; }
.placeholder, .welcome { margin: auto; text-align: center; color: var(--muted); }
.welcome { padding: 26px 0; }
.welcome h1 { font-size: clamp(22px, 2vw, 29px); line-height: 1.4; margin: 16px 0 6px; font-weight: 600; color: var(--ink); }
.welcome p { margin: 0 0 34px; line-height: 1.7; }
.suggestions { display: grid; grid-template-columns: repeat(3, 1fr); gap: 14px; }
.suggestions button { text-align: left; line-height: 1.7; color: var(--el-text-color-regular); padding: 16px; border: 1px solid var(--line); border-radius: 12px; }
.suggestions button:hover, .suggestions button:focus-visible { border-color: var(--accent); background: var(--wash); }
.category { margin-bottom: 11px; font-weight: 600; color: var(--ink); }
.category .el-icon:first-child { width: 30px; height: 30px; border-radius: 8px; color: var(--accent); background: var(--tint); font-size: 17px; }
.suggestions button:nth-child(2) .el-icon:first-child { background: #fff2dd; color: #a16117; }
.suggestions button:nth-child(3) .el-icon:first-child { background: #e7f1fd; color: #416d9e; }
.arrow { margin-left: auto; color: var(--muted); }
.messages { padding: 6px 0 24px; overflow-wrap: anywhere; }
.query { width: fit-content; max-width: 82%; padding: 11px 16px; margin: 22px 0 22px auto; border-radius: 14px 14px 3px 14px; background: var(--tint); white-space: pre-wrap; line-height: 1.75; }
.author { font-weight: 600; }
.reply { padding: 6px 0 0 34px; color: var(--el-text-color-primary); }
.reply .el-button, .status, .sources { color: var(--muted); font-size: 13px; margin-top: 10px; }
.reply .el-button:hover { color: var(--accent); }
.status.error { color: var(--el-color-danger); }
.sources { flex-wrap: wrap; }
.sources span + span { gap: 4px; background: var(--wash); color: var(--accent); padding: 5px 9px; border-radius: 5px; }
.answer { font-size: 15px; line-height: 1.85; }
.answer :deep(p) { margin: 6px 0; }
.answer :deep(:is(h3,h4,h5,h6)) { margin: 1em 0 .4em; font-size: 16px; font-weight: 600; line-height: 1.6; }
.answer :deep(:is(ul,ol)) { margin: 6px 0; padding-left: 1.5em; }
.answer :deep(blockquote) { margin: 10px 0; border-left: 3px solid var(--line); padding-left: 12px; color: var(--muted); }
.answer :deep(code) { padding: 2px 4px; background: var(--wash); }
.answer :deep(.table-wrap), .answer :deep(pre) { overflow-x: auto; margin: 10px 0; }
.answer :deep(table) { width: 100%; border-collapse: collapse; font-size: 14px; }
.answer :deep(:is(th,td)) { min-width: 6em; padding: 7px 10px; border: 1px solid var(--line); text-align: left; }
.answer :deep(th) { background: var(--wash); }
.footer { position: relative; width: min(calc(100% - 48px), 800px); padding: 10px 0 16px; }
.latest { position: absolute; bottom: 100%; left: 50%; transform: translateX(-50%); box-shadow: var(--el-box-shadow-lighter); }
.composer { padding: 14px; border: 1px solid var(--line); border-radius: 14px; box-shadow: 0 3px 16px #103f3d0a; }
.composer:focus-within { border-color: var(--accent); }
.composer :deep(.el-textarea__inner) { padding: 0; box-shadow: none; font-size: 15px; line-height: 1.65; }
.send-row { margin-top: 8px; }
.counter { margin-left: auto; }
.mobile { display: none; }
@media (max-width: 820px) {
  .assistant { padding: 8px; }
  .mobile { display: inline-flex; }
  .history { display: none; position: absolute; inset: 0 auto 0 0; width: min(86%, 300px); z-index: 3; }
  .expanded .history { display: flex; }
  .expanded .mask { position: absolute; inset: 0; z-index: 2; background: #102e2d55; }
  .topic { justify-content: space-between; min-height: 48px; padding: 0 4px; }
  .thread { padding: 0 14px; }
  .footer { width: calc(100% - 28px); padding-bottom: 8px; }
  .hint { margin-top: 7px; }
}
@media (max-width: 620px) {
  .shortcut { display: none; }
  .welcome { padding: 18px 0; }
  .welcome img { width: 44px; height: 44px; }
  .welcome h1 { font-size: 20px; margin-top: 10px; }
  .welcome p { margin-bottom: 18px; }
  .suggestions { grid-template-columns: 1fr; gap: 8px; }
  .suggestions button { padding: 10px 12px; }
  .category { margin-bottom: 4px; }
  .category .el-icon:first-child { width: 23px; height: 23px; font-size: 15px; }
  .reply { padding-left: 0; }
  .composer { padding: 10px; }
}
</style>
