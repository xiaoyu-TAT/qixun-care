<template>
  <main class="status-page" :data-code="code">
    <header>
      <img src="@/assets/logo/horizon.svg" alt="" width="39" height="39" />
      {{ title }}
    </header>
    <div class="message">
      <div class="code">{{ code }}</div>
      <h1>{{ heading }}</h1>
      <p>{{ hint }}</p>
      <nav aria-label="返回">
        <slot />
        <router-link to="/index">
          返回首页
          <svg width="28" height="14" aria-hidden="true" viewBox="0 0 34 16" fill="none">
            <path d="M1 8H32L25 1M32 8L25 15" stroke="currentColor" stroke-width="1.4" />
          </svg>
        </router-link>
      </nav>
    </div>
  </main>
</template>

<script setup>
defineProps({ code: String, heading: String, hint: String })
const title = import.meta.env.VITE_APP_TITLE
</script>

<style scoped>
.status-page {
  --panorama: max(100%, 185svh);
  --frame: 50%;
  position: relative;
  isolation: isolate;
  overflow: clip;
  display: flex;
  flex-direction: column;
  min-height: 100%;
  background: linear-gradient(var(--paper) 24%, color-mix(in srgb, #e59e6a 14%, var(--paper)));
}
.status-page[data-code="404"] { --frame: 99.7%; }
.status-page::before {
  content: "";
  position: absolute;
  z-index: -1;
  bottom: 0;
  left: 74%;
  transform: translateX(-74%);
  width: var(--panorama);
  aspect-ratio: 1 / .21875;
  background: url("@/assets/images/dusk-scenes.webp") center var(--frame) / 100% auto no-repeat;
  mask-image: linear-gradient(transparent, black 45%);
}
html.dark .status-page::before { filter: brightness(.65) saturate(.84); }
header {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: clamp(26px, 4.5vh, 64px) 4vw;
  font: 700 21px var(--serif);
  letter-spacing: .09em;
}
.message {
  margin: auto 12vw;
  padding-block: 20px max(130px, 20svh);
}
.code {
  margin-left: -.03em;
  color: var(--brand);
  font: 400 clamp(88px, min(11vw, 16svh), 182px)/.85 var(--numerals);
  letter-spacing: -.045em;
}
h1 {
  margin: 26px 0 12px;
  font: 700 clamp(28px, 2.55vw, 44px)/1.3 var(--serif);
  letter-spacing: .07em;
}
p { color: var(--secondary); font-size: 16px; line-height: 1.75; margin: 0; }
nav { margin-top: 32px; display: flex; flex-wrap: wrap; align-items: center; gap: 14px; }
nav :deep(.el-button), nav a {
  height: 46px;
  padding: 0 20px;
  font-size: 15px;
  letter-spacing: .06em;
  border-radius: 6px;
}
nav a {
  display: inline-flex;
  gap: 24px;
  align-items: center;
  color: white;
  background: var(--el-color-primary);
}
nav a:hover { background: var(--el-color-primary-dark-2); }
nav a:focus-visible { outline-offset: 3px; }
@media (prefers-reduced-motion: no-preference) {
  a svg { transition: transform .25s ease; }
  a:hover svg { transform: translateX(4px); }
}
@media (min-aspect-ratio: 21 / 9) {
  .status-page::before {
    mask-image: linear-gradient(transparent, black 45%), linear-gradient(90deg, transparent 16%, black 66%);
    mask-composite: intersect;
  }
}
@media (max-aspect-ratio: 1 / 1) {
  .status-page { --panorama: max(160%, 145svh); }
  .status-page::before { left: 60%; }
  .message { margin-inline: 8vw; padding-bottom: 29svh; }
}
@media (max-width: 600px) {
  header { font-size: 16px; gap: 7px; padding: 18px 5.8vw; }
  header img { width: 29px; height: 29px; }
  h1 { margin-top: 22px; font-size: 25px; }
  p { font-size: 14px; }
  nav { gap: 10px; margin-top: 25px; }
  nav :deep(.el-button), nav a { padding-inline: 14px; font-size: 14px; }
  nav a { gap: 14px; }
}
</style>
