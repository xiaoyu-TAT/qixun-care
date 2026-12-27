<template>
  <main class="auth-page">
    <section class="account">
      <div class="panel">
        <header class="wordmark">
          <img src="@/assets/logo/qixun.svg" alt="" width="42" height="42" />
          {{ title }}
        </header>
        <h1>{{ heading }}</h1>
        <slot />
      </div>
    </section>
    <div class="garden" aria-hidden="true" />
  </main>
</template>

<script setup>
defineProps({ heading: { type: String, required: true } })
const title = import.meta.env.VITE_APP_TITLE
</script>

<style lang="scss" scoped>
.auth-page {
  display: grid;
  grid-template-columns: minmax(420px, 47%) minmax(0, 1fr);
  min-height: 100%;
  padding: clamp(16px, 2vw, 32px);
  background: var(--qx-surface);
  color: var(--qx-ink);
}
.garden {
  background: #edf7e9 url('@/assets/images/qixun-garden.webp') 52% 82% / cover no-repeat;
  border-radius: 16px;
}
html.dark .garden { filter: brightness(.76) saturate(.86); }
.account {
  display: grid;
  place-items: center;
  padding: clamp(24px, 5vh, 64px) 9%;
}
.panel { width: min(100%, 380px); min-width: 0; }
.wordmark {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: clamp(18px, 1.5vw, 22px);
  font-weight: 650;
  letter-spacing: .04em;
}
h1 {
  margin: clamp(38px, 6vh, 64px) 0 30px;
  font-size: 30px;
  font-weight: 650;
  line-height: 1.25;
}
:deep(.el-form-item) { margin-bottom: 22px; }
:deep(.el-form-item__label) { color: var(--qx-ink); font-weight: 500; padding: 0; }
:deep(.el-input__wrapper) {
  min-height: 48px;
  padding: 0 15px;
  border-radius: 10px;
  font-size: 15px;
  background: var(--qx-canvas);
  &.is-focus { background: var(--qx-surface); }
  .input-icon { margin-right: 10px; width: 17px; height: 17px; color: var(--qx-muted); }
}
:deep(.captcha .el-form-item__content) {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 118px;
  gap: 12px;
}
:deep(.login-code) {
  overflow: hidden;
  height: 48px;
  padding: 0;
  cursor: pointer;
  background: white;
  color: #08756b;
  border-radius: 10px;
  border: 1px solid var(--el-border-color);
  img { display: block; width: 100%; height: 100%; object-fit: contain; }
  &:hover { border-color: var(--qx-accent); }
}
:deep(.remember) { margin: -7px 0 18px; color: var(--el-text-color-regular); }
:deep(.el-button) {
  width: 100%;
  min-height: 48px;
  border-radius: 10px;
  font-size: 16px;
  font-weight: 600;
  box-shadow: 0 4px 12px rgba(8, 117, 107, .13);
}
:deep(.link-type) {
  display: block;
  width: fit-content;
  text-align: center;
  margin: 22px auto 0;
  color: var(--qx-accent);
  font-size: 14px;
}
:deep(.login-code:focus-visible), :deep(.link-type:focus-visible) {
  outline: 2px solid var(--qx-accent);
  outline-offset: 3px;
}
@media (max-height: 820px) {
  .account { padding-block: 16px; }
  h1 { margin: 30px 0 24px; }
}
@media (max-width: 840px) {
  .auth-page {
    grid-template-columns: minmax(0, 1fr);
    grid-template-rows: auto 1fr;
    padding: 14px;
  }
  .garden {
    grid-row: 1;
    min-height: clamp(128px, 29vw, 215px);
    background-position: center 72%;
    border-radius: 14px;
  }
  .account { align-items: start; padding: 28px 4% 20px; }
  .wordmark { gap: 9px; font-size: 18px; }
  .wordmark img { width: 33px; height: 33px; }
  h1 { margin: 26px 0 22px; font-size: 25px; }
  :deep(.captcha .el-form-item__content) { grid-template-columns: minmax(0, 1fr) 104px; gap: 8px; }
}
@media (max-height: 710px), (max-width: 840px) and (max-height: 840px) {
  .account { padding-block: 16px; }
  h1 { margin: 20px 0 16px; font-size: 25px; }
  :deep(.el-form-item) { margin-bottom: 19px; }
  :deep(.el-input__wrapper), :deep(.login-code) { min-height: 44px; height: 44px; }
  :deep(.remember) { margin-bottom: 12px; }
  :deep(.link-type) { margin-top: 16px; }
}
@media (max-width: 840px) and (max-height: 660px) {
  .garden { display: none; }
}
</style>
