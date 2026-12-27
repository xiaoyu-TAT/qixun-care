<template>
  <section class="operations" aria-label="运营统计">
    <header>
      <p v-if="report">{{ report.days[0].day }} 至 {{ report.asOf.replace('T', ' ').slice(0, 16) }}</p>
      <div class="controls">
        <el-radio-group :model-value="days" aria-label="统计周期" @change="load">
          <el-radio-button :value="7">近 7 天</el-radio-button>
          <el-radio-button :value="30">近 30 天</el-radio-button>
        </el-radio-group>
        <el-button icon="Refresh" :loading="loading" @click="load(days)">刷新</el-button>
      </div>
    </header>
    <div v-loading="loading" class="body">
      <el-empty v-if="failed" description="暂时无法加载运营统计。">
        <el-button type="primary" @click="load(days)">重新加载</el-button>
      </el-empty>
      <template v-if="report">
        <div class="analysis">
          <div class="categories" aria-label="选择统计类别">
            <button v-for="item in cards" :key="item.key" :aria-pressed="item.key === category" @click="selectCategory(item.key)">
              <span class="name">{{ item.title }}</span>
              <strong>{{ item.value }}</strong>
            </button>
          </div>
          <section class="trend">
            <div class="caption">
              <h3>{{ current.trend }}</h3>
              <span v-if="focus">{{ focus.day }}　{{ focus.label }}</span>
            </div>
            <div class="summary">
              <span>{{ current.detail }}</span>
              <span>{{ current.extra }}</span>
            </div>
            <p>{{ current.rule }}</p>
            <p v-if="category === 'bills'" class="notice">账单仅供核对费用。系统未接入支付，出账金额不能视为收入。</p>
            <el-empty v-if="!current.count" :image-size="76" description="该时段暂无此类业务记录。" />
            <template v-else>
              <div v-if="bars.some(bar => !bar.missing)" class="plot">
                <button v-for="bar in bars" :key="bar.day" :aria-label="bar.day + ' ' + bar.label"
                  :class="{ chosen: focus?.day === bar.day }" @mouseenter="focus = bar" @focus="focus = bar" @click="focus = bar">
                  <span :class="{ missing: bar.missing }" :style="{ height: bar.height + '%' }"></span>
                </button>
              </div>
              <p v-else>没有可用于绘图的样本，请核对每日记录。</p>
              <div v-if="bars.some(bar => !bar.missing)" class="dates">
                <span v-for="i in [0, Math.floor(days / 2), days - 1]" :key="i">{{ bars[i].day.slice(5) }}</span>
              </div>
              <div class="rows">
                <table>
                  <thead>
                    <tr><th>日期</th><th v-for="field in current.fields" :key="field[0]">{{ field[1] }}</th></tr>
                  </thead>
                  <tbody>
                    <tr v-for="row in recent" :key="row.day" :class="{ active: focus?.day === row.day }">
                      <td>{{ row.day }}</td>
                      <td v-for="field in current.fields" :key="field[0]" :data-label="field[1]">
                        {{ format(row[field[0]], field[2]) }}
                      </td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </template>
          </section>
        </div>
      </template>
    </div>
  </section>
</template>

<script setup>
import { computed, onActivated, onBeforeUnmount, onDeactivated, onMounted, ref } from 'vue'
import { getOperations } from '@/api/nursing/metrics'

const days = ref(7)
const category = ref('care')
const loading = ref(false)
const failed = ref(false)
const report = ref(null)
const focus = ref(null)
let requestId = 0
let active = false
const format = (value, unit = '') => value == null ? '—' : value + unit

