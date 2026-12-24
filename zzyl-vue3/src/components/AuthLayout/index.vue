<template>
  <main class="auth-page">
    <header class="garden">
      <div class="wordmark">
        <img src="@/assets/logo/qixun.svg" alt="" width="46" height="46" />
        <div>栖巡<small lang="en">QIXUN CARE</small></div>
      </div>
      <div class="intro">
        <h1>从入住到日常照护</h1>
        <p>安排床位与护理计划，跟进长者健康与设备告警。</p>
      </div>
    </header>
    <section class="account">
      <div class="panel">
        <p class="platform">{{ title }}</p>
        <h2>{{ heading }}</h2>
        <slot />
      </div>
    </section>
  </main>
</template>

<script setup>
defineProps({ heading: { type: String, required: true } })
const title = import.meta.env.VITE_APP_TITLE
</script>

<style lang="scss" scoped>
.auth-page {
  display: grid;
  grid-template-columns: min(54%, 100vh) minmax(0, 1fr);
  min-height: 100%;
  background: var(--el-bg-color);
}
.garden {
  padding: clamp(36px, 6vh, 74px) 10%;
  background: #edf7e9 url('@/assets/images/qixun-garden.webp') center bottom / cover no-repeat;
  color: #0d534c;
}
.wordmark {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 26px;
  font-weight: 700;
  line-height: 1.2;
  letter-spacing: .12em;
  small { display: block; font-size: 10px; letter-spacing: .17em; margin-top: 3px; }
}
.intro {
  margin-top: clamp(38px, 8vh, 124px);
  h1 { font-size: clamp(30px, 3vw, 58px); color: inherit; letter-spacing: .05em; margin: 0; font-weight: 650; }
  p { font-size: clamp(14px, 1.15vw, 21px); color: #42655e; margin: 16px 0 0; line-height: 1.7; }
}
.account { display: grid; justify-items: center; align-items: center; padding: 48px 10%; }
.panel { width: min(100%, 380px); min-width: 0; }
.platform {
  display: flex; align-items: center; gap: 10px; color: var(--el-text-color-regular);
  margin: 0; font-size: 15px; letter-spacing: .08em;
  &::before { content: ''; width: 22px; height: 3px; background: #e9a446; }
}
h2 { margin: 12px 0 36px; font-size: 32px; font-weight: 650; color: var(--el-text-color-primary); }
:deep(.el-form-item) { margin-bottom: 23px; }
:deep(.el-form-item__label) { color: var(--el-text-color-regular); font-weight: 500; padding: 0; }
:deep(.el-input__wrapper) {
  min-height: 48px; padding: 0 15px; border-radius: 9px; font-size: 15px;
  .input-icon { margin-right: 10px; width: 17px; height: 17px; color: var(--el-color-primary); }
}
:deep(.captcha .el-form-item__content) {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 116px;
  gap: 12px;
}
:deep(.login-code) {
  overflow: hidden; height: 48px; padding: 0; cursor: pointer;
  background: white; border-radius: 9px; border: 1px solid var(--el-border-color);
  img { width: 100%; height: 100%; object-fit: contain; }
}
:deep(.remember) { margin: -6px 0 18px; color: var(--el-text-color-regular); }
:deep(.el-button) { width: 100%; min-height: 48px; border-radius: 9px; font-size: 16px; }
:deep(.link-type) { display: block; text-align: center; margin-top: 24px; color: var(--el-color-primary); font-size: 14px; }
@media (max-height: 680px) {
  .intro { margin-top: 32px; }
  .account { padding-block: 26px; }
}
@media (max-width: 840px) {
  .auth-page { grid-template-columns: 100%; grid-template-rows: auto 1fr; }
  .garden {
    padding: 24px 7%;
    min-height: clamp(144px, 34vw, 226px);
    background-position: right 91%;
    background-image: linear-gradient(to right, #edf7e9 42%, transparent 63%), url('@/assets/images/qixun-garden.webp');
    background-size: 100% 100%, max(62%, 232px) auto;
    display: flex; align-items: center;
  }
  .intro { display: none; }
  .account { align-items: start; padding: 32px 7% 40px; }
  h2 { margin: 10px 0 24px; font-size: 27px; }
  :deep(.captcha .el-form-item__content) { grid-template-columns: minmax(0, 1fr) 102px; gap: 8px; }
}
@media (max-width: 840px) and (max-height: 790px) {
  .garden { min-height: 120px; }
  .account { padding-block: 22px; }
  h2 { margin: 8px 0 18px; }
  :deep(.el-form-item) { margin-bottom: 20px; }
  :deep(.el-input__wrapper), :deep(.login-code) { min-height: 44px; height: 44px; }
  :deep(.link-type) { margin-top: 16px; }
}
</style>
