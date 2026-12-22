<template>
  <section v-if="readonly">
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
  <div v-else class="form-grid dual basic">
    <p class="full note">学习环境请使用模拟资料。照片支持 PNG、JPG、JPEG，每张限 2 MB。</p>
    <el-form-item label="老人姓名" prop="elder.name" :rules="required('老人姓名')">
      <el-input :model-value="elder.name" placeholder="请输入老人姓名" maxlength="50"
        @update:model-value="set('name', $event.trim())" />
    </el-form-item>
    <el-form-item label="身份证号" prop="elder.idCardNo" :rules="cardRule">
      <el-input :model-value="elder.idCardNo" placeholder="请输入18位身份证号" maxlength="18" autocomplete="off"
        @update:model-value="set('idCardNo', $event.trim())" @blur="fillBirthday" />
    </el-form-item>
    <el-form-item label="出生日期" prop="elder.birthday" :rules="required('出生日期')">
      <el-date-picker :model-value="elder.birthday" type="date" value-format="YYYY-MM-DD" placeholder="请选择出生日期"
        :disabled-date="date => date > new Date()" @update:model-value="set('birthday', $event)" />
    </el-form-item>
    <el-form-item label="年龄">
      <el-input :model-value="age" placeholder="根据生日计算" readonly><template #append>岁</template></el-input>
    </el-form-item>
    <el-form-item label="性别" prop="elder.sex" :rules="required('性别')">
      <el-radio-group :model-value="elder.sex" @update:model-value="set('sex', $event)">
        <el-radio :value="1">男</el-radio><el-radio :value="0">女</el-radio>
      </el-radio-group>
    </el-form-item>
    <el-form-item label="联系方式" prop="elder.phone" :rules="phoneRule">
      <el-input :model-value="elder.phone" placeholder="请输入联系电话" maxlength="20"
        @update:model-value="set('phone', $event.trim())" />
    </el-form-item>
    <el-form-item label="家庭住址" prop="elder.address" :rules="required('家庭住址')">
      <el-input :model-value="elder.address" type="textarea" :rows="4" placeholder="请输入家庭住址" maxlength="255"
        show-word-limit @update:model-value="set('address', $event.trim())" />
    </el-form-item>
    <el-form-item v-for="photo in photos" :key="photo.field" :label="photo.title">
      <image-upload :model-value="elder[photo.field]" :limit="1" :file-size="2" :is-show-tip="false" :data="{ category: photo.category }"
        @update:model-value="set(photo.field, $event)" />
    </el-form-item>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { phoneRule, photos, required } from '../fields'

defineProps({ readonly: Boolean, age: Number })
const elder = defineModel({ type: Object, required: true })
const presentPhotos = computed(() => photos.filter(p => elder.value[p.field]))
const cardRule = [...required('身份证号'), { pattern: /^\d{17}[\dXx]$/, message: '请输入18位身份证号', trigger: 'blur' }]

function set(key, value) {
  elder.value = { ...elder.value, [key]: value }
}

function fillBirthday() {
  const card = elder.value.idCardNo
  if (elder.value.birthday || !cardRule[1].pattern.test(card)) return
  const value = [card.slice(6, 10), card.slice(10, 12), card.slice(12, 14)].join('-')
  const date = new Date(value)
  if (date <= new Date() && date.toISOString().slice(0, 10) === value) set('birthday', value)
}
</script>

<style scoped>
.basic :deep(.el-upload--picture-card), .basic :deep(.el-upload-list__item) {
  width: 96px;
  height: 96px;
}
</style>
