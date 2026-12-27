<template>
  <button type="button" :title="label" :aria-label="label" @click="toggle">
    <svg-icon :icon-class="isFullscreen ? 'exit-fullscreen' : 'fullscreen'" />
  </button>
</template>

<script setup>
import { useFullscreen } from '@vueuse/core'

const { isFullscreen, toggle } = useFullscreen()
const label = computed(() => isFullscreen.value ? '退出全屏' : '全屏显示')
</script>
