<template>
  <div v-loading="loading" class="embedded-page">
    <iframe :src="url" :title="$route.meta.title" scrolling="auto" />
  </div>
</template>

<script setup>
const props = defineProps({
  src: {
    type: String,
    required: true
  }
})

const loading = ref(true)
const url = computed(() => props.src)

onMounted(() => {
  setTimeout(() => {
    loading.value = false
  }, 300)
})
</script>
