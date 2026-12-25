import { h } from 'vue'
import { marked } from 'marked'

function row(cells, tag) {
  return h('tr', cells.map(cell => h(tag, cell.tokens.map(renderToken))))
}

// 只创建固定的显示元素，原始 HTML、链接和图片不会成为可执行标记或触发外部请求。
function renderToken(token) {
  switch (token.type) {
    case 'space': return null
    case 'br': return h('br')
    case 'hr': return h('hr')
    case 'code': return h('pre', [h('code', token.text)])
    case 'codespan': return h('code', token.text)
    case 'heading': return h('h' + Math.min(token.depth + 2, 6), token.tokens.map(renderToken))
    case 'paragraph': return h('p', token.tokens.map(renderToken))
    case 'strong':
    case 'em':
    case 'del':
    case 'blockquote': return h(token.type, token.tokens.map(renderToken))
    case 'list':
      return h(token.ordered ? 'ol' : 'ul', token.ordered ? { start: token.start } : {},
        token.items.map(item => h('li', item.tokens.map(renderToken))))
    case 'table':
      return h('div', { class: 'table-wrap' }, [
        h('table', [
          h('thead', [row(token.header, 'th')]),
          h('tbody', token.rows.map(cells => row(cells, 'td')))
        ])
      ])
    default: return token.tokens ? token.tokens.map(renderToken) : token.text || token.raw
  }
}

export default function AnswerContent({ text }) {
  return h('div', { class: 'answer' }, marked.lexer(text, { gfm: true, breaks: true }).map(renderToken))
}
