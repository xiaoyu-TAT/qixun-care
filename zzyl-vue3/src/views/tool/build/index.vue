<template>
  <div class="form-builder" :data-pane="pane">
    <header class="builder-header">
      <h1><img :src="logo" alt="" />栖巡表单构建</h1>
      <nav class="pane-tabs" aria-label="表单构建">
        <button v-for="tab in panes" :key="tab.key" type="button" :aria-pressed="pane === tab.key"
          @click="pane = tab.key">{{ tab.label }}</button>
      </nav>
      <div class="action-bar">
        <el-button icon="Tickets" type="primary" text @click="loadAdmission">入住模板</el-button>
        <el-button icon="Download" type="primary" text @click="download">导出 Vue 文件</el-button>
        <el-button class="copy-btn-main" icon="DocumentCopy" type="primary" text @click="copy">复制代码</el-button>
        <el-button icon="Delete" text @click="empty" type="danger">清空</el-button>
      </div>
    </header>
    <div class="editor">
      <el-scrollbar class="left-board">
        <section v-for="group in componentGroups" :key="group.title" class="component-group">
          <h2>{{ group.title }}</h2>
          <draggable class="components-draggable" :list="group.items"
            :group="{ name: 'componentsGroup', pull: 'clone', put: false }" :clone="cloneComponent"
            draggable=".components-item" :sort="false" @end="onEnd" item-key="label">
            <template #item="{ element }">
              <button type="button" class="components-item" @click="addComponent(element)">
                <svg-icon :icon-class="element.tagIcon" />
                {{ element.label }}
              </button>
            </template>
          </draggable>
        </section>
      </el-scrollbar>
      <div class="center-board">
        <el-scrollbar class="center-scrollbar">
          <el-row class="center-board-row" :gutter="formConf.gutter">
            <el-form :size="formConf.size" :label-position="formConf.labelPosition" :disabled="formConf.disabled"
              :label-width="formConf.labelWidth + 'px'">
              <draggable class="drawing-board" :list="drawingList" :animation="340" group="componentsGroup"
                item-key="formId">
                <template #item="{ element, index }">
                  <draggable-item :key="element.renderKey" :drawing-list="drawingList" :element="element" :index="index"
                    :active-id="activeId" :form-conf="formConf" @activeItem="activeFormItem" @copyItem="drawingItemCopy"
                    @deleteItem="drawingItemDelete" />
                </template>
              </draggable>
              <div v-show="!drawingList.length" class="empty-info">
                从组件栏选择要添加的字段
              </div>
            </el-form>
          </el-row>
        </el-scrollbar>
      </div>
      <right-panel :active-data="activeData" :form-conf="formConf" :show-field="!!drawingList.length"
        @tag-change="tagChange" />
    </div>

    <code-type-dialog v-model="dialogVisible" title="选择生成类型" :showFileName="showFileName" @confirm="generate" />
    <input id="copyNode" type="hidden">
  </div>
</template>

<script setup>
import draggable from "vuedraggable/dist/vuedraggable.common"
import ClipboardJS from 'clipboard'
import beautifier from 'js-beautify'
import logo from '@/assets/logo/horizon.svg'
import { inputComponents, selectComponents, layoutComponents, formConf as formConfData } from '@/utils/generator/config'
import { beautifierConf } from '@/utils/index'
import drawingDefalut from '@/utils/generator/drawingDefalut'
import { makeUpHtml, vueTemplate, vueScript, cssStyle } from '@/utils/generator/html'
import { makeUpJs } from '@/utils/generator/js'
import { makeUpCss } from '@/utils/generator/css'
import Download from '@/plugins/download'
import { ElNotification } from 'element-plus'
import { admissionTemplate } from './admissionTemplate'
import DraggableItem from './DraggableItem'
import RightPanel from './RightPanel'
import CodeTypeDialog from './CodeTypeDialog'
import { onMounted, watch } from 'vue'

