<template>
  <main class="auth-page folio-login">
    <div class="landscape">
      <header>
        <img src="@/assets/logo/horizon.svg" alt="" width="39" height="39" />
        {{ title }}
      </header>
      <figure>
        <blockquote aria-label="老骥伏枥，志在千里">
          <span>老骥伏枥</span>
          <span>志在千里</span>
        </blockquote>
        <figcaption>曹操 · 龟虽寿<span class="seal" aria-hidden="true">栖巡</span></figcaption>
      </figure>
    </div>
    <section class="account">
      <div class="form-wrap">
        <h1>{{ heading }}</h1>
        <slot />
      </div>
    </section>
  </main>
</template>

<script setup>
import '@/views/folio.scss'

defineProps({ heading: { type: String, required: true } })
const title = import.meta.env.VITE_APP_TITLE
</script>

<style scoped>
@font-face {
  font-family: "Zhi Mang Xing";
  src: url("@/assets/fonts/zhi-mang-xing-verse.woff2") format("woff2");
  font-display: swap;
}
.auth-page {
  --mist: #fffaf2;
  --el-text-color-placeholder: #82746a;
  display: grid;
  grid-template-columns: minmax(0, 1fr) clamp(448px, 38vw, 720px);
  min-height: 100%;
  background:
    linear-gradient(90deg, transparent 45%, color-mix(in srgb, var(--mist) 88%, transparent) 70%, var(--mist) 94%),
    #eed6c4 url("@/assets/images/evening-pasture.webp") 20% 57% / cover no-repeat;
}
html.dark .auth-page { --mist: #2b211d; --el-text-color-placeholder: #c1b5ad; }
.landscape { color: #492e23; position: relative; }
header {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: clamp(26px, 4.5vh, 64px) 4vw;
  font: 700 21px var(--serif);
  letter-spacing: .09em;
}
figure {
  position: absolute;
  top: 17%;
  left: 50%;
  transform: translateX(-50%);
  display: flex;
  align-items: flex-end;
  flex-direction: row-reverse;
  margin: 0;
  gap: .65em;
  font-size: clamp(36px, min(3.85vw, 5.75vh), 80px);
}
blockquote, figcaption { writing-mode: vertical-rl; margin: 0; }
blockquote {
  --blockquote-bg: transparent;
  --blockquote-text: #432923;
  font: 400 1em/1.4 "Zhi Mang Xing", "Kaiti SC", KaiTi, var(--serif);
  letter-spacing: .155em;
  color: var(--blockquote-text);
}
blockquote span { display: block; white-space: nowrap; }
blockquote span + span { padding-top: .72em; }
figcaption {
  display: flex;
  align-items: center;
  gap: 13px;
  font: 500 clamp(13px, 1.05vw, 18px)/1 var(--serif);
  letter-spacing: .16em;
  white-space: nowrap;
  padding-bottom: .85em;
}
.seal {
  font: 700 .85em/1.25 var(--serif);
  letter-spacing: .1em;
  color: #fff3df;
  padding: 3px 1px;
  border-radius: 3px 2px 4px 2px;
  background: #a03923;
  box-shadow: inset 0 0 0 1px #a03923, inset 0 0 0 2px #ffcb994d;
}
.account { display: grid; place-items: center; padding-block: 44px; }
.form-wrap { width: min(69%, 400px); }
h1 {
  margin: 0 0 clamp(28px, 4.5vh, 52px);
  font: 700 clamp(30px, 2.3vw, 40px)/1.3 var(--serif);
  letter-spacing: .09em;
}
@media (max-height: 760px) {
  .account { padding-block: 24px; }
  h1 { margin-bottom: 24px; }
}
@media (max-width: 1120px) {
  .auth-page { grid-template-columns: minmax(0, 1fr) 41%; background-position-x: 0, 32%; }
  .form-wrap { width: 78%; }
}
@media (max-width: 790px), (max-aspect-ratio: 3 / 4) {
  .auth-page { display: flex; flex-direction: column; background: var(--paper); }
  .landscape {
    height: clamp(178px, 29svh, 380px);
    background: #eed6c4 url("@/assets/images/evening-pasture.webp") 24% 68% / cover;
  }
  header { font-size: 16px; gap: 7px; padding: 18px 5.8vw; }
  header img { width: 29px; height: 29px; }
  figure { top: 12%; left: auto; right: 9%; transform: none; font-size: clamp(22px, min(3.2svh, 7.8vw), 40px); gap: .45em; }
  figcaption { font-size: 11px; gap: 8px; }
  .account { flex: 1; padding: 28px 0; }
  .form-wrap { width: min(86%, 420px); }
  h1 { font-size: 26px; margin-bottom: 22px; }
}
@media (max-width: 370px) {
  header { font-size: 14px; padding-inline: 5vw; gap: 5px; }
  header img { width: 25px; height: 25px; }
  figure { right: 5%; }
}
@media (max-width: 790px) and (max-height: 770px) {
  .landscape { height: clamp(154px, 25svh, 185px); }
  .account { padding-block: 18px; }
  figure { font-size: 22px; }
  figcaption { font-size: 10px; gap: 5px; }
  h1 { font-size: 24px; margin-bottom: 17px; }
}
</style>
