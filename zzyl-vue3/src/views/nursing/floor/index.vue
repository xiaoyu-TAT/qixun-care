<template>
  <div class="app-container qx-workspace floor-page" v-loading="loading">
    <header class="page-head">
      <h1>床位预览</h1>
      <div v-hasPermi="['elder:floor:smart']">
        <el-radio-group v-model="smart" aria-label="床位视图" @change="modeChanged">
          <el-radio-button :value="false">普通床位</el-radio-button>
          <el-radio-button :value="true">智能床位</el-radio-button>
        </el-radio-group>
      </div>
      <div v-if="!smart" class="actions">
        <el-button icon="Refresh" @click="loadFloors">刷新</el-button>
        <el-button v-hasPermi="['elder:floor:add']" type="primary" plain icon="Plus" @click="edit('floor')">新增楼层</el-button>
        <el-button v-if="roomsReady" v-hasPermi="['elder:room:add']" type="primary" icon="Plus" @click="edit('room')">新增房间</el-button>
      </div>
    </header>
    <smart-beds v-if="smart" />
    <el-empty v-else-if="floorsFailed" description="楼层加载失败，请刷新重试。" />
    <el-empty v-else-if="!floors.length && !loading" description="暂无楼层，请先新增楼层。" />
    <template v-else-if="floor">
      <section class="floor-overview">
        <div class="floor-nav">
          <el-tabs v-model="active" @tab-change="loadRooms">
            <el-tab-pane v-for="item in floors" :key="item.id" :label="item.name" :name="item.id" />
          </el-tabs>
          <div v-if="roomsReady" class="floor-actions">
            <el-button v-hasPermi="['elder:floor:edit']" link type="primary" icon="Edit" @click="edit('floor', floor)">修改楼层</el-button>
            <el-button v-hasPermi="['elder:floor:remove']" link type="danger" icon="Delete" :disabled="!!rooms.length"
              @click="remove('floor', floor)">删除楼层</el-button>
          </div>
        </div>
        <dl v-if="roomsReady" class="counts">
          <div><dt>房间</dt><dd>{{ rooms.length }}</dd></div>
          <div><dt>床位</dt><dd>{{ beds.length }}</dd></div>
          <div><dt>已入住</dt><dd>{{ occupied }}</dd></div>
          <div class="available"><dt>可入住</dt><dd>{{ available }}</dd></div>
          <div>
            <dt>入住率</dt>
            <dd>
              {{ rate(occupied, beds.length) }}
              <span v-if="beds.length" class="occupancy" aria-hidden="true">
                <span :style="{ width: rate(occupied, beds.length) }"></span>
              </span>
            </dd>
          </div>
        </dl>
      </section>
      <el-empty v-if="roomsFailed" description="本层房间加载失败，请重试或切换楼层。">
        <el-button type="primary" @click="loadRooms">重新加载</el-button>
      </el-empty>
      <el-empty v-else-if="roomsReady && !rooms.length" description="本层暂无房间。新增房间前，请确认有已启用的房型。" />
      <div v-if="roomsReady" class="room-grid">
        <article v-for="room in rooms" :key="room.id" class="room">
          <header>
            <h3>{{ room.code }} <small>{{ room.typeName }}</small></h3>
            <div>
              <el-button v-hasPermi="['elder:room:edit']" link type="primary" :disabled="!!used(room)"
                @click="edit('room', room)">修改</el-button>
              <el-button v-hasPermi="['elder:room:remove']" link type="danger" :disabled="!!room.bedVoList.length"
                @click="remove('room', room)">删除</el-button>
            </div>
          </header>
          <div class="room-meta">
            <span>¥{{ room.price.toFixed(2) }} / 床 / 月</span>
            <span>入住率 {{ rate(used(room), room.bedVoList.length) }}</span>
          </div>
          <div v-for="bed in room.bedVoList" :key="bed.id" class="bed-row"
            :class="{ occupied: bed.bedStatus, inactive: !bed.bedStatus && !room.typeStatus }">
            <span class="bed-number">{{ bed.bedNumber }}</span>
            <span class="bed-state">{{ bed.bedStatus ? '已入住' : room.typeStatus ? '空闲' : '已停用' }}</span>
            <div v-if="!bed.bedStatus">
              <el-button v-hasPermi="['elder:bed:edit']" type="primary" link @click="edit('bed', bed, room)">修改</el-button>
              <el-button v-hasPermi="['elder:bed:remove']" type="danger" link @click="remove('bed', bed)">删除</el-button>
            </div>
            <el-button v-else v-hasPermi="['nursing:checkIn:query']" type="primary" link
              @click="detail.openBed(bed.id)">查看入住</el-button>
          </div>
          <footer>
            <span>已设 {{ room.bedVoList.length }} / {{ room.bedCount }} 床</span>
            <el-tag v-if="!room.typeStatus" type="info">房型已禁用</el-tag>
            <el-button v-else-if="room.bedVoList.length < room.bedCount" v-hasPermi="['elder:bed:add']"
              link type="primary" icon="Plus" @click="edit('bed', null, room)">新增床位</el-button>
          </footer>
        </article>
      </div>
    </template>

    <CheckInDetail ref="detail" />
    <el-dialog v-model="open" :title="(form.id ? '修改' : '新增') + labels[kind]" width="min(460px, 94vw)"
      append-to-body destroy-on-close :close-on-click-modal="false">
      <el-form ref="editor" :model="form" label-width="90px" @submit.prevent="save">
        <el-form-item v-if="kind === 'floor'" label="楼层名称" prop="name" :rules="required('楼层名称')">
          <el-input v-model.trim="form.name" maxlength="50" placeholder="例如 3 楼" />
        </el-form-item>
        <template v-if="kind === 'room'">
          <el-form-item label="房间编号" prop="code" :rules="required('房间编号')">
            <el-input v-model.trim="form.code" maxlength="32" placeholder="例如 301" />
          </el-form-item>
          <el-form-item label="房型" prop="roomTypeId" :rules="required('房型')">
            <el-select v-model="form.roomTypeId" placeholder="请选择启用的房型" no-data-text="请先新增或启用房型">
              <el-option v-for="type in types" :key="type.id" :value="type.id" :label="type.name + ' · ' + type.bedCount + ' 床'" />
            </el-select>
            <div v-if="selectedType" class="type-summary">
              <image-preview v-if="selectedType.photo && canViewPhoto" :src="selectedType.photo"
                :alt="selectedType.name" :width="125" :height="50" />
              <span>¥{{ selectedType.price.toFixed(2) }} / 床 / 月</span>
            </div>
          </el-form-item>
        </template>
        <el-form-item v-if="kind === 'bed'" label="床位编号" prop="bedNumber" :rules="required('床位编号')">
          <el-input v-model.trim="form.bedNumber" maxlength="50" placeholder="例如 301-1" />
        </el-form-item>
        <el-form-item label="排序号" :prop="sortKey" :rules="required('排序号')">
          <el-input-number v-model="form[sortKey]" :min="0" :max="99999999" :precision="0" controls-position="right" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="open = false" :disabled="saving">取消</el-button>
        <el-button type="primary" @click="save" :loading="saving">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="Floor">
