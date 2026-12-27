<template>
  <el-dialog :model-value="true" append-to-body class="rotation-dialog" :width="editing ? 'min(96vw, 580px)' : 'min(96vw, 940px)'"
    :title="editing ? (original ? '编辑原岗' : '添加原岗') : '值班与轮班'"
    :close-on-click-modal="false" :close-on-press-escape="!busy" :show-close="!busy" :before-close="close">
    <div v-loading="loading" ref="content" class="rotation">
      <section v-if="editing" class="editor">
        <p class="note">原岗是该班次的默认负责人。每周重复执行，每人每天只能值一个岗。</p>
        <div class="fields">
          <label>原岗人员
            <el-select v-if="!original" :model-value="editing.baseUserId" filterable placeholder="选择原岗人员"
              aria-label="原岗人员" @change="selectBase">
              <el-option v-for="user in available" :key="user.id" :value="user.id" :label="optionName(user)" />
            </el-select>
            <strong v-else>{{ name(original.baseUserId) }}</strong>
          </label>
          <label>班次
            <el-select v-model="editing.shiftNo" aria-label="原岗班次">
              <el-option v-for="(label, i) in shifts" :key="label" :value="i" :label="label" />
            </el-select>
          </label>
        </div>
        <template v-if="editing.baseUserId">
          <div class="line">
            <strong>每周值班人</strong>
            <el-button link type="primary" @click="editing.days.fill(editing.baseUserId)">全部恢复本人</el-button>
          </div>
          <div v-for="(label, i) in weekdays" :key="label" class="assignment">
            <span>{{ label }}</span>
            <el-select v-model="editing.days[i]" filterable :aria-label="label + '值班人'" placeholder="选择值班人">
              <el-option v-if="!staff.has(editing.days[i])" :value="editing.days[i]" :label="name(editing.days[i])" disabled />
              <el-option v-for="user in people" :key="user.id" :value="user.id" :label="optionName(user)" />
            </el-select>
            <span v-if="editing.days[i] === editing.baseUserId" class="muted">本人</span>
            <el-button v-else link type="primary" :aria-label="label + '恢复本人'" @click="editing.days[i] = editing.baseUserId">恢复本人</el-button>
            <small v-if="dayWarnings[i]" class="risk">{{ dayWarnings[i] }}</small>
          </div>
          <p v-if="dayWarnings.some(Boolean)" class="note">可先加入草稿，再调整其他原岗。解决全部问题后才能保存。</p>
        </template>
      </section>

      <template v-else-if="revision !== null">
        <div class="line">
          <nav class="switch" aria-label="轮班视图">
            <button :aria-pressed="view === 'day'" @click="view = 'day'">值班查询</button>
            <button :aria-pressed="view === 'week'" @click="view = 'week'">周轮班配置</button>
          </nav>
          <el-button icon="Refresh" text :disabled="busy" @click="reload">重新加载</el-button>
        </div>
        <p v-if="view === 'day'" class="note">按{{ dirty ? '未保存的草稿' : '当前周模板' }}推算，仅显示已配置的原岗。实际任务请在工作台核对。</p>
        <p v-else class="note">同一班次、同一默认负责人的入住共用一个原岗。轮班每周重复。未参与轮班的人员沿用默认分工。仅参与替班的人员只在实际值班日和班次接单，其余任务待分配。</p>
        <p v-if="failure" class="risk" role="alert">{{ failure }}</p>
        <div v-if="issues.size" class="line problem" role="alert">
          <span>{{ issues.size }} 个原岗有冲突或人员不可用，请调整后保存。</span>
          <el-button link type="danger" @click="showIssues">查看问题</el-button>
        </div>

        <div v-if="view === 'day'" class="calendar">
          <div class="date">
            <el-date-picker v-model="day" type="date" value-format="YYYY-MM-DD" :clearable="false"
              :editable="false" aria-label="查询值班日期" />
            <el-button @click="day = today()">今天</el-button>
            <span class="muted">上海时间</span>
          </div>
          <nav class="days" aria-label="选择星期">
            <button v-for="(value, i) in week" :key="value" :aria-pressed="day === value"
              :aria-label="value + ' ' + weekdays[i]" @click="day = value">
              {{ weekdays[i] }}<strong>{{ value.slice(5).replace('-', '/') }}</strong>
            </button>
          </nav>
        </div>
        <div class="filters">
          <el-input v-model.trim="keyword" clearable prefix-icon="Search" maxlength="50"
            placeholder="搜索原岗或值班人" aria-label="搜索原岗或值班人" />
          <el-select v-model="shift" clearable placeholder="全部班次" aria-label="筛选班次">
            <el-option v-for="(label, i) in shifts" :key="label" :label="label" :value="i" />
          </el-select>
          <el-checkbox v-if="view === 'week' && issues.size" v-model="onlyIssues">只看问题</el-checkbox>
          <span v-if="rows.length" class="muted">{{ filtered.length }} / {{ rows.length }} 个原岗</span>
          <el-button v-if="view === 'week' && rows.length" icon="Plus" type="primary" plain
            :disabled="busy || !available.length" @click="edit()">添加原岗</el-button>
        </div>
        <el-empty v-if="!rows.length" :image-size="65" :description="dirty ? '保存后将清空轮班，恢复默认分工' : '暂未配置轮班，按默认分工安排'">
          <el-button v-if="available.length" icon="Plus" type="primary" :disabled="busy" plain @click="edit()">添加原岗</el-button>
        </el-empty>
        <el-empty v-else-if="!filtered.length" :image-size="65" description="未找到匹配的原岗或值班人">
          <el-button @click="resetFilters">清除筛选</el-button>
        </el-empty>

        <div v-else-if="view === 'day'" class="groups" :class="{ single: shift != null }">
          <section v-for="group in groups" :key="group.label" class="group">
            <h3 class="line">{{ group.label }}<small>{{ group.rows.length }} 岗</small></h3>
            <p v-if="!group.rows.length" class="muted">本班次无匹配原岗</p>
            <article v-for="row in group.rows" :key="row.baseUserId">
              <div class="line">
                <strong>{{ name(row.days[dayIndex]) }}</strong>
                <el-tag v-if="row.days[dayIndex] !== row.baseUserId" size="small" type="success">替班</el-tag>
              </div>
              <small class="muted">{{ row.days[dayIndex] === row.baseUserId ? '原岗本人' : '原岗 · ' + name(row.baseUserId) }}</small>
            </article>
          </section>
        </div>
        <section v-else aria-label="周轮班原岗列表">
          <article v-for="{ row, cover } in weeklyRows" :key="row.baseUserId" class="slot">
            <div>
              <strong>{{ name(row.baseUserId) }}</strong>
              <small class="muted">{{ shifts[row.shiftNo] }}</small>
            </div>
            <div>
              <span v-if="!cover.size" class="muted">整周本人值班</span>
              <div v-for="[id, labels] in cover" :key="id" class="relief">
                <span>{{ labels.join('、') }}</span> {{ name(id) }} 替班
              </div>
            </div>
            <div class="actions">
              <el-button v-if="staff.has(row.baseUserId)" type="primary" link :disabled="busy" @click="edit(row)">编辑</el-button>
              <el-button type="danger" link :disabled="busy" @click="remove(row)">移除</el-button>
            </div>
            <small v-if="issues.has(row.baseUserId)" class="risk">{{ issues.get(row.baseUserId) }}</small>
          </article>
        </section>
        <p v-if="!people.length" class="risk">没有可选的护理员，请联系管理员核对岗位和权限。</p>
        <p v-else-if="view === 'week' && !available.length" class="note">所有可选人员均已配置原岗，每人只能设置一个原岗。</p>
      </template>
      <el-empty v-else-if="failure" :description="failure" :image-size="70">
        <el-button type="primary" plain :loading="loading" @click="reload">重新加载</el-button>
      </el-empty>
    </div>
    <template #footer>
      <div class="foot">
        <template v-if="editing">
          <span>加入草稿后还需保存整周。</span>
          <div>
            <el-button @click="cancelEdit">取消编辑</el-button>
            <el-button type="primary" :disabled="!editing.baseUserId" @click="apply">加入草稿</el-button>
          </div>
        </template>
        <template v-else>
          <span v-if="revision !== null"><b v-if="dirty">未保存 · </b>只影响后续新生成的任务。已生成的任务请在工作台单次转派。</span>
          <div>
            <el-button :disabled="busy" @click="close">关闭</el-button>
            <el-button v-if="revision !== null" type="primary" :loading="saving"
              :disabled="busy || !dirty || !!issues.size" @click="save">保存整周</el-button>
          </div>
        </template>
      </div>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, getCurrentInstance, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { getCareRotation, saveCareRotation } from '@/api/nursing/care'
