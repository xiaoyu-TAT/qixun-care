<template>
  <section v-if="readonly">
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
  <div v-else class="form-grid dual">
    <el-form-item label="合同名称" prop="contract.contractName" :rules="required('合同名称')">
      <el-input :model-value="contract.contractName"
        @update:model-value="set('contractName', $event.trim())" maxlength="100" placeholder="请输入合同名称" />
    </el-form-item>
    <el-form-item label="签约时间" prop="contract.signDate" :rules="required('签约时间')">
      <el-date-picker :model-value="contract.signDate"
        @update:model-value="set('signDate', $event)" type="datetime" value-format="YYYY-MM-DD HH:mm:ss"
        placeholder="请选择签约时间" />
    </el-form-item>
    <el-form-item label="丙方姓名" prop="contract.thirdPartyName" :rules="required('丙方姓名')">
      <el-input :model-value="contract.thirdPartyName"
        @update:model-value="set('thirdPartyName', $event.trim())" maxlength="50" placeholder="请输入丙方姓名" />
    </el-form-item>
    <el-form-item label="丙方电话" prop="contract.thirdPartyPhone" :rules="phoneRule">
      <el-input :model-value="contract.thirdPartyPhone"
        @update:model-value="set('thirdPartyPhone', $event.trim())" maxlength="20" placeholder="请输入丙方电话" />
    </el-form-item>
    <el-form-item class="full" label="合同文件" prop="contract.agreementPath" :rules="required('合同文件')">
      <file-upload :model-value="contract.agreementPath"
        @update:model-value="set('agreementPath', $event)" :limit="1" :file-type="['pdf','jpg','jpeg','png','doc','docx']"
        :data="{ category: 'contract' }" />
    </el-form-item>
  </div>
</template>

<script setup>
import { downloadAttachment } from '@/utils/attachments'
import { phoneRule, required } from '../fields'

defineProps({ readonly: Boolean })
const contract = defineModel({ type: Object, required: true })

function set(key, value) {
  contract.value = { ...contract.value, [key]: value }
}
</script>
