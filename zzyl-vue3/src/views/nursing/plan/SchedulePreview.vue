<template>
  <section class="preview" aria-live="polite" aria-label="三天排期预览">
    <span v-if="state.failed" class="warning">暂时无法预览，已保留输入。
      <el-button link type="primary" @click="loader.load(input)">重新预览</el-button>
    </span>
    <span v-else-if="!input.executeTime?.trim()">填写执行时间后可预览排期。</span>
    <span v-else-if="!state.data">正在预览排期…</span>
    <span v-else-if="state.data.error" class="warning">{{ state.data.error }} 可先禁用计划保存草稿。</span>
    <template v-else>
      <div class="dates">
        <div v-for="day in state.data.days" :key="day.date">
          <strong>{{ day.date }}</strong>
          <span>{{ day.times.join('、') || '无排期' }}</span>
        </div>
      </div>
      <p>
        <span v-if="input.executeCycle !== 0">
          {{ input.executeTime.includes('@') ? '使用指定日期' : '入住参考日 ' + state.data.referenceDay }} ·
        </span>
        下次执行 {{ state.data.next }}
      </p>
    </template>
  </section>
</template>

<script setup>
import { computed, ref, watch, onBeforeUnmount, onDeactivated, onActivated } from 'vue'
import { previewSchedule } from '@/api/nursing/plan'
import { previewLoader } from './careSchedule'

const props = defineProps({ item: { type: Object, required: true }, referenceDay: String })
const state = ref({})
const loader = previewLoader(previewSchedule, value => { state.value = value })
const input = computed(() => {
  const { executeTime, executeCycle, executeFrequency } = props.item
  return { executeTime, executeCycle, executeFrequency, referenceDay: executeCycle ? props.referenceDay : undefined }
})
let timer
let active = true

function clear() {
  clearTimeout(timer)
  loader.clear()
}
function schedule() {
  clear()
  if (active && input.value.executeTime?.trim()) timer = setTimeout(() => loader.load(input.value), 300)
}
watch(input, schedule, { immediate: true, flush: 'sync' })
onBeforeUnmount(clear)
onDeactivated(() => { active = false; clear() })
onActivated(() => {
  if (!active) {
    active = true
    schedule()
  }
})
</script>

<style scoped>
.preview {
  background: var(--qx-canvas);
  padding: 12px 14px;
  border-radius: 10px;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-regular);
  font-size: 13px;
  line-height: 1.7;
  overflow-wrap: anywhere;
}
.dates { display: flex; flex-wrap: wrap; gap: 8px 18px; }
.dates div { flex: 1 1 140px; }
.dates strong { display: block; color: var(--qx-ink); }
p { margin: 10px 0 0; color: var(--qx-accent); }
.warning { color: color-mix(in srgb, var(--el-color-warning) 56%, var(--qx-ink)); }
</style>