const cards = computed(() => {
  if (!report.value) return []
  const { total: t, beds, careDays, completedPerCareDay, billDays, billedPerBillDay } = report.value
  return [
    {
      key: 'beds', title: '当前床位占用率', value: format(beds.occupancyRate, '%'),
      detail: '已占用 ' + beds.occupied + ' / ' + beds.total + ' 床',
      extra: '期间新增入住 ' + t.admissions + ' 次',
      trend: '每日新增入住', count: t.admissions,
      rule: '以入住开始和实际登记中较晚的日期计数。床位占用率仅反映当前状态。',
      fields: [['admissions', '新增入住', ' 次']]
    },
    {
      key: 'care', title: '护理正常完成率', value: format(t.completionRate, '%'),
      detail: '完成 ' + t.completedTasks + ' / ' + t.dueTasks + ' 项 · 异常 ' + t.abnormalTasks + ' 项',
      extra: careDays + ' 天有到点任务 · 日均完成 ' + format(completedPerCareDay, ' 项'),
      trend: '每日护理正常完成率', count: t.dueTasks,
      rule: '按计划日，用正常完成数除以到点任务数。已作废任务不计入，执行异常单列。',
      fields: [['completionRate', '完成率', '%'], ['dueTasks', '到点'], ['completedTasks', '正常完成'], ['abnormalTasks', '异常']]
    },
    {
      key: 'alerts', title: '平均接单用时', value: format(t.averageResponseSeconds, ' 秒'),
      detail: '有效接单 ' + t.responseCount + ' / ' + t.alerts + ' 条',
      extra: '无有效计时 ' + (t.alerts - t.responseCount) + ' 条',
      trend: '每日平均接单用时', count: t.alerts,
      rule: '全院报警按生成日统计，个人收件箱只显示本人收到的报警。平均用时只计入接单时间有效的记录。',
      fields: [['averageResponseSeconds', '平均用时', ' 秒'], ['alerts', '报警数'], ['responseCount', '有效接单'], ['responseSeconds', '总用时', ' 秒']]
    },
    {
      key: 'visits', title: '已到访', value: format(t.completedVisits, ' 次'),
      detail: '预约 ' + t.visits + ' 次 · 取消 ' + t.cancelledVisits + ' 次',
      extra: '超时未到访 ' + t.expiredVisits + ' 次',
      trend: '每日已到访次数', count: t.visits,
      rule: '按到访日统计已到时的探访和参观。时段结束且未完成的有效预约计为超时未到访。',
      fields: [['completedVisits', '已到访', ' 次'], ['visits', '预约'], ['cancelledVisits', '取消'], ['expiredVisits', '超时未到访']]
    },
    {
      key: 'orders', title: '有效订单金额', value: format(t.orderAmount, ' 元'),
      detail: '下单 ' + t.orders + ' 笔 · 完成 ' + t.completedOrders + ' 笔',
      extra: '服务中 ' + t.inServiceOrders + ' 笔 · 中止 ' + t.stoppedOrders + ' 笔 · 取消 ' + t.cancelledOrders + ' 笔',
      trend: '每日有效订单金额', count: t.orders,
      rule: '按下单日统计待服务、服务中和已完成订单的金额。已取消和已中止订单只计入笔数。',
      fields: [['orderAmount', '有效金额', ' 元'], ['orders', '下单'], ['inServiceOrders', '服务中'],
        ['completedOrders', '完成'], ['cancelledOrders', '取消'], ['stoppedOrders', '中止']]
    },
    {
      key: 'bills', title: '出账金额', value: format(t.billedAmount, ' 元'),
      detail: '家属已核对 ' + format(t.confirmedAmount, ' 元'),
      extra: billDays + ' 天出账 · 日均 ' + format(billedPerBillDay, ' 元'),
      trend: '每日出账金额', count: t.bills,
      rule: '按账单生成日统计，已核对表示家属已确认费用。日均出账金额按实际出账天数计算。',
      fields: [['billedAmount', '出账金额', ' 元'], ['confirmedAmount', '已核对金额', ' 元'], ['bills', '账单数'], ['confirmedBills', '已核对数']]
    }
  ]
})
const current = computed(() => cards.value.find(item => item.key === category.value))
const recent = computed(() => [...report.value.days].reverse())
const bars = computed(() => {
  if (!report.value) return []
  const [key, , unit] = current.value.fields[0]
  const top = key === 'completionRate' ? 100 : Math.max(1, ...report.value.days.map(row => Number(row[key])))
  return report.value.days.map(row => ({
    day: row.day,
    missing: row[key] == null,
    label: format(row[key], unit),
    height: row[key] == null ? 0 : 100 * Number(row[key]) / top
  }))
})

function selectCategory(key) {
  category.value = key
  focus.value = bars.value[bars.value.length - 1]
}

async function load(value) {
  const token = ++requestId
  days.value = value
  report.value = null
  focus.value = null
  failed.value = false
  loading.value = true
  try {
    const { data } = await getOperations(value)
    if (token !== requestId) return
    report.value = data
    selectCategory(category.value)
  } catch {
    if (token !== requestId) return
    report.value = null
    failed.value = true
  } finally {
    if (token === requestId) loading.value = false
  }
}