const componentGroups = [
  { title: '输入型组件', items: inputComponents },
  { title: '选择型组件', items: selectComponents },
  { title: '布局型组件', items: layoutComponents }
]
const panes = [
  { key: 'components', label: '组件' },
  { key: 'canvas', label: '画布' },
  { key: 'properties', label: '属性' }
]
const pane = ref('canvas')
const drawingList = ref(drawingDefalut)
const { proxy } = getCurrentInstance()
const dialogVisible = ref(false)
const showFileName = ref(false)
const operationType = ref('')
const idGlobal = ref(100)
const activeData = ref(drawingDefalut[0])
const activeId = ref(drawingDefalut[0].formId)
const generateConf = ref(null)
const formData = ref({})
const formConf = ref({ ...formConfData })
let oldActiveId
let tempActiveData

function activeFormItem(element) {
  activeData.value = element
  activeId.value = element.formId
}
function copy() {
  dialogVisible.value = true
  showFileName.value = false
  operationType.value = 'copy'
}
function download() {
  dialogVisible.value = true
  showFileName.value = true
  operationType.value = 'download'
}
async function loadAdmission() {
  if (drawingList.value.length) {
    const replace = await proxy.$modal.confirm('载入入住基本信息模板将替换当前画布，是否继续？')
      .then(() => true, () => false)
    if (!replace) return
  }
  formConf.value = { ...formConfData, labelWidth: 130 }
  drawingList.value = admissionTemplate(cloneComponent)
  activeFormItem(drawingList.value[0].children[0])
}

function empty() {
  proxy.$modal.confirm('确定要清空所有组件吗？', '提示', { type: 'warning' }).then(() => {
      idGlobal.value = 100
      drawingList.value = []
    }
  )
}

function onEnd(obj, a) {
  if (obj.from !== obj.to) {
    activeData.value = tempActiveData
    activeId.value = idGlobal.value
  }
}

function addComponent(item) {
  const clone = cloneComponent(item)
  drawingList.value.push(clone)
  activeFormItem(clone)
  pane.value = 'canvas'
}

function cloneComponent(origin) {
  const clone = JSON.parse(JSON.stringify(origin))
  clone.formId = ++idGlobal.value
  clone.span = formConf.value.span
  clone.renderKey = clone.formId
  if (!clone.layout) clone.layout = 'colFormItem'
  if (clone.layout === 'colFormItem') {
    clone.vModel = `field${idGlobal.value}`
    clone.placeholder !== undefined && (clone.placeholder += clone.label)
    tempActiveData = clone
  } else if (clone.layout === 'rowFormItem') {
    delete clone.label
    clone.componentName = `row${idGlobal.value}`
    clone.gutter = formConf.value.gutter
    tempActiveData = clone
  }
  return tempActiveData
}

function drawingItemCopy(item, parent) {
  let clone = JSON.parse(JSON.stringify(item))
  clone = createIdAndKey(clone)
  parent.push(clone)
  activeFormItem(clone)
}


function createIdAndKey(item) {
  item.formId = ++idGlobal.value
  item.renderKey = item.formId
  if (item.layout === 'colFormItem') {
    item.vModel = `field${idGlobal.value}`
  } else if (item.layout === 'rowFormItem') {
    item.componentName = `row${idGlobal.value}`
  }
  if (Array.isArray(item.children)) {
    item.children = item.children.map(childItem => createIdAndKey(childItem))
  }
  return item
}

function drawingItemDelete(index, parent) {
  parent.splice(index, 1)
  nextTick(() => {
    const len = drawingList.value.length
    if (len) {
      activeFormItem(drawingList.value[len - 1])
    }
  })
}

function tagChange(newTag) {
  newTag = cloneComponent(newTag)
  newTag.vModel = activeData.value.vModel
  newTag.formId = activeId.value
  newTag.span = activeData.value.span
  delete activeData.value.tag
  delete activeData.value.tagIcon
  delete activeData.value.document
  Object.keys(newTag).forEach(key => {
    if (activeData.value[key] !== undefined
      && typeof activeData.value[key] === typeof newTag[key]) {
      newTag[key] = activeData.value[key]
    }
  })
  activeData.value = newTag
  updateDrawingList(newTag, drawingList.value)
}


function updateDrawingList(newTag, list) {
  const index = list.findIndex(item => item.formId === activeId.value)
  if (index > -1) {
    list.splice(index, 1, newTag)
  } else {
    list.forEach(item => {
      if (Array.isArray(item.children)) updateDrawingList(newTag, item.children)
    })
  }
}
function generate(data) {
  generateConf.value = data
  nextTick(() => {
    switch (operationType.value) {
      case 'copy':
        execCopy(data)
        break
      case 'download':
        execDownload(data)
        break
      default:
        break
    }
  })
}

