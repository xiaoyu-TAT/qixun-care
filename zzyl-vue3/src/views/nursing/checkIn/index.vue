<template>
  <main class="app-container qx-workspace folio check-in">
    <FolioHead title="入住办理" scene="lake">
      <p role="status">
        <template v-if="loading">正在加载入住记录…</template>
        <template v-else-if="failed">加载失败，请刷新重试。</template>
        <template v-else><span v-if="!showSearch">{{ scopes[query.scope] }}　</span>共 {{ total }} 条入住记录</template>
      </p>
    </FolioHead>
    <section class="panel" aria-label="入住记录">
      <div class="page-actions">
        <nav class="scope-index" aria-label="常用入住范围">
          <button v-for="key in commonScopes" :key="key" type="button"
            :aria-pressed="query.scope === key" @click="selectScope(key)">
            <el-icon v-if="key === 'DUE7' || key === 'DUE30'"><Clock /></el-icon>{{ scopes[key] }}
          </button>
          <el-dropdown trigger="click" @command="selectScope">
            <button type="button" :aria-pressed="!commonScopes.includes(query.scope)">
              {{ commonScopes.includes(query.scope) ? '更多状态' : scopes[query.scope] }}<el-icon><ArrowDown /></el-icon>
            </button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item v-for="key in otherScopes" :key="key" :command="key">{{ scopes[key] }}</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </nav>
        <div class="tools">
          <right-toolbar v-model:showSearch="showSearch" :gutter="0" @queryTable="load" />
          <el-button v-hasPermi="['nursing:checkIn:add']" icon="Plus" type="primary" @click="applying = true">发起入住申请</el-button>
        </div>
      </div>
      <el-form ref="search" :model="query" class="filters" v-show="showSearch" @submit.prevent="filter">
        <el-form-item class="scope-select" label="入住状态" prop="scope">
          <el-select v-model="query.scope" @change="filter">
            <el-option v-for="(label, key) in scopes" :key="key" :value="key" :label="label" />
          </el-select>
        </el-form-item>
        <el-form-item label="长者姓名" prop="elderName">
          <el-input v-model.trim="query.elderName" placeholder="姓名关键词" clearable maxlength="50" />
        </el-form-item>
        <el-form-item label="身份证号" prop="idNumber">
          <el-input v-model.trim="query.idNumber" placeholder="完整身份证号" clearable maxlength="18" autocomplete="off" />
        </el-form-item>
        <div class="buttons">
          <el-button type="primary" link icon="Search" native-type="submit">查询</el-button>
          <el-button link @click="reset">重置</el-button>
        </div>
      </el-form>
      <el-table v-loading="loading" :data="rows" class="records" :class="{ unfiltered: !showSearch }" row-key="id">
        <template #empty>
          <ListEmpty :loading="loading" :failed="failed" description="暂无符合条件的入住记录" @retry="load" />
        </template>
        <el-table-column type="index" label="序号" :index="rowNumber" width="48" align="center" class-name="number" />
        <el-table-column label="长者姓名" min-width="181" class-name="person">
          <template #default="{ row }">
            <div class="resident">
              <image-preview v-if="canViewPortrait && row.image" class="portrait" :src="row.image"
                :alt="row.elderName + '的照片'" :width="36" :height="42" />
              <div>
                <strong>{{ row.elderName }}</strong>
                <small>{{ row.elderIdCardNo }}</small>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="床位与护理等级" min-width="110" class-name="bed">
          <template #default="{ row }">
            <span class="mobile-label">床位 / 等级</span>
            <div><strong>{{ row.bedNumber }}</strong><small>{{ row.nursingLevelName }}</small></div>
          </template>
        </el-table-column>
        <el-table-column label="入住状态" min-width="111" class-name="state">
          <template #default="{ row }">
            <span class="stay" :class="row.stayState">{{ stayStates[row.stayState] }}</span>
            <small v-if="reminder(row)" class="reminder" :class="{ urgent: row.daysLeft <= 7 }">{{ reminder(row) }}</small>
          </template>
        </el-table-column>
        <el-table-column label="入住期限" min-width="124" class-name="period">
          <template #default="{ row }">
            <span class="mobile-label">入住期限</span>
            <div>{{ row.checkInStartTime }}<small>至 {{ row.checkInEndTime }}</small></div>
          </template>
        </el-table-column>
        <el-table-column label="办理记录" min-width="150" class-name="staff">
          <template #default="{ row }">
            <span class="mobile-label">办理人</span>
            <div>{{ row.applicat }}<small>{{ row.createTime }}</small></div>
          </template>
        </el-table-column>
        <el-table-column v-if="canViewPortrait" label="操作" width="156" align="right" class-name="actions">
          <template #default="{ row }">
            <el-button v-if="!['CLOSED', 'REVIEW'].includes(row.stayState)" link @click="detail.open(row.id)">查看</el-button>
            <el-button type="primary" link @click="selected = row">合同与变更</el-button>
          </template>
        </el-table-column>
      </el-table>
      <pagination v-show="total" :total="total" v-model:page="query.pageNum" v-model:limit="query.pageSize" @pagination="load" />
    </section>
    <CheckInApply v-if="applying" @close="applying = false" @saved="reset" />
    <CheckInDetail ref="detail" />
    <StayActions v-if="selected" :key="selected.id" :row="selected" @close="selected = null" @saved="changed" />
  </main>
