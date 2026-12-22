<template>
  <el-dialog v-model="visible" title="入住详情" width="min(940px, 95vw)" top="5vh" append-to-body
    destroy-on-close @closed="record = null">
    <div v-if="record" class="detail">
      <section>
        <h3>基本信息</h3>
        <dl>
          <div><dt>老人姓名</dt><dd>{{ elder.name }}</dd></div>
          <div><dt>身份证号</dt><dd>{{ elder.idCardNo }}</dd></div>
          <div><dt>性别</dt><dd>{{ elder.sex === 1 ? '男' : '女' }}</dd></div>
          <div><dt>出生日期</dt><dd>{{ elder.birthday }}</dd></div>
          <div><dt>年龄</dt><dd>{{ elder.age }} 岁</dd></div>
          <div><dt>联系方式</dt><dd>{{ elder.phone }}</dd></div>
          <div class="wide"><dt>家庭住址</dt><dd>{{ elder.address }}</dd></div>
          <div v-for="photo in presentPhotos" :key="photo.field">
            <dt>{{ photo.title }}</dt>
            <dd><image-preview :src="elder[photo.field]" :width="88" :height="74" /></dd>
          </div>
        </dl>
      </section>
      <section v-if="record.elderFamilyVoList.length">
        <h3>家属信息</h3>
        <el-table :data="record.elderFamilyVoList">
          <el-table-column label="家属姓名" prop="name" />
          <el-table-column label="与老人关系"><template #default="{ row }">{{ kinships[row.kinship] }}</template></el-table-column>
          <el-table-column label="联系方式" prop="phone" />
        </el-table>
      </section>
      <section>
        <h3>入住配置</h3>
        <dl>
          <div><dt>护理等级</dt><dd>{{ config.nursingLevelName }}</dd></div>
          <div><dt>入住床位</dt><dd>{{ config.bedNumber }}</dd></div>
          <div class="wide"><dt>入住期限</dt><dd>{{ config.startDate }} 至 {{ config.endDate }}</dd></div>
          <div class="wide"><dt>费用期限</dt><dd>{{ config.feeStartDate }} 至 {{ config.feeEndDate }}</dd></div>
          <div v-for="fee in fees" :key="fee.field">
            <dt>{{ fee.title }}</dt><dd>{{ currency(config[fee.field]) }}{{ fee.field === 'deposit' ? '' : ' / 月' }}</dd>
          </div>
        </dl>
      </section>
      <section>
        <h3>签约办理</h3>
        <dl>
          <div><dt>合同名称</dt><dd>{{ contract.contractName }}</dd></div>
          <div><dt>合同编号</dt><dd>{{ contract.contractNumber }}</dd></div>
          <div><dt>签约时间</dt><dd>{{ contract.signDate }}</dd></div>
          <div><dt>丙方姓名</dt><dd>{{ contract.thirdPartyName }}</dd></div>
          <div><dt>丙方电话</dt><dd>{{ contract.thirdPartyPhone }}</dd></div>
          <div v-if="contract.agreementPath"><dt>合同文件</dt>
            <dd><el-button type="primary" link icon="Download" @click="downloadAttachment(contract.agreementPath)">下载合同</el-button></dd>
          </div>
        </dl>
      </section>
    </div>
    <template #footer><el-button type="primary" @click="visible = false">关闭</el-button></template>
  </el-dialog>
</template>

<script setup>
import { computed, onDeactivated, ref } from 'vue'
import { getCheckInInfo, getOccupiedBed } from '@/api/nursing/checkIn'
import { downloadAttachment } from '@/utils/attachments'
import { currency, fees, kinships, photos } from './fields'

const record = ref(null)
const visible = ref(false)
const elder = computed(() => record.value.checkInElderVo)
const presentPhotos = computed(() => photos.filter(p => elder.value[p.field]))
const config = computed(() => record.value.checkInConfigVo)
const contract = computed(() => record.value.contract)
let sequence = 0

async function show(request) {
  const ticket = ++sequence
  try {
    const { data } = await request
    if (sequence !== ticket) return
    record.value = data
    visible.value = true
  } catch {
    // 请求失败时不显示旧住户信息。
    if (sequence === ticket) record.value = null
  }
}

onDeactivated(() => {
  sequence++
  visible.value = false
  record.value = null
})

defineExpose({
  open: id => show(getCheckInInfo(id)),
  openBed: bedId => show(getOccupiedBed(bedId))
})
</script>

<style scoped>
.detail { max-height: 69vh; overflow-y: auto; padding-right: 12px; }
section { margin-bottom: 20px; }
h3 { padding-left: 10px; margin: 0 0 14px; border-left: 3px solid var(--el-color-primary); color: #233e44; }
dl { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(240px, 100%), 1fr)); gap: 18px; margin: 0; }
dt { color: #677882; font-size: 13px; }
dd { margin: 5px 0 0; color: #21353e; overflow-wrap: anywhere; }
.wide { grid-column: 1 / -1; }
</style>