function execDownload(data) {
  const codeStr = generateCode()
  const blob = new Blob([codeStr], { type: 'text/plain;charset=utf-8' })
  Download.saveAs(blob, data.fileName)
}

function execCopy(data) {
  document.getElementById('copyNode').click()
}
function AssembleFormData() {
  formData.value = { fields: JSON.parse(JSON.stringify(drawingList.value)), ...formConf.value }
}
function generateCode() {
  const { type } = generateConf.value
  AssembleFormData()
  const script = vueScript(makeUpJs(formData.value, type))
  const html = vueTemplate(makeUpHtml(formData.value, type))
  const css = cssStyle(makeUpCss(formData.value))
  return beautifier.html(html + script + css, beautifierConf.html)
}
watch(() => activeData.value.label, (val, oldVal) => {
  if (
    activeData.value.placeholder === undefined
    || !activeData.value.tag
    || oldActiveId !== activeId.value
  ) {
    return
  }
  activeData.value.placeholder = activeData.value.placeholder.replace(oldVal, '') + val
})
watch(activeId, (val) => {
  oldActiveId = val
}, { immediate: true })

onMounted(() => {
  const clipboard = new ClipboardJS('#copyNode', {
    text: trigger => {
      const codeStr = generateCode()
      ElNotification({ title: '成功', message: '代码已复制到剪贴板。', type: 'success' })
      return codeStr
    }
  })
  clipboard.on('error', e => {
    proxy.$modal.msgError('复制失败，请检查浏览器的剪贴板权限。')
  })
})
</script>

<style lang="scss" scoped>
.form-builder {
  container: builder / inline-size;
  display: flex;
  flex-direction: column;
  height: calc(100vh - var(--qx-header-height));
  height: calc(100dvh - var(--qx-header-height));
  min-height: 460px;
  color: var(--ink);
  background: var(--paper);
}
.builder-header {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px 22px;
  padding: 16px 22px;
  border-bottom: 1px solid var(--rule);
  h1 {
    display: flex;
    align-items: center;
    gap: 10px;
    margin: 0;
    font: 700 22px/1.4 var(--serif);
    letter-spacing: .06em;
  }
  img { width: 31px; height: 31px; }
}
.pane-tabs { display: none; }
.action-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  margin-left: auto;
  gap: 4px;
  .el-button { margin: 0; padding-inline: 12px; }
}
.editor {
  display: grid;
  flex: 1;
  min-height: 0;
  grid-template-columns: clamp(252px, 22cqi, 300px) minmax(0, 1fr) clamp(310px, 26cqi, 360px);
  grid-template-rows: minmax(0, 1fr);
  > * { min-width: 0; }
}
.left-board { padding-inline: 16px; }
.component-group {
  margin-block: 20px 28px;
  h2 {
    margin: 0 0 12px;
    color: var(--ink);
    font: 700 17px/1.5 var(--serif);
    letter-spacing: .05em;
  }
}
.components-draggable {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(106px, 1fr));
  gap: 8px;
}
.components-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px;
  min-height: 42px;
  font-size: 13px;
  color: var(--ink);
  background: var(--paper);
  cursor: grab;
  border: 1px solid var(--rule);
  border-radius: 5px;
  .svg-icon { color: var(--brand); font-size: 16px; }
  &:hover, &:focus-visible {
    color: var(--brand);
    background: var(--qx-tint);
    border-color: var(--brand);
  }
}
.center-board {
  background: var(--soft);
  border-inline: 1px solid var(--rule);
  .center-scrollbar :deep(> .el-scrollbar__wrap > .el-scrollbar__view) {
    display: flex;
    flex-direction: column;
    min-height: 100%;
    padding: 24px clamp(24px, 2.7cqi, 52px);
  }
}
.center-board-row {
  position: relative;
  flex: 1;
  align-content: stretch;
  background: var(--paper);
  border: 1px solid var(--rule);
  padding: 24px 14px;
  border-radius: 5px;
  > .el-form { flex: 1; min-width: 0; display: flex; flex-direction: column; }
}
.drawing-board {
  flex: 1;
  position: relative;
  min-height: 180px;
  :deep(.sortable-ghost) {
    display: block;
    width: 100%;
    background: var(--qx-tint) !important;
    color: var(--brand) !important;
    box-shadow: inset 0 2px var(--brand);
  }
  :deep(.drawing-item), :deep(.drawing-row-item) {
    position: relative;
    cursor: move;
    > .el-form-item {
      margin-bottom: 15px;
      padding: 14px 10px;
      border-radius: 5px;
    }
    &:hover > .el-form-item { background: var(--soft); }
    &.active-from-item > .el-form-item {
      background: var(--qx-tint);
      box-shadow: inset 2px 0 var(--brand);
    }
    &.unfocus-bordered:not(.active-from-item) > div:first-child { border: 1px dashed var(--line); }
    > .drawing-item-copy, > .drawing-item-delete {
      display: none;
      position: absolute;
      top: -12px;
      width: 26px;
      height: 26px;
      align-items: center;
      justify-content: center;
      border-radius: 50%;
      font-size: 14px;
      border: 1px solid currentColor;
      background: var(--paper);
      cursor: pointer;
      z-index: 1;
      &:hover { background: var(--soft); }
    }
    > .drawing-item-copy { right: 54px; color: var(--brand); }
    > .drawing-item-delete { right: 20px; color: var(--negative); }
    &:hover, &.active-from-item, &:focus-within {
      > .drawing-item-copy, > .drawing-item-delete { display: inline-flex; }
    }
  }
  :deep(.drawing-row-item) {
    border: 1px dashed var(--line);
    border-radius: 5px;
    padding: 0 2px;
    margin-bottom: 15px;
    &.active-from-item { border-color: var(--brand); }
    .drawing-row-item { margin-bottom: 2px; }
    .el-col { margin-top: 26px; }
    .el-form-item { margin-bottom: 0; }
    .drag-wrapper { min-height: 80px; flex: 1; display: flex; flex-wrap: wrap; }
    .component-name {
      position: absolute;
      inset: 3px auto auto 6px;
      color: var(--secondary);
      font-size: 12px;
    }
  }
}
.empty-info {
  position: absolute;
  inset: 44% 10px auto;
  color: var(--secondary);
  text-align: center;
  font: 500 18px/1.6 var(--serif);
  letter-spacing: .05em;
  pointer-events: none;
}

