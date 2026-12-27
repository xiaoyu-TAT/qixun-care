<template>
  <main class="app-container qx-workspace archive">
    <header>
      <h1>长者档案</h1>
      <span>敏感信息已隐藏</span>
    </header>
    <el-empty v-if="!allowed" description="查看档案需要长者档案和入住列表权限，请联系管理员授权。" />
    <div v-else class="layout">
      <section class="lookup" aria-label="查找长者">
        <form @submit.prevent="search(name)">
          <el-input v-model="name" aria-label="登记姓名" placeholder="输入登记姓名" autocomplete="off" clearable
            maxlength="50" @clear="search('')" />
          <el-button type="primary" native-type="submit">查找</el-button>
        </form>
        <el-select v-if="canHistory" :model-value="scope" class="stay-filter" aria-label="入住状态"
          placeholder="全部入住状态" @change="filter">
          <el-option value="" label="全部入住状态" />
          <el-option v-for="(label, state) in stayStates" :key="state" :value="state" :label="label" />
        </el-select>
        <div class="caption">
          <strong>{{ anchor ? '历次入住 #' + anchor.checkInId : '入住记录' }} · {{ directoryTotal }}</strong>
          <el-button v-if="anchor" type="primary" link @click="search(name)">返回查找</el-button>
          <span v-else-if="!canHistory">仅在住</span>
        </div>
        <div v-loading="directoryBusy" class="directory">
          <el-empty v-if="directoryFailed" description="入住记录查询失败" :image-size="60">
            <el-button @click="list(directoryPage)">重新查询</el-button>
          </el-empty>
          <el-empty v-else-if="!directoryBusy && !directory.length" description="没有匹配记录，请核对姓名和入住状态。" :image-size="60" />
          <button v-for="stay in directory" :key="stay.checkInId" type="button" class="entry"
            :aria-pressed="selected?.checkInId === stay.checkInId" @click="choose(stay)">
            <span><b>{{ stay.elderName }}</b><el-tag disable-transitions :type="stay.stayState === 'ACTIVE' ? 'success' : 'info'" size="small">
              {{ stayStatus(stay.stayState) }}
            </el-tag></span>
            <span>{{ stay.bedNumber }} · 证件尾号 {{ stay.cardTail || '—' }}</span>
            <span>#{{ stay.checkInId }} · {{ stay.startDate.slice(0, 10) }} 起</span>
          </button>
        </div>
        <el-pagination v-if="directoryTotal > 6" small :current-page="directoryPage" :page-size="6"
          :pager-count="5" :total="directoryTotal" layout="prev, pager, next" @current-change="list" />
      </section>

      <section class="content" aria-label="个人照护档案">
        <el-empty v-if="!selected" description="请先核对姓名、证件尾号和床位，再选择一次入住。" />
        <template v-else>
          <div class="resident">
            <div>
              <h2>{{ selected.elderName }} <small>#{{ selected.checkInId }}</small></h2>
              <p>{{ stayStatus(selected.stayState) }} · {{ selected.bedNumber }} · {{ selected.nursingLevelName }}
                · {{ selected.startDate.slice(0, 10) }} 至 {{ selected.endDate.slice(0, 10) }}</p>
            </div>
            <el-button v-if="canHistory && !anchor" plain type="primary" @click="history">历次入住</el-button>
          </div>
          <nav aria-label="档案栏目">
            <button v-for="panel in panels" :key="panel.key" type="button" :aria-pressed="panel.key === active?.key"
              :disabled="!panel.enabled" :title="panel.enabled ? panel.title : '缺少栏目权限，请联系管理员授权。'"
              @click="open(panel.key)">{{ panel.title }}</button>
          </nav>
          <p v-if="panels.some(t => !t.enabled)" class="muted">灰色栏目需要相应业务权限，请联系管理员授权。</p>
          <div v-if="active?.enabled" class="panel" v-loading="loading">
            <div class="toolbar">
              <el-radio-group v-if="active.key === 'contract'" :model-value="section" aria-label="合同与变更" @change="open">
                <el-radio-button value="contract">合同概况</el-radio-button>
                <el-radio-button value="changes">入住变更</el-radio-button>
              </el-radio-group>
              <el-radio-group v-else-if="active.key === 'care'" :model-value="section" aria-label="护理明细" @change="open">
                <el-radio-button value="care">护理任务</el-radio-button>
                <el-radio-button value="transfers">分配与交接</el-radio-button>
              </el-radio-group>
              <el-radio-group v-else-if="active.key === 'alerts'" :model-value="section" aria-label="报警归属" @change="open">
                <el-radio-button value="alerts">本次入住</el-radio-button>
                <el-radio-button value="personalAlerts">未关联入住</el-radio-button>
              </el-radio-group>
              <el-radio-group v-else-if="section === 'watch' && !historicalWatch" v-model="days" aria-label="趋势周期" @change="refresh()">
                <el-radio-button :value="7">近 7 天</el-radio-button>
                <el-radio-button :value="30">近 30 天</el-radio-button>
              </el-radio-group>
              <strong v-else>{{ active.title }}</strong>
              <el-button v-if="!historicalWatch" link type="primary" icon="Refresh" :disabled="loading" @click="refresh(current)">刷新</el-button>
            </div>
            <p v-if="hints[section]" class="hint">{{ hints[section] }}</p>
            <el-empty v-if="failed" :description="section === 'watch' ? '请核对有效入住、合同和护理分工后重试。' : '请核对访问权限后重试。'">
              <el-button type="primary" @click="refresh(current)">重新加载</el-button>
            </el-empty>
            <el-empty v-else-if="historicalWatch" description="仅支持有效在住期间的趋势，请选择当前在住的记录。" />
            <template v-else-if="!loading">
              <template v-if="section === 'profile' || section === 'contract'">
                <dl v-if="detail">
                  <div v-for="[label, value] in fields" :key="label"><dt>{{ label }}</dt><dd>{{ value ?? '—' }}</dd></div>
                </dl>
                <el-empty v-else description="本次入住暂无可核对的记录。" />
              </template>
              <ArchiveTrends v-else-if="section === 'watch' && detail" :report="detail" />
              <template v-else>
                <ArchiveRecords :section="section" :rows="rows" />
                <pagination v-if="total > 10" :page="current" :limit="10" :total="total" :auto-scroll="false"
                  layout="total, prev, pager, next" :pager-count="5" @pagination="refresh($event.page)" />
              </template>
            </template>
          </div>
        </template>
      </section>
    </div>
  </main>
