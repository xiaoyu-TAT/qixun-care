<template>
  <header class="folio-head" :data-scene="scene">
    <h1>{{ title }}<span class="seal" aria-hidden="true">栖巡</span></h1>
    <slot />
  </header>
</template>

<script setup>
defineProps({
  title: { type: String, required: true },
  scene: { type: String, default: 'reeds' }
})
</script>
