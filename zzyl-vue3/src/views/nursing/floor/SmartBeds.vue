<template>
  <section class="smart" v-loading="loading">
    <header class="controls">
      <el-select v-model="active" style="width: 162px" aria-label="楼层" placeholder="请选择楼层" @change="changeFloor">
        <el-option v-for="item in floors" :key="item.id" :label="item.name" :value="item.id" />
      </el-select>
      <span v-if="floor" class="totals">已接入 <b>{{ rooms.length }}</b> 间房、<b>{{ monitoredBeds }}</b> 张床</span>
      <span class="updated" v-if="updated">更新于 {{ updated }}</span>
      <el-button icon="Refresh" @click="load(true)">刷新</el-button>
    </header>
    <el-empty v-if="failed && !loading" description="智能床位加载失败，请刷新重试。" />
    <el-empty v-else-if="!floors.length && !loading" description="暂无接入设备的楼层，请先在设备管理中绑定设备。" />
    <template v-if="floor">
      <div v-if="floor.deviceVos.length" class="floor-sensors">
        <sensor-values v-for="sensor in floor.deviceVos" :key="sensor.id" :device="sensor" :now="now" />
      </div>
      <el-empty v-if="!rooms.length && !loading" description="本层暂无绑定设备的房间或床位" />
      <div class="room-grid">
        <article v-for="room in rooms" :key="room.id" class="smart-room" :class="{ abnormal: hasAlert(room) }">
          <header class="room-head">
            <h3>{{ room.code }} 室 <small>{{ room.typeName }}</small></h3>
            <span>{{ room.bedVoList.filter(b => b.bedStatus).length }} / {{ room.bedVoList.length }} 床已入住</span>
          </header>
          <sensor-values v-for="sensor in room.deviceVos" :key="sensor.id" :device="sensor" :now="now" />
          <section v-for="bed in room.bedVoList" :key="bed.id" class="smart-bed" :class="{ abnormal: bed.deviceVos.some(s => s.alerting) }">
            <header>
              <b>{{ bed.bedNumber }} 床</b>
              <span>{{ bed.ename || (bed.bedStatus ? '已入住' : '空闲') }}</span>
              <small v-if="!bed.deviceVos.length">未接入设备</small>
            </header>
            <sensor-values v-for="sensor in bed.deviceVos" :key="sensor.id" :device="sensor" :now="now" />
          </section>
        </article>
      </div>
    </template>
  </section>
</template>

<script setup>
import { computed, onActivated, onBeforeUnmount, onDeactivated, onMounted, ref } from 'vue'
import { listSmartFloors, listSmartRooms } from '@/api/nursing/floor'
import { parseTime } from '@/utils/ruoyi'
import SensorValues from './SensorValues.vue'

const floors = ref([])
const rooms = ref([])
const active = ref()
const updated = ref('')
const now = ref(Date.now())
const loading = ref(false)
const failed = ref(false)
const floor = computed(() => floors.value.find(f => f.id === active.value))
const monitoredBeds = computed(() => rooms.value.flatMap(r => r.bedVoList).filter(b => b.deviceVos.length).length)
let version = 0
let timer

async function load(show) {
  const current = ++version
  if (show) loading.value = true
  try {
    const { data } = await listSmartFloors()
    if (current !== version) return
    const id = data.some(f => f.id === active.value) ? active.value : data[0]?.id
    const result = id ? (await listSmartRooms(id)).data : []
    if (current !== version) return
    failed.value = false
    floors.value = data
    active.value = id
    rooms.value = result
    updateClock()
    updated.value = parseTime(new Date(now.value), '{h}:{i}:{s}')
  } catch {
    if (current !== version) return
    failed.value = true
    floors.value = []
    rooms.value = []
    updated.value = ''
  } finally {
    if (current === version) loading.value = false
  }
}

function hasAlert(room) {
  return room.deviceVos.some(d => d.alerting) || room.bedVoList.some(b => b.deviceVos.some(s => s.alerting))
}

function changeFloor() {
  rooms.value = []
  load(true)
}

function updateAlerts() {
  load(false)
}

function updateClock() {
  now.value = Date.now()
}

function start() {
  if (timer) return
  updateClock()
  load(true)
  window.addEventListener('zzyl:smart-change', updateAlerts)
  document.addEventListener('visibilitychange', updateClock)
  timer = setInterval(() => {
    if (document.hidden) return
    // 即使仍在等待刷新请求，已显示的各项读数也会随时间变旧。
    updateClock()
    if (!loading.value) load(false)
  }, 30000)
}

function stop() {
  window.removeEventListener('zzyl:smart-change', updateAlerts)
  document.removeEventListener('visibilitychange', updateClock)
  clearInterval(timer)
  timer = null
  version++
}

onMounted(start)
onActivated(start)
onDeactivated(stop)
onBeforeUnmount(stop)
</script>

<style scoped>
.smart { min-height: 220px; font-variant-numeric: tabular-nums; }
.controls, .room-head, .smart-bed header { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.controls, .floor-sensors, .smart-room {
  background: var(--qx-surface); border: 1px solid var(--qx-border); border-radius: 14px; box-shadow: var(--qx-shadow);
}
.controls { padding: 14px 18px; color: var(--qx-muted); font-size: 14px; }
.controls, .floor-sensors { margin-bottom: 16px; }
.totals b { font-size: 17px; color: var(--qx-accent); }
.updated { margin-left: auto; font-size: 13px; }
.room-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 430px), 1fr)); align-items: start; gap: 16px; }
.smart-room { overflow: hidden; overflow-wrap: anywhere; }
.room-head { padding: 15px 18px; background: var(--qx-tint); justify-content: space-between; }
.room-head h3 { margin: 0; color: var(--qx-ink); font-size: 19px; }
.room-head span, .smart-bed small, .room-head small { color: var(--qx-muted); font-size: 13px; font-weight: 400; }
.room-head small { margin-left: 5px; }
.smart-bed { border-top: 1px solid var(--el-border-color-light); }
.smart-room.abnormal { border-color: var(--el-color-danger); }
.smart-room.abnormal .room-head, .smart-bed.abnormal > header { background: var(--el-color-danger-light-9); }
.smart-bed header { padding: 14px 18px; }
.smart-bed header span { font-size: 14px; }
.smart-bed small { margin-left: auto; }
.smart-room.abnormal .room-head h3 { color: color-mix(in srgb, var(--el-color-danger) 68%, var(--qx-ink)); }
@media (max-width: 560px) {
  .controls { padding: 12px; }
  .controls .updated { margin-left: 0; margin-right: auto; }
}
</style>