</template>

<script setup name="Archive">
import { computed, onActivated, onBeforeUnmount, onDeactivated, onMounted, ref, watch } from 'vue'
import { checkPermi } from '@/utils/permission'
import * as api from '@/api/nursing/archive'
import { money, time, useArchive } from './useArchive'
import { stayStates } from '../checkIn/fields'
import ArchiveRecords from './ArchiveRecords.vue'
import ArchiveTrends from './ArchiveTrends.vue'

const name = ref('')
const {
  allowed, canHistory, panels, directory, directoryTotal, directoryPage, directoryBusy, directoryFailed,
  anchor, selected, section, active, detail, rows, total, current, days, historicalWatch, loading, failed,
  scope, filter, search, list, choose, history, open, refresh, clear
} = useArchive(api, permission => checkPermi([permission]))

const stayStatus = state => stayStates[state] ?? stayStates.REVIEW
const hints = {
  profile: '以下为该次入住保存的资料和费用配置。换床记录可在「合同」下查看。',
  contract: '仅展示本次合同概况。核对原件请到入住办理查看。',
  changes: '按办理顺序倒序展示本次入住已登记的续签、换床和退住记录。',
  care: '仅列出你有权查看的任务。请在护理工作台核对执行备注。',
  transfers: '交接记录与护理任务使用相同的查看范围。',
  alerts: '仅展示本人收到且已关联这次入住的报警。点选报警编号可核对处置详情。',
  personalAlerts: '以下是本人收到的该长者个人报警。记录未关联入住，无法确认属于哪次入住。',
  assessments: '按完整证件匹配个人评估。评估未关联入住，无法确认属于哪次入住。',
  orders: '仅显示家属绑定和入住合同仍有效的订单。账单供家属核对，核对状态不代表付款。'
}

const fields = computed(() => {
  const d = detail.value
  if (!d) return []
  if (section.value === 'contract') return [
    ['合同名称', d.contractName], ['合同编号尾号', d.numberTail],
    ['合同状态', ['未生效', '生效中', '已过期', '已失效'][d.status] ?? '待核对'], ['丙方电话尾号', d.phoneTail],
    ['签约时间', time(d.signDate)], ['合同期限', time(d.startDate) + ' 至 ' + time(d.endDate)]
  ]
  return [
    ['入住登记姓名', d.elderName], ['证件尾号', d.cardTail], ['床位', d.bedNumber], ['护理等级', d.nursingLevelName],
    ['办理时间', time(d.createTime)], ['入住期限', time(d.startDate) + ' 至 ' + time(d.endDate)],
    ['计费开始', time(d.feeStartDate)], ['计费结束', time(d.feeEndDate)],
    ['每月护理费', money(d.nursingFee)], ['每月床位费', money(d.bedFee)], ['押金', money(d.deposit)]
  ]
})