import { shifts, today } from './task'
import { copyRow, reliefs, rotationIssues, weekdays, weekOf } from './rotation'

const props = defineProps({ initialDay: String })
const emit = defineEmits(['close'])
const { proxy } = getCurrentInstance()
const content = ref(null)
const view = ref('day')
const day = ref(props.initialDay || today())
const week = computed(() => weekOf(day.value))
const dayIndex = computed(() => week.value.indexOf(day.value))
const shift = ref()
const keyword = ref('')
const onlyIssues = ref(false)
const rows = ref([])
const people = ref([])
const revision = ref(null)
const snapshot = ref('')
const loading = ref(false)
const confirming = ref(false)
const saving = ref(false)
const failure = ref('')
const busy = computed(() => loading.value || confirming.value || saving.value)
const dirty = computed(() => revision.value !== null && snapshot.value !== JSON.stringify(rows.value))
const optionName = user => user.name + ' · #' + user.id
const staff = computed(() => {
  const counts = new Map()
  for (const { name } of people.value) counts.set(name, (counts.get(name) || 0) + 1)
  return new Map(people.value.map(user => [user.id, counts.get(user.name) > 1 ? optionName(user) : user.name]))
})
const name = id => staff.value.get(id) || '不可用 #' + id
const issues = computed(() => rotationIssues(rows.value, staff.value))
const available = computed(() => people.value.filter(user => !rows.value.some(row => row.baseUserId === user.id)))
const filtered = computed(() => {
  const term = keyword.value.toLowerCase()
  return rows.value.filter(row => {
    if (shift.value != null && row.shiftNo !== shift.value) return false
    if (view.value === 'week' && onlyIssues.value && !issues.value.has(row.baseUserId)) return false
    const ids = view.value === 'week' ? row.days : [row.days[dayIndex.value]]
    return !term || [row.baseUserId, ...ids].some(id => name(id).toLowerCase().includes(term) || ('#' + id).includes(term))
  })
})
const weeklyRows = computed(() => filtered.value.map(row => ({ row, cover: reliefs(row) })))
const groups = computed(() => shifts.map((label, i) => ({
  label, rows: filtered.value.filter(row => row.shiftNo === i)
})).filter((_, i) => shift.value == null || shift.value === i))

