<template>
  <el-dialog v-model="visible" title="健康评估详情" width="min(960px, 96vw)" top="4vh" append-to-body
    destroy-on-close @closed="record = null">
    <div v-if="record" class="report">
      <div class="overview">
        <div class="score"><strong>{{ record.healthScore ?? '—' }}</strong> / 100 分</div>
        <div>
          <b>{{ record.elderName }} · {{ ['男', '女'][record.gender] || '—' }} · {{ record.age ?? '—' }} 岁</b>
          <el-tag :type="risks[record.riskLevel]?.type">{{ risks[record.riskLevel]?.label || '—' }}</el-tag>
          <div>{{ record.idCard }} · {{ admission[record.admissionStatus] || '—' }}</div>
        </div>
        <div>
          <b>{{ suggestion[record.suggestionForAdmission] || '—' }}</b>
          <div>推荐护理等级　{{ record.nursingLevelName || '—' }}</div>
        </div>
      </div>
      <div class="meta">
        <span>体检机构　{{ record.physicalExamInstitution || '—' }}</span>
        <span>总检日期　{{ record.totalCheckDate || '—' }}</span>
        <span>评估时间　{{ record.assessmentTime }}</span>
      </div>
      <el-alert title="AI 评估结果仅供参考，须由专业人员复核，不能直接用于诊断或决定入住。" type="warning" :closable="false" show-icon />
      <h3>报告总结</h3>
      <p>{{ record.reportSummary || '暂无报告总结' }}</p>
      <div class="charts">
        <section>
          <h3>风险分布</h3>
          <div v-for="{ key, label, value } in distribution" :key="key" class="metric">
            <span>{{ label.label }}</span>
            <el-progress :percentage="value ?? 0" :show-text="false" :color="label.color" :stroke-width="9" />
            <span>{{ value === null ? '—' : value + '%' }}</span>
          </div>
        </section>
        <section>
          <h3>八大系统评分</h3>
          <div v-for="{ key, label, value } in healthScores" :key="key" class="metric">
            <span>{{ label }}</span>
            <el-progress :percentage="value ?? 0" :show-text="false" :stroke-width="9" />
            <span>{{ value === null ? '—' : value + ' 分' }}</span>
          </div>
        </section>
      </div>
      <h3>异常分析</h3>
      <p v-if="!abnormal">异常数据无法读取，请核对原报告。</p>
      <p v-else-if="!abnormal.length">本次评估未列出异常项目。</p>
      <article v-for="(item, index) in abnormal" :key="index">
        <header>
          <b>{{ item.examinationItem }} · {{ item.conclusion }}</b>
          <span>结果　{{ item.result }} {{ item.unit }}</span>
          <span>参考值　{{ item.referenceValue }}</span>
        </header>
        <p><b>解读　</b>{{ item.interpret }}</p>
        <p><b>建议　</b>{{ item.advice }}</p>
      </article>
    </div>
    <template #footer>
      <el-button type="primary" @click="visible = false">关闭</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, onDeactivated, ref } from 'vue'
import { getAssessment } from '@/api/nursing/healthAssessment'
import { abnormalItems, admission, risks, scores, suggestion, systems } from './report'

const visible = ref(false)
const record = ref(null)
const distribution = computed(() => scores(record.value.diseaseRisk, risks))
const healthScores = computed(() => scores(record.value.systemScore, systems))
const abnormal = computed(() => abnormalItems(record.value.abnormalAnalysis))
let sequence = 0

async function open(id) {
  const request = ++sequence
  try {
    const { data } = await getAssessment(id)
    if (request !== sequence) return
    record.value = data
    visible.value = true
  } catch {
    if (request === sequence) record.value = null
  }
}

onDeactivated(() => {
  sequence++
  record.value = null
  visible.value = false
})
defineExpose({ open })
</script>

<style scoped>
.report {
  --risk-note: #587993;
  --risk-warning: #b8802f;
  --risk-high: #c46441;
  --risk-severe: #a93446;
  line-height: 1.65;
  overflow-wrap: anywhere;
}
html.dark .report {
  --risk-note: #90b4d0;
  --risk-warning: #efba6d;
  --risk-high: #ff9873;
  --risk-severe: #f37785;
}
.overview, .meta, header { display: flex; flex-wrap: wrap; align-items: center; gap: 8px 22px; }
.overview { justify-content: space-between; background: var(--soft); border-radius: 5px; padding: 16px 20px; }
.score strong { font: 400 46px/1.2 var(--numerals); font-variant-numeric: tabular-nums; color: var(--qx-accent); }
.el-tag { margin-left: 10px; }
.meta { margin: 16px 0; color: var(--secondary); font-size: 13px; }
h3 { font: 700 18px/1.4 var(--serif); padding-bottom: 9px; border-bottom: 1px solid var(--rule); margin: 24px 0 12px; color: var(--el-text-color-primary); }
.charts { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(310px, 100%), 1fr)); gap: 0 40px; }
.metric { display: grid; grid-template-columns: 6em minmax(0, 1fr) 5em; align-items: center; line-height: 2; }
.metric span:last-child { text-align: right; font-variant-numeric: tabular-nums; }
article { padding: 14px 0; border-bottom: 1px solid var(--el-border-color-lighter); }
header b { color: var(--qx-accent); }
p { margin: 6px 0; white-space: pre-wrap; }
</style>
