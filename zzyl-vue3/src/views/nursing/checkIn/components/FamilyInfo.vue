<template>
  <section v-if="readonly">
    <h3>家属信息</h3>
    <el-table :data="family">
      <el-table-column label="家属姓名" prop="name" />
      <el-table-column label="与长者关系"><template #default="{ row }">{{ kinships[row.kinship] }}</template></el-table-column>
      <el-table-column label="联系方式" prop="phone" />
    </el-table>
  </section>
  <div v-else>
    <div v-for="(member, index) in family" :key="member.key" class="family-line">
      <el-form-item label="家属姓名" :prop="'family.' + index + '.name'" :rules="required('家属姓名')">
        <el-input :model-value="member.name"
          @update:model-value="update(index, 'name', $event.trim())" maxlength="50" placeholder="请输入家属姓名" />
      </el-form-item>
      <el-form-item label="与长者关系" :prop="'family.' + index + '.kinship'" :rules="required('与长者关系')">
        <el-select :model-value="member.kinship" @update:model-value="update(index, 'kinship', $event)" placeholder="请选择关系">
          <el-option v-for="(text, i) in kinships" :key="text" :label="text" :value="String(i)" />
        </el-select>
      </el-form-item>
      <el-form-item label="联系方式" :prop="'family.' + index + '.phone'" :rules="phoneRule">
        <el-input :model-value="member.phone"
          @update:model-value="update(index, 'phone', $event.trim())" maxlength="20" placeholder="请输入家属电话" />
      </el-form-item>
      <el-form-item><el-button link type="danger" icon="Delete" @click="remove(index)">移除</el-button></el-form-item>
    </div>
    <div :class="{ 'family-empty': !family.length }">
      <p v-if="!family.length" class="note">家属信息可选，可添加多位家属或跳过此步。</p>
      <el-button plain icon="Plus" type="primary" @click="addMember">添加家属</el-button>
    </div>
  </div>
</template>

<script setup>
import { kinships, phoneRule, required } from '../fields'

defineProps({ readonly: Boolean })
const family = defineModel({ type: Array, required: true })

function addMember() {
  const key = (family.value.at(-1)?.key || 0) + 1
  family.value = [...family.value, { key, name: '', kinship: '', phone: '' }]
}

function update(index, field, value) {
  family.value = family.value.map((item, i) => i === index ? { ...item, [field]: value } : item)
}

function remove(index) {
  family.value = family.value.filter((item, i) => i !== index)
}
</script>

<style scoped>
.family-empty { border: 1px dashed var(--el-border-color); padding: 48px 16px; border-radius: 12px; text-align: center; }
.family-line { display: grid; gap: 0 20px; grid-template-columns: repeat(3, minmax(0, 1fr)) auto; align-items: end; }
.family-line + .family-line { border-top: 1px solid var(--qx-border); padding-top: 16px; }
@media (max-width: 760px) {
  .family-line { grid-template-columns: 1fr; }
}
</style>