function resetFilters() {
  keyword.value = ''
  shift.value = undefined
  onlyIssues.value = false
}

function showIssues() {
  resetFilters()
  view.value = 'week'
  onlyIssues.value = true
}

watch(issues, value => { if (!value.size) onlyIssues.value = false })

const editing = ref(null)
const original = ref(null)
const dayWarnings = computed(() => editing.value.days.map((id, i) => {
  if (!staff.value.has(id)) return '该人员不可用，请重新选择。'
  const other = rows.value.find(row => row !== original.value && row.days[i] === id)
  return other ? '与原岗「' + name(other.baseUserId) + '」的 ' + shifts[other.shiftNo] + ' 班冲突。' : ''
}))

let listTop = 0
function restoreTop(top) {
  nextTick(() => { if (content.value) content.value.scrollTop = top })
}

function edit(row) {
  if (busy.value || editing.value) return
  listTop = content.value?.scrollTop || 0
  original.value = row
  editing.value = row ? copyRow(row) : { shiftNo: shift.value ?? 1, baseUserId: undefined, days: [] }
  restoreTop(0)
}

function selectBase(id) {
  if (original.value || !available.value.some(person => person.id === id)) return
  const row = editing.value
  row.days = weekdays.map((_, i) => row.days[i] === row.baseUserId ? id : row.days[i])
  row.baseUserId = id
}

function cancelEdit() {
  editing.value = null
  original.value = null
  restoreTop(listTop)
}

function apply() {
  if (!editing.value?.baseUserId || busy.value) return
  if (original.value) {
    Object.assign(original.value, editing.value)
    if (issues.value.has(original.value.baseUserId)) listTop = 0
  } else {
    rows.value.unshift(editing.value)
    resetFilters()
    listTop = 0
  }
  view.value = 'week'
  cancelEdit()
}

