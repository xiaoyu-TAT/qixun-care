<template>
  <section v-if="readonly">
    <h3>入住配置</h3>
    <dl>
      <div><dt>护理等级</dt><dd>{{ config.nursingLevelName }}</dd></div>
      <div><dt>入住床位</dt><dd>{{ config.bedNumber }}</dd></div>
      <div class="wide"><dt>入住期限</dt><dd>{{ config.startDate }} 至 {{ config.endDate }}</dd></div>
      <div class="wide"><dt>费用期限</dt><dd>{{ config.feeStartDate }} 至 {{ config.feeEndDate }}</dd></div>
      <div v-for="fee in fees" :key="fee.field">
        <dt>{{ fee.title }}</dt><dd>{{ currency(config[fee.field]) }}{{ fee.field === 'deposit' ? '' : ' / 月' }}</dd>
      </div>
      <div v-if="config.invoiceImage" class="wide">
        <dt>入住发票</dt>
        <dd>
          <image-preview class="document-preview" :src="config.invoiceImage" alt="入住发票"
            fit="contain" width="min(244px, 100%)" :height="160" />
        </dd>
      </div>
    </dl>
  </section>
  <div v-else v-loading="loading">
    <div class="option-head">
      <span v-if="loading">正在加载护理等级和床位…</span>
      <span v-else-if="!levels.length || !tree.length">{{ !levels.length ? '请先启用护理等级。' : '' }}{{ !tree.length ? '暂无可选空床。' : '' }}</span>
      <span v-else>护理费和床位费根据护理等级和房型自动填写。</span>
      <el-button link type="primary" icon="Refresh" @click="emit('refresh')">刷新选项</el-button>
    </div>
    <div class="form-grid dual">
      <el-form-item class="stay-dates" label="入住期限" prop="config.stay" :rules="required('入住期限')">
        <el-date-picker :model-value="config.stay"
          @update:model-value="setStay" type="datetimerange" value-format="YYYY-MM-DD HH:mm:ss" :default-time="bounds"
          start-placeholder="入住开始时间" end-placeholder="入住结束时间" range-separator="至" />
      </el-form-item>
      <el-form-item class="stay-dates" label="费用期限" prop="config.period" :rules="required('费用期限')">
        <el-date-picker :model-value="config.period"
          @update:model-value="set('period', $event)" type="datetimerange" value-format="YYYY-MM-DD HH:mm:ss" :default-time="bounds"
          start-placeholder="费用开始时间" end-placeholder="费用结束时间" range-separator="至" />
      </el-form-item>
      <el-form-item label="护理等级" prop="config.nursingLevelId" :rules="required('护理等级')">
        <el-select :model-value="config.nursingLevelId"
          @update:model-value="set('nursingLevelId', $event)" placeholder="请选择护理等级" filterable>
          <el-option v-for="item in levels" :key="item.id" :label="item.name" :value="item.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="入住床位" prop="config.bed" :rules="required('入住床位')">
        <el-cascader :model-value="config.bed"
          @update:model-value="selectBed" :options="tree" placeholder="请选择楼层 / 房间 / 床位" clearable filterable />
      </el-form-item>
    </div>
    <h3 class="section-title">费用明细</h3>
    <div class="form-grid">
      <el-form-item v-for="fee in fees" :key="fee.field" :label="fee.title + (fee.field === 'deposit' ? '（元）' : '（元/月）')"
        :prop="'config.amounts.' + fee.field" :rules="fee.locked ? [] : required(fee.title)">
        <span v-if="fee.locked" class="fee">{{ prices[fee.field] == null ? '待选择' : currency(prices[fee.field]) }}</span>
        <el-input-number v-else :model-value="config.amounts[fee.field]" @update:model-value="setAmount(fee.field, $event)"
          :precision="2" :min="0" :max="99999999.99" controls-position="right" />
      </el-form-item>
    </div>
  </div>
</template>

<script setup>
import { currency, fees, required } from '../fields'

defineProps({ readonly: Boolean, loading: Boolean, levels: Array, tree: Array, prices: Object })
const config = defineModel({ type: Object, required: true })
const emit = defineEmits(['select-bed', 'refresh'])
const bounds = [new Date(2000, 0, 1), new Date(2000, 0, 1, 23, 59, 59)]

function set(key, value) {
  config.value = { ...config.value, [key]: value }
}

function setStay(stay) {
  const period = stay && !config.value.period?.length ? [...stay] : config.value.period
  config.value = { ...config.value, stay, period }
}

function setAmount(key, value) {
  set('amounts', { ...config.value.amounts, [key]: value })
}

function selectBed(values) {
  set('bed', values || [])
  emit('select-bed', values)
}
</script>

<style scoped>
.option-head { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: 8px; }
.fee { color: var(--qx-accent); font-size: 17px; font-weight: 600; }
</style>