function start() {
  if (active) return
  active = true
  load(days.value)
}

function stop() {
  requestId++
  active = false
  report.value = null
  focus.value = null
}

onMounted(start)
onActivated(start)
onDeactivated(stop)
onBeforeUnmount(stop)
</script>

<style scoped>
.operations { font-size: 14px; color: var(--qx-ink); }
.body { min-height: 160px; }
header, .controls, .caption, .dates { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
header, .caption, .dates { justify-content: space-between; }
header { margin-bottom: 16px; }
.controls { margin-left: auto; }
p, .dates { font-size: 13px; color: var(--qx-muted); line-height: 1.6; }
header p, h3 { margin: 0; }
.analysis { display: grid; grid-template-columns: minmax(205px, 23%) minmax(0, 1fr); align-items: start; gap: 24px; }
.categories { display: grid; gap: 4px; padding: 6px; background: var(--qx-soft); border-radius: 14px; }
.categories button {
  display: grid;
  gap: 7px;
  padding: 14px;
  border-radius: 10px;
  border: 1px solid transparent;
  background: transparent;
  color: var(--qx-muted);
  font-size: 14px;
  text-align: left;
  cursor: pointer;
  overflow-wrap: anywhere;
}
.categories button:hover { background: var(--qx-surface); }
strong { color: var(--qx-ink); font-size: 22px; font-weight: 600; }
.categories button[aria-pressed="true"] { border-color: var(--qx-accent); background: var(--qx-surface); color: var(--qx-accent); }
.categories button[aria-pressed="true"] strong { color: inherit; }
.summary { display: flex; gap: 8px 20px; flex-wrap: wrap; margin-top: 14px; line-height: 1.6; }
.notice { padding: 8px 12px; border-radius: 8px; background: var(--el-color-warning-light-9); color: var(--el-text-color-regular); }
.caption span { color: var(--qx-accent); font-weight: 600; font-size: 14px; }
h3 { font-size: 17px; font-weight: 600; }
.plot { height: 180px; display: flex; border-bottom: 1px solid var(--qx-border); background: linear-gradient(var(--el-border-color-lighter) 1px, transparent 1px) 0 0 / 100% 25%; }
.plot button { border: 0; background: none; flex: 1; padding: 0; display: flex; justify-content: center; align-items: flex-end; cursor: pointer; }
.plot span { width: 68%; max-width: 48px; border-radius: 4px 4px 0 0; background: color-mix(in srgb, var(--qx-accent) 45%, var(--qx-surface)); min-height: 2px; }
.plot .chosen span { background: var(--qx-accent); }
.plot .missing { visibility: hidden; }
.dates { margin-top: 5px; }
.rows { max-height: 350px; overflow-y: auto; margin-top: 14px; }
table { border-collapse: collapse; width: 100%; font-size: 13px; }
th, td { text-align: right; padding: 12px 8px; border-bottom: 1px solid var(--el-border-color-lighter); font-variant-numeric: tabular-nums; }
th { position: sticky; top: 0; background: var(--el-bg-color); }
th:first-child, td:first-child { text-align: left; }
tr.active { background: var(--qx-tint); }
@container (max-width: 900px) {
  .analysis { grid-template-columns: minmax(0, 1fr); gap: 18px; }
  .categories { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .categories button { padding: 10px; }
}
@container (max-width: 600px) {
  .categories { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .controls { width: 100%; justify-content: space-between; gap: 6px; }
  .controls :deep(.el-radio-button__inner), .controls :deep(.el-button) { padding: 0 10px; height: 40px; line-height: 38px; }
  .categories button { font-size: 12px; line-height: 1.4; padding: 10px; }
  strong { font-size: 18px; margin: 0; }
  .caption, .summary { gap: 4px; }
  thead { display: none; }
  table, tbody { display: block; }
  tr { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); padding: 10px; border-bottom: 1px solid var(--qx-border); }
  td { border-bottom: 0; text-align: left; padding: 4px 0; overflow-wrap: anywhere; }
  td:first-child { font-weight: 600; grid-column: 1 / -1; }
  td:not(:first-child)::before { content: attr(data-label); display: block; font-size: 12px; color: var(--qx-muted); }
}
</style>