let active = true
async function confirm(message) {
  confirming.value = true
  try {
    await proxy.$modal.confirm(message)
    return active
  } catch {
    return false
  } finally {
    confirming.value = false
  }
}

async function remove(row) {
  if (busy.value || editing.value) return
  const stillOnDuty = rows.value.some(item => item !== row && item.days.includes(row.baseUserId))
  const effect = stillOnDuty
    ? '该人员仍在其他原岗替班，只在实际值班日和班次接单，其余任务待分配。'
    : '后续任务按默认分工安排，人员不可用时待分配。'
  if (await confirm('移除原岗「' + name(row.baseUserId) + '」？保存整周后，' + effect)) {
    rows.value = rows.value.filter(item => item !== row)
  }
}

async function close() {
  if (!active || busy.value) return
  if ((dirty.value || editing.value) && !await confirm('关闭将放弃本次未保存的轮班修改，确定关闭？')) return
  active = false
  emit('close')
}

async function readTemplate() {
  loading.value = true
  failure.value = ''
  try {
    const { data } = await getCareRotation()
    if (!active) return
    const next = data.rows.map(copyRow)
    people.value = data.staff
    rows.value = next
    revision.value = data.revision
    snapshot.value = JSON.stringify(next)
  } catch {
    if (revision.value !== null) failure.value = '重新加载失败，仍保留当前草稿，请稍后重试。'
    else failure.value = '轮班读取失败，请重新加载。'
  } finally {
    loading.value = false
  }
}

async function reload() {
  if (!active || busy.value || editing.value) return
  if (dirty.value && !await confirm('重新加载会放弃本次修改，并读取最新轮班，确定继续？')) return
  await readTemplate()
}

async function save() {
  if (!active || busy.value || editing.value || !dirty.value || issues.value.size) return
  const message = rows.value.length ? '保存整周共 ' + rows.value.length + ' 个原岗的轮班安排？' : '清空全部轮班并恢复默认分工？'
  if (!await confirm(message + '仅影响后续新生成的任务，已有任务不会变更。')) return
  saving.value = true
  try {
    await saveCareRotation({ revision: revision.value, rows: rows.value.map(copyRow) })
    if (!active) return
    proxy.$modal.msgSuccess('轮班已保存')
    // 保存后旧版本失效。即使回读失败，也不能使用它再次提交。
    revision.value = null
    await readTemplate()
    if (failure.value) failure.value = '轮班已保存，读取最新安排失败，请重新加载核对。'
  } catch {
    restoreTop(0)
    failure.value = '未确认保存结果，修改已保留。若版本有变化，请重新加载并核对后再编辑。'
  } finally {
    saving.value = false
  }
}

onMounted(reload)
onBeforeUnmount(() => { active = false })
</script>

