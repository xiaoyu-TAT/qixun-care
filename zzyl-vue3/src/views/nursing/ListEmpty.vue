<template>
  <span v-if="!loading" class="list-empty" role="status">
    <template v-if="failed">
      加载失败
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

<style scoped>
.list-empty {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  padding: 34px 0;
  line-height: 1.6;
  color: var(--qx-muted);
}
</style>