let mounted = false
function start() {
  if (mounted) return
  mounted = true
  if (allowed.value) search('')
}

function stop() {
  mounted = false
  name.value = ''
  clear()
}

watch(panels, () => {
  if (!mounted) return
  stop()
  start()
})
onMounted(start)
onActivated(start)
onBeforeUnmount(stop)
onDeactivated(stop)
</script>

<style scoped>
.archive { color: var(--qx-ink); font-size: 14px; font-variant-numeric: tabular-nums; }
header, .resident, .toolbar, .caption, .entry > span:first-child {
  display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap;
}
header { margin-bottom: 18px; }
h1, h2, p, dl, dd { margin: 0; }
h1, h2 { font-size: 22px; font-weight: 600; }
p, header span, small, .caption span, dt { color: var(--el-text-color-regular); line-height: 1.6; font-size: 13px; font-weight: 400; }
.layout { display: grid; grid-template-columns: 292px minmax(0, 1fr); gap: 16px; align-items: start; }
.lookup, .content {
  min-width: 0; padding: 18px; border: 1px solid var(--qx-border);
  background: var(--qx-surface); border-radius: 14px; box-shadow: var(--qx-shadow);
}
.content { min-height: 350px; }
form { display: flex; gap: 8px; }
.stay-filter { width: 100%; margin-top: 10px; }
.caption { margin: 18px 0 12px; min-height: 24px; }
.directory { display: grid; grid-template-columns: minmax(0, 1fr); gap: 8px; min-height: 90px; margin-bottom: 12px; }
button.entry { color: var(--el-text-color-regular); text-align: left; border: 1px solid var(--el-border-color-light);
  background: var(--qx-surface); padding: 12px; border-radius: 12px; line-height: 1.55; cursor: pointer; overflow-wrap: anywhere; }
.entry:hover, .entry[aria-pressed="true"] { border-color: var(--qx-accent); }
.entry[aria-pressed="true"] { background: var(--qx-tint); }
.entry > span { display: block; font-size: 13px; }
.entry b { font-size: 15px; color: var(--el-text-color-primary); }
.entry > span:first-child { margin-bottom: 5px; }
.resident { border-radius: 12px; padding: 16px; background: var(--qx-tint); overflow-wrap: anywhere; }
.resident p { margin-top: 6px; }
nav { display: flex; flex-wrap: wrap; gap: 4px 20px; margin: 16px 0 10px; border-bottom: 1px solid var(--el-border-color-light); }
nav button { font-size: 14px; padding: 10px 0; cursor: pointer; color: var(--el-text-color-regular); background: none;
  border: 0; border-bottom: 3px solid transparent; }
nav button[aria-pressed="true"] { color: var(--qx-accent); font-weight: 600; border-color: currentColor; }
nav button:disabled { cursor: not-allowed; color: var(--el-text-color-disabled); }
.panel { min-height: 180px; }
.toolbar { margin: 18px 0 12px; }
.hint { margin-bottom: 12px; padding: 8px 12px; border-radius: 6px; background: var(--el-fill-color-light); }
dl { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); column-gap: 24px; }
dl div { padding: 14px 0; border-bottom: 1px solid var(--el-border-color-light); }
dd { margin-top: 5px; font-weight: 500; line-height: 1.6; overflow-wrap: anywhere; }
@media (max-width: 960px) {
  .layout { grid-template-columns: minmax(0, 1fr); gap: 14px; }
  .lookup, .content { padding: 12px; }
  .directory { display: flex; overflow-x: auto; padding-bottom: 4px; }
  .entry { flex: 0 0 208px; }
  .directory :deep(.el-empty) { margin: auto; padding: 8px; }
}
@media (max-width: 600px) {
  .resident { padding: 12px; }
  h1, h2 { font-size: 19px; }
  nav { gap: 0 14px; }
  dl { column-gap: 12px; }
  .toolbar :deep(.el-radio-button__inner) { padding: 8px 10px; }
}
</style>
