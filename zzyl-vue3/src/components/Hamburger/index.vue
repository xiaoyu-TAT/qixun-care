<template>
  <button type="button" :aria-expanded="isActive" :aria-label="isActive ? '收起菜单' : '展开菜单'" @click="toggleClick">
    <el-icon :size="20"><Fold v-if="isActive" /><Expand v-else /></el-icon>
  </button>
</template>

<script setup>
defineProps({
  isActive: {
    type: Boolean,
    default: false
  }
})

const emit = defineEmits()
const toggleClick = () => {
  emit('toggleClick')
}
</script>