import { computed, getCurrentInstance, onActivated, ref } from 'vue'
import { deleteFacility, getRoomBedList, listFloor, saveFacility } from '@/api/nursing/floor'
import CheckInDetail from '../checkIn/CheckInDetail.vue'
import SmartBeds from './SmartBeds.vue'
import { listAllRoomTypes } from '@/api/nursing/roomType'
import { checkPermi } from '@/utils/permission'

const { proxy } = getCurrentInstance()
const smart = ref(false)
const floors = ref([])
const active = ref()
const rooms = ref([])
const types = ref([])
const loading = ref(false)
const floorsFailed = ref(false)
const roomsFailed = ref(false)
const open = ref(false)
const saving = ref(false)
const kind = ref('floor')
const editor = ref()
const detail = ref()
const form = ref({})
const selectedType = computed(() => types.value.find(type => type.id === form.value.roomTypeId))
const canViewPhoto = computed(() => checkPermi(['elder:roomType:list', 'elder:roomType:query', 'elder:roomType:add', 'elder:roomType:edit']))
const labels = { floor: '楼层', room: '房间', bed: '床位' }
const sortKey = computed(() => kind.value === 'floor' ? 'code' : 'sort')
const floor = computed(() => floors.value.find(item => item.id === active.value))
const roomsReady = computed(() => !!floor.value && !loading.value && !floorsFailed.value && !roomsFailed.value)
const beds = computed(() => rooms.value.flatMap(room => room.bedVoList))
const occupied = computed(() => beds.value.filter(b => b.bedStatus === 1).length)
const available = computed(() => rooms.value.filter(r => r.typeStatus).reduce((total, r) => total + r.bedVoList.length - used(r), 0))
const used = room => room.bedVoList.filter(b => b.bedStatus === 1).length
const rate = (number, total) => total ? Math.round(100 * number / total) + '%' : '—'
const required = label => [{ required: true, message: '请填写' + label, trigger: 'change' }]
let sequence = 0

