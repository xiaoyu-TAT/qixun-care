<template>
  <span v-if="!loading" role="status">
    <template v-if="failed">
      加载失败，请稍后重试。
      <el-button type="primary" link @click="$emit('retry')">重新加载</el-button>
    </template>
    <template v-else>{{ description }}</template>
  </span>
</template>

<script setup>
defineProps({
  loading: Boolean,
  failed: Boolean,
  description: { type: String, required: true }
})
defineEmits(['retry'])
</script>
