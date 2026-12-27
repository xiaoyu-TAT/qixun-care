<template>
  <main class="status-page">
    <div class="message">
      <img src="@/assets/logo/qixun.svg" alt="栖巡" width="50" height="50" />
      <h1>{{ heading }}</h1>
      <p>{{ hint }}</p>
      <nav>
        <slot />
        <router-link to="/index">返回首页</router-link>
      </nav>
    </div>
  </main>
</template>

<script setup>
defineProps({ heading: String, hint: String })
</script>

<style scoped>
.status-page { display: grid; place-items: center; min-height: 100%; padding: 20px; }
.message { width: min(100%, 470px); text-align: center; }
h1 { font-size: 26px; color: var(--qx-ink); margin: 24px 0 12px; }
p { color: var(--qx-muted); line-height: 1.7; margin: 0; }
nav { margin-top: 28px; display: flex; justify-content: center; align-items: center; gap: 12px; }
a { padding: 0 20px; line-height: 40px; border-radius: 8px; font-size: 14px; color: white; background: var(--el-color-primary); }
a:hover { background: var(--el-color-primary-dark-2); }
</style>