</template>

<script setup name="CheckIn">
import FolioHead from '@/components/FolioHead/index.vue'
import ListEmpty from '../ListEmpty.vue'
import { computed, onActivated, onDeactivated, reactive, ref } from 'vue'
import { listCheckIn } from '@/api/nursing/checkIn'
import { checkPermi } from '@/utils/permission'
import { stayStates, reminder } from './fields'
import StayActions from './StayActions.vue'
import CheckInApply from './CheckInApply.vue'
import CheckInDetail from './CheckInDetail.vue'

const scopes = { OPEN: '已登记（未退住）', DUE30: '30 天内到期', DUE7: '7 天内到期', ...stayStates }
const commonScopes = ['OPEN', 'ACTIVE', 'RESERVED', 'DUE30', 'DUE7']
const otherScopes = Object.keys(scopes).filter(key => !commonScopes.includes(key))
const applying = ref(false)
const selected = ref(null)
const canViewPortrait = computed(() => checkPermi(['nursing:checkIn:query']))
const detail = ref()
const search = ref()
const showSearch = ref(true)
const rows = ref([])
const total = ref(0)
const loading = ref(false)
const failed = ref(false)
const query = reactive({ pageNum: 1, pageSize: 10, scope: 'OPEN', elderName: '', idNumber: '' })
const rowNumber = i => (query.pageNum - 1) * query.pageSize + i + 1
let sequence = 0

async function load() {
  const request = ++sequence
  loading.value = true
  failed.value = false
  try {
    const result = await listCheckIn({ ...query })
    if (request !== sequence) return
    rows.value = result.rows
    total.value = result.total
  } catch {
    if (request === sequence) {
      failed.value = true
      rows.value = []
      total.value = 0
    }
  } finally {
    if (request === sequence) loading.value = false
  }
}

function selectScope(key) {
  query.scope = key
  filter()
}

function filter() {
  query.pageNum = 1
  load()
}

function changed() {
  selected.value = null
  load().then(() => {
    if (!rows.value.length && total.value > 0 && query.pageNum > 1) {
      query.pageNum = Math.ceil(total.value / query.pageSize)
      load()
    }
  })
}

function reset() {
  search.value.resetFields()
  filter()
}

load()
onActivated(() => {
  if (!loading.value) load()
})
onDeactivated(() => {
  // 离开页面时清除证件筛选，已发出的旧查询不能在返回后恢复旧结果。
  sequence++
  loading.value = false
  failed.value = false
  rows.value = []
  total.value = 0
  selected.value = null
  query.idNumber = ''
  applying.value = false
})
</script>