async function loadFloors() {
  const request = ++sequence
  loading.value = true
  floorsFailed.value = false
  roomsFailed.value = false
  try {
    const { data } = await listFloor()
    if (request !== sequence) return
    floors.value = data
    if (!floor.value) active.value = data[0]?.id
    await loadRooms()
  } catch {
    if (request === sequence) {
      floorsFailed.value = true
      loading.value = false
    }
  }
}

async function loadRooms() {
  const request = ++sequence
  loading.value = true
  roomsFailed.value = false
  rooms.value = []
  try {
    if (!active.value) return
    const { data } = await getRoomBedList(active.value)
    if (request === sequence) rooms.value = data
  } catch {
    if (request === sequence) roomsFailed.value = true
  } finally {
    if (request === sequence) loading.value = false
  }
}

async function edit(target, item, room) {
  kind.value = target
  if (target === 'floor') {
    form.value = { id: item?.id, name: item?.name, code: item?.code ?? floors.value.length + 1 }
  } else if (target === 'room') {
    try {
      types.value = (await listAllRoomTypes()).data
    } catch {
      return
    }
    form.value = {
      id: item?.id, code: item?.code, floorId: active.value, sort: item?.sort ?? rooms.value.length + 1,
      roomTypeId: item?.typeStatus ? item.roomTypeId : undefined
    }
  } else {
    const index = room.bedVoList.length + 1
    form.value = { id: item?.id, roomId: room.id, bedNumber: item?.bedNumber, sort: item?.sort ?? index }
  }
  open.value = true
}

async function save() {
  if (saving.value) return
  saving.value = true
  try {
    if (!await editor.value.validate().catch(() => false)) return
    await saveFacility(kind.value, form.value)
    proxy.$modal.msgSuccess('保存成功')
    open.value = false
    await loadFloors()
  } catch {
    // 留在编辑框，便于更正重复的名称或编号。
  } finally {
    saving.value = false
  }
}

async function remove(target, item) {
  const name = item.name || item.bedNumber || item.code
  try {
    await proxy.$modal.confirm('确认删除' + labels[target] + '“' + name + '”吗？')
    await deleteFacility(target, item.id)
    proxy.$modal.msgSuccess('删除成功')
    await loadFloors()
  } catch {
    // 取消删除时保持当前列表。
  }
}

function modeChanged(value) {
  if (!value) loadFloors()
}

loadFloors()
onActivated(() => {
  if (!smart.value && !loading.value) loadFloors()
})
</script>