<style scoped>
:global(.el-dialog.rotation-dialog) {
  display: flex;
  flex-direction: column;
  border-radius: 14px;
  max-height: 88vh;
  max-height: 88dvh;
  padding: 20px 24px;
}
:global(.rotation-dialog .el-dialog__body) { display: flex; min-height: 0; }
.rotation {
  width: 100%;
  min-height: 90px;
  overflow: auto;
  color: var(--el-text-color-primary);
  padding: 1px 4px 1px 1px;
  line-height: 1.55;
  overflow-wrap: anywhere;
}
.line, .filters, .date, .switch, .foot, .actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}
.line, .foot { justify-content: space-between; }
.muted, .note, .foot { color: var(--el-text-color-regular); font-size: 13px; }
.note { margin: 10px 0 14px; }
.risk, .foot b { color: var(--el-color-danger); }
.problem { background: var(--el-color-danger-light-9); border-radius: 8px; padding: 9px 12px; margin-bottom: 12px; }
.switch { gap: 4px; background: var(--el-fill-color-light); border-radius: 9px; padding: 4px; }
button[aria-pressed] {
  cursor: pointer;
  background: transparent;
  color: var(--el-text-color-regular);
  border: 0;
  border-radius: 7px;
  padding: 9px 16px;
  font-size: 14px;
}
button[aria-pressed]:hover { background: var(--el-color-primary-light-9); color: var(--el-color-primary); }
.switch button[aria-pressed=true] { background: var(--el-bg-color-overlay); box-shadow: var(--el-box-shadow-lighter); color: var(--el-color-primary); font-weight: 600; }
.calendar { padding: 14px; background: var(--el-fill-color-lighter); border-radius: 12px; }
.date :deep(.el-date-editor) { width: 155px; }
.days { display: grid; grid-template-columns: repeat(7, 1fr); gap: 6px; margin-top: 12px; }
.days button { padding: 7px 0; font-size: 13px; }
.days strong { display: block; margin-top: 6px; font-size: 15px; font-variant-numeric: tabular-nums; }
.days button[aria-pressed=true] { background: var(--el-color-primary); color: var(--el-color-white); }
.filters { margin: 16px 0; gap: 12px; }
.filters :deep(.el-input) { width: 210px; }
.filters :deep(.el-select) { width: 145px; }
.filters .muted { margin-left: auto; }
.groups { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); align-items: start; gap: 14px; }
.groups.single { grid-template-columns: 1fr; }
.group { border: 1px solid var(--el-border-color-light); border-radius: 10px; overflow: hidden; }
.group h3 { padding: 12px 15px; font-size: 15px; margin: 0; font-weight: 600; background: var(--el-color-primary-light-9); }
.group h3 small { color: var(--el-text-color-regular); font-weight: 400; }
.group article, .group p { padding: 11px 0; margin: 0 15px; }
.group article + article, .slot { border-top: 1px solid var(--el-border-color-lighter); }
article strong { font-size: 15px; }
article small { display: block; font-size: 13px; margin-top: 3px; }
.slot { display: grid; grid-template-columns: minmax(130px, 1fr) minmax(0, 2.5fr) auto; align-items: center; gap: 6px 16px; padding: 13px 8px; }
.slot .risk { grid-column: 1/-1; }
.slot:hover { background: var(--el-fill-color-lighter); }
.relief + .relief { margin-top: 5px; }
.relief span { display: inline-block; background: var(--el-color-primary-light-9); border-radius: 5px; padding: 2px 6px; font-size: 13px; margin-right: 4px; }
.fields { display: grid; grid-template-columns: minmax(0, 1fr) minmax(145px, 40%); gap: 12px; margin: 0 0 18px; }
.fields strong, .fields :deep(.el-select) { display: block; margin-top: 6px; line-height: 32px; }
.editor > .line { padding-bottom: 10px; border-bottom: 1px solid var(--el-border-color-light); }
.assignment { display: grid; grid-template-columns: 40px minmax(0, 1fr) 70px; align-items: center; gap: 4px 10px; padding-top: 10px; }
.assignment small { grid-column: 2 / -1; font-size: 13px; }
.assignment .muted { text-align: center; }
.foot { border-top: 1px solid var(--el-border-color-light); padding-top: 15px; text-align: left; line-height: 1.5; }
.foot span { flex: 1 1 235px; }
.foot div { margin-left: auto; }
@media (max-width: 720px) {
  :global(.el-dialog.rotation-dialog) { padding: 14px 12px; }
  .groups { grid-template-columns: 1fr; }
  .rotation { padding-right: 1px; }
  .rotation :deep(.el-button), .foot :deep(.el-button), .rotation :deep(.el-input__wrapper), .rotation :deep(.el-select__wrapper) { min-height: 40px; }
  .rotation :deep(.el-button.is-text) { padding: 0 3px; }
  .switch button { padding: 11px 9px; }
  .calendar { padding: 10px 6px; }
  .days { gap: 2px; }
  .days button { font-size: 12px; }
  .days strong { font-size: 12px; }
  .date { gap: 8px; }
  .date :deep(.el-date-editor) { flex: 1 1 132px; min-width: 0; }
  .filters { gap: 8px; margin: 12px 0; }
  .filters :deep(.el-input) { width: 100%; }
  .filters .muted { font-size: 12px; }
  .slot { grid-template-columns: minmax(0, 1fr) auto; gap: 6px; }
  .slot > :nth-child(2) { grid-column: 1 / -1; }
  .actions { grid-area: 1 / 2; }
  .fields { grid-template-columns: 1fr; gap: 8px; }
  .assignment { grid-template-columns: 32px minmax(0, 1fr) 62px; gap: 4px; }
}
</style>