// 窄屏保留三个面板的挂载状态，切换时保留画布和未填写完的属性。
@container builder (max-width: 1060px) {
  .editor { grid-template-columns: minmax(0, 1fr); }
  .form-builder:not([data-pane="components"]) .left-board,
  .form-builder:not([data-pane="canvas"]) .center-board,
  .form-builder:not([data-pane="properties"]) .right-board { display: none; }
  .pane-tabs {
    display: flex;
    gap: 6px;
    button {
      padding: 8px 12px;
      font-size: 14px;
      border: 0;
      border-radius: 5px;
      background: transparent;
      color: var(--secondary);
      cursor: pointer;
    }
    [aria-pressed="true"] { background: var(--qx-tint); color: var(--brand); font-weight: 600; }
  }
}
@container builder (max-width: 850px) {
  .builder-header { padding: 12px 16px; justify-content: space-between; }
  .action-bar { width: 100%; margin-left: 0; }
  .action-bar .el-button { padding-inline: 6px; }
}
@container builder (max-width: 510px) {
  .builder-header { padding-inline: 12px; gap: 8px; }
  .builder-header h1 { font-size: 17px; gap: 5px; }
  .builder-header img { width: 24px; height: 24px; }
  .pane-tabs button { padding: 8px; }
  .action-bar {
    display: grid;
    grid-template-columns: repeat(4, auto);
    gap: 2px;
    .el-button { padding-inline: 2px; font-size: 13px; }
    :deep(.el-icon) { display: none; }
    :deep(.el-icon + span) { margin-left: 0; }
  }
  .center-board .center-scrollbar :deep(> .el-scrollbar__wrap > .el-scrollbar__view) { padding: 12px 9px; }
  .center-board-row { padding-inline: 5px; }
}
@container builder (max-width: 340px) {
  .action-bar { grid-template-columns: repeat(2, auto); }
}
</style>