<style scoped>
.floor-page { color: var(--qx-ink); font-variant-numeric: tabular-nums; min-height: 230px; }
.page-head, .actions, .floor-nav, .room header, .room footer, .room-meta, .type-summary {
  display: flex; align-items: center; flex-wrap: wrap; gap: 10px;
}
.page-head { gap: 14px 22px; margin-bottom: 18px; }
.page-head h1 { margin: 0; font-size: 23px; font-weight: 600; }
.actions { margin-left: auto; }
.actions .el-button { margin: 0; }
.type-summary { margin-top: 10px; color: var(--qx-muted); }
.floor-overview, .room {
  min-width: 0; background: var(--qx-surface); border: 1px solid var(--qx-border);
  border-radius: 14px; box-shadow: var(--qx-shadow);
}
.floor-overview { margin-bottom: 18px; padding: 8px 20px 20px; }
.floor-nav { border-bottom: 1px solid var(--qx-border); }
.floor-nav .el-tabs { flex: 1 1 180px; min-width: 0; }
.floor-nav :deep(.el-tabs__header) { margin: 0; }
.floor-nav :deep(.el-tabs__nav-wrap::after) { display: none; }
.floor-nav :deep(.el-tabs__item) { height: 46px; }
.floor-actions { margin-left: auto; padding: 6px 0; }
.counts { display: grid; grid-template-columns: repeat(4, 1fr) 1.5fr; margin: 18px 0 0; }
.counts > div + div { padding-left: clamp(16px, 2.5vw, 44px); border-left: 1px solid var(--qx-border); }
.counts dt { color: var(--qx-muted); font-size: 13px; }
.counts dd { margin: 5px 0 0; display: flex; align-items: center; gap: 12px; font-size: 24px; font-weight: 600; }
.available dd { color: var(--qx-accent); }
.occupancy { flex: 1; max-width: 132px; border-radius: 6px; background: var(--el-fill-color); overflow: hidden; }
.occupancy span { display: block; height: 6px; background: var(--el-color-primary); }
.room-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(100%, 330px), 1fr)); gap: 16px; }
.room { display: flex; flex-direction: column; gap: 10px; padding: 18px; }
.room header, .room footer, .room-meta { justify-content: space-between; }
.room h3 { margin: 0; font-size: 20px; overflow-wrap: anywhere; }
.room small { font-size: 14px; font-weight: 400; color: var(--qx-muted); margin-left: 6px; }
.room-meta, .room footer { color: var(--qx-muted); font-size: 13px; }
.room-meta { padding-bottom: 5px; }
.room footer { border-top: 1px solid var(--qx-border); margin-top: auto; padding-top: 12px; min-height: 36px; }
.bed-row {
  display: grid; grid-template-columns: minmax(0, 1fr) auto 78px; align-items: center;
  gap: 10px; border-radius: 9px; padding: 10px 12px; font-size: 14px;
  background: var(--qx-soft);
}
.bed-number { font-weight: 600; overflow-wrap: anywhere; }
.bed-state { display: inline-flex; align-items: center; gap: 6px; color: var(--qx-accent); font-size: 13px; }
.bed-state::before { content: ''; width: 7px; height: 7px; background: currentColor; border-radius: 50%; }
.occupied .bed-state { color: color-mix(in srgb, var(--el-color-warning) 56%, var(--qx-ink)); }
.inactive .bed-state { color: var(--qx-muted); }
.bed-row > :last-child { justify-self: end; }
.bed-row > div { display: flex; justify-content: flex-end; gap: 8px; }
.bed-row .el-button { margin-left: 0; }
@media (max-width: 850px) {
  .actions { margin-left: 0; }
  .counts { grid-template-columns: repeat(4, minmax(0, 1fr)) 1.2fr; }
  .counts > div + div { padding-left: 8px; }
  .counts dd { font-size: 18px; }
  .occupancy { display: none; }
  .floor-overview, .room { padding-inline: 12px; }
}
@media (max-width: 480px) {
  .page-head, .actions { gap: 10px 6px; justify-content: space-between; }
  .actions { width: 100%; }
  .actions .el-button { padding-inline: 8px; }
  .floor-nav { display: block; }
  .counts dt { font-size: 12px; }
  .counts dd { font-size: 16px; }
  .bed-row { padding: 10px 8px; gap: 6px; }
}
</style>