<style scoped>
.check-in { --success: #3b6e59; --warning: #975912; }
html.dark .check-in { --success: #6addbb; --warning: #ffbf77; }
.tools, .buttons, .resident { display: flex; align-items: center; gap: 11px; }
.tools { gap: 16px; }
.tools :deep(.el-button.is-circle) { width: 38px; font-size: 17px; background: none; border: 0; color: var(--secondary); }
.tools :deep(.el-button.is-circle:hover) { color: var(--brand); background: var(--soft); }
.filters {
  display: grid;
  grid-template-columns: minmax(200px, 285px) minmax(245px, 355px) auto;
  gap: 20px clamp(16px, 2.5cqi, 48px);
  padding: 14px 0 26px;
}
.scope-index {
  display: flex;
  gap: clamp(18px, 2.3cqi, 38px);
}
.filters .el-form-item { min-width: 0; margin: 0; align-items: center; }
.filters .scope-select { display: none; }
.filters :deep(.el-form-item__label) { color: var(--secondary); }
.filters :deep(.el-form-item__content) { min-width: 0; }
.buttons .el-button + .el-button { margin-left: 0; }
.records.unfiltered { margin-top: 18px; }
.records :deep(.el-table__inner-wrapper::before) { display: none; }
.records :deep(.cell) { padding: 0 6px; line-height: 1.5; word-break: normal; overflow-wrap: anywhere; }
.records :deep(th.el-table__cell) { padding-block: 10px; border-block: 1px solid var(--line); font-size: 13px; font-weight: 500; }
.records :deep(tr > :last-child .cell) { padding-right: 14px; }
.records :deep(td.el-table__cell) { padding-block: 12px; }
.records :deep(td.number) { color: var(--secondary); font: 18px var(--numerals); }
.records :deep(td.actions .cell) { display: flex; justify-content: flex-end; gap: 18px; }
.records :deep(td.actions .el-button) { padding: 0; margin: 0; color: var(--secondary); }
.records :deep(td.actions .el-button--primary) { min-height: 34px; color: var(--brand); font-weight: 600; }
.records :deep(td.actions .el-button:hover), .buttons .el-button.is-link:hover { color: var(--brand); }
.records :deep(td.actions .el-button--primary:hover) { text-decoration: underline; text-underline-offset: 5px; }
.resident .portrait { flex-shrink: 0; border-radius: 3px; box-shadow: none; }
.resident strong { font-weight: 600; font-size: 16px; letter-spacing: .06em; }
.bed strong { font: 500 15px var(--figure); }
small { display: block; margin-top: 4px; color: var(--secondary); font-size: 13px; }
.stay {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--secondary);
  font-weight: 500;
  font-size: 14px;
}
.stay::before { content: ''; width: 6px; height: 6px; background: currentColor; border-radius: 50%; }
.ACTIVE { color: var(--success); }
.RESERVED { color: var(--brand); }
.EXPIRED, .REVIEW { color: var(--negative); }
.reminder { color: var(--warning); padding-left: 12px; }
.urgent { color: var(--negative); font-weight: 600; }
.mobile-label { display: none; }
.panel :deep(.el-pagination.is-background .el-pager li) { border-radius: 4px; }
.panel :deep(.el-pagination.is-background .el-pager li.is-active) { background: var(--qx-tint); color: var(--brand); }
@container (max-width: 1030px) {
  .scope-index { gap: 18px; }
  .records :deep(.cell) { padding-inline: 4px; }
  .records :deep(tr > :last-child .cell) { padding-right: 6px; }
}
@container (max-width: 917px) {
  .scope-index { display: none; }
  .filters .scope-select { display: flex; }
  .tools { width: 100%; justify-content: space-between; }
  .filters { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; padding-top: 18px; }
  /* 将同一条入住记录按行重排，窄屏也能同时核对办理对象和操作。 */
  .records :deep(.el-table__header-wrapper), .records :deep(colgroup) { display: none; }
  .records :deep(.el-scrollbar__view) { width: 100%; }
  .records :deep(.el-table__body), .records :deep(tbody) { display: block; }
  .records :deep(.el-table__body), .records :deep(.el-table__empty-block) { max-width: 100%; }
  .records :deep(.el-table__row) {
    display: grid;
    grid-template-columns: 32px minmax(0, 1.25fr) minmax(0, 1fr) 142px;
    grid-template-areas: "number person bed state" "number period staff actions";
    align-items: center;
    gap: 12px;
    padding: 16px 0;
    border-top: 1px solid var(--qx-border);
  }
  .records :deep(tr > :last-child .cell) { padding-right: 0; }
  .records :deep(td.el-table__cell) { padding: 0; border: 0; }
  .records :deep(.cell) { padding: 0; }
  .records :deep(.number) { grid-area: number; }
  .records :deep(.person) { grid-area: person; }
  .records :deep(.bed) { grid-area: bed; }
  .records :deep(.state) { grid-area: state; text-align: right; }
  .records :deep(.period) { grid-area: period; }
  .records :deep(.staff) { grid-area: staff; }
  .records :deep(.actions) { grid-area: actions; }
  .mobile-label { display: block; margin-bottom: 3px; color: var(--qx-muted); font-size: 13px; }
}
@container (max-width: 720px) {
  .tools { width: 100%; gap: 10px; justify-content: space-between; }
  .tools :deep(.el-button + .el-button) { margin-left: 8px; }
  .tools :deep(.top-right-btn) { margin-left: 0; }
  .filters { grid-template-columns: minmax(0, 1fr); gap: 10px; padding-block: 6px 12px; }
  .filters :deep(.el-input__wrapper), .filters :deep(.el-select__wrapper), .buttons .el-button { min-height: 40px; }
  .buttons { justify-content: flex-end; }
  .buttons .el-button.is-link { padding-inline: 10px; }
  .records :deep(.el-table__row) {
    grid-template-columns: minmax(0, 1fr) auto;
    grid-template-areas: "person state" "bed bed" "period period" "staff staff" "number actions";
    gap: 10px;
    padding-bottom: 8px;
  }
  .records :deep(.number .cell) { display: flex; gap: 4px; font: 13px var(--figure); }
  .records :deep(.number .cell::before) { content: '序号'; }
  .records :deep(.actions) { justify-self: end; }
  .records :deep(.actions .el-button) { min-height: 40px; }
  .records :deep(td.actions .el-button--primary) { min-height: 38px; }
  .records :deep(.bed .cell), .records :deep(.period .cell), .records :deep(.staff .cell) {
    display: flex;
    justify-content: space-between;
    gap: 8px;
    text-align: right;
  }
  .records :deep(.bed small), .records :deep(.staff small) { display: inline; margin-left: 8px; }
  .panel :deep(.el-pagination__total) { display: none; }
  .mobile-label { margin: 0; flex-shrink: 0; }
}
@container (max-width: 380px) {
  .panel :deep(.el-pagination.is-background :is(.btn-prev, .btn-next, .el-pager li)) {
    margin-inline: 1px;
    min-width: 27px;
    padding-inline: 2px;
  }
}
@container (max-width: 340px) {
  .resident { flex-wrap: wrap; gap: 6px; }
  .resident small { font-size: 12px; }
  .stay { gap: 4px; }
}
</style>
