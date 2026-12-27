<template>
  <section v-if="readonly">
    <h3>基本信息</h3>
    <dl>
      <div class="resident">
        <dt>长者姓名</dt>
        <dd>{{ elder.name }}</dd>
        <dd v-if="elder.image" class="portrait">
          <image-preview :src="elder.image" :alt="elder.name + '的照片'" :width="72" :height="72" />
        </dd>
      </div>
      <div><dt>身份证号</dt><dd>{{ elder.idCardNo }}</dd></div>
      <div><dt>性别</dt><dd>{{ elder.sex === 1 ? '男' : '女' }}</dd></div>
      <div v-if="elder.birthday"><dt>出生日期</dt><dd>{{ elder.birthday }}</dd></div>
      <div><dt>年龄</dt><dd>{{ elder.age }} 岁</dd></div>
      <div><dt>联系方式</dt><dd>{{ elder.phone }}</dd></div>
      <div v-if="elder.address" class="wide"><dt>家庭住址</dt><dd>{{ elder.address }}</dd></div>
      <div v-for="photo in identityPhotos" :key="photo.field">
        <dt>{{ photo.title }}</dt>
        <dd>
          <image-preview class="document-preview" :src="elder[photo.field]" :alt="photo.title"
            fit="contain" width="min(205px, 100%)" :height="135" />
        </dd>
      </div>
    </dl>
  </section>
  <div v-else class="form-grid dual basic">
    <p class="full note">请使用脱敏资料，勿录入真实身份信息。</p>
    <el-form-item label="长者姓名" prop="elder.name" :rules="required('长者姓名')">
      <el-input :model-value="elder.name" placeholder="请输入长者姓名" maxlength="50"
        @update:model-value="set('name', $event.trim())" />
    </el-form-item>
    <el-form-item label="身份证号" prop="elder.idCardNo" :rules="cardRule">
      <el-input :model-value="elder.idCardNo" placeholder="18 位身份证号" maxlength="18" autocomplete="off"
        @update:model-value="elder = changeIdCard(elder, $event, manualBirthday)" />
    </el-form-item>
    <el-form-item label="出生日期" prop="elder.birthday" :rules="required('出生日期')">
      <el-date-picker :model-value="elder.birthday" type="date" value-format="YYYY-MM-DD" placeholder="请选择出生日期"
        :disabled-date="date => date > new Date()" @update:model-value="selectBirthday" />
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
    <el-form-item class="full" label="家庭住址" prop="elder.address" :rules="required('家庭住址')">
      <el-input :model-value="elder.address" type="textarea" :rows="2" placeholder="详细地址" maxlength="255"
        show-word-limit @update:model-value="set('address', $event.trim())" />
    </el-form-item>
    <div class="full">
      <h3 class="section-title">照片与证件</h3>
      <p class="note">支持 PNG、JPG 和 JPEG 格式，每张不超过 2 MB。</p>
      <div class="photos">
        <el-form-item v-for="photo in photos" :key="photo.field" :label="photo.title">
          <image-upload :model-value="elder[photo.field]" :limit="1" :file-size="2" :is-show-tip="false" :data="{ category: photo.category }"
            @update:model-value="set(photo.field, $event)" />
        </el-form-item>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { changeIdCard, idCardPattern, phoneRule, photos, required } from '../fields'

defineProps({ readonly: Boolean, age: Number })
const elder = defineModel({ type: Object, required: true })
const manualBirthday = defineModel('manualBirthday', { type: Boolean })
const identityPhotos = computed(() => photos.filter(p => p.category === 'identity' && elder.value[p.field]))
const cardRule = [...required('身份证号'), { pattern: idCardPattern, message: '请输入 18 位身份证号', trigger: 'blur' }]

function set(key, value) {
  elder.value = { ...elder.value, [key]: value }
}

function selectBirthday(value) {
  manualBirthday.value = Boolean(value)
  set('birthday', value)
}
</script>

<style scoped>
.resident { display: grid; grid-template-columns: auto 1fr; grid-template-rows: auto 1fr; }
.resident dt, .resident dd { grid-column: 2; }
.resident .portrait { grid-column: 1; grid-row: 1 / 3; margin: 0 14px 0 0; line-height: 0; }
.photos { display: grid; gap: 0 20px; grid-template-columns: repeat(auto-fit, minmax(116px, 1fr)); }
.basic :deep(.el-upload--picture-card), .basic :deep(.el-upload-list__item) {
  width: 96px;
  height: 96px;
}
</style>
