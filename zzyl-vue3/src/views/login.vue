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
        <h1>员工登录</h1>
        <el-form ref="loginRef" :model="loginForm" :rules="loginRules" label-position="top" hide-required-asterisk>
          <el-form-item label="账号" prop="username">
            <el-input
              v-model="loginForm.username"
              type="text"
              size="large"
              autocomplete="username"
              placeholder="请输入账号"
            />
          </el-form-item>
          <el-form-item label="密码" prop="password">
            <el-input
              v-model="loginForm.password"
              type="password"
              show-password
              size="large"
              autocomplete="current-password"
              placeholder="请输入密码"
              @keyup.enter="handleLogin"
            />
          </el-form-item>
          <el-form-item label="验证码" prop="code" v-if="captchaEnabled" class="captcha">
            <el-input
              v-model="loginForm.code"
              size="large"
              autocomplete="off"
              placeholder="请输入验证码"
              :disabled="!codeUrl"
              :validate-event="!!codeUrl"
              @keyup.enter="handleLogin"
            />
            <button type="button" class="login-code" aria-label="刷新验证码" title="刷新验证码" @click="getCode">
              <img v-if="codeUrl" :src="codeUrl" alt="验证码" />
              <span v-else>刷新验证码</span>
            </button>
          </el-form-item>
          <el-checkbox v-model="loginForm.rememberMe" class="remember">记住账号</el-checkbox>
          <el-button :loading="loading" type="primary" size="large" @click.prevent="handleLogin">
            登录
            <svg width="34" height="16" aria-hidden="true" viewBox="0 0 34 16" fill="none">
              <path d="M1 8H32L25 1M32 8L25 15" stroke="currentColor" stroke-width="1.4" />
            </svg>
          </el-button>
          <router-link v-if="register" class="link-type" to="/register">注册账号</router-link>
        </el-form>
      </div>
    </section>
  </main>
</template>

<script setup>
import './folio.scss'
import { useCaptcha } from "@/composables/useCaptcha"
import Cookies from "js-cookie"
import useUserStore from '@/store/modules/user'

const title = import.meta.env.VITE_APP_TITLE

const userStore = useUserStore()
const route = useRoute()
const router = useRouter()
const { proxy } = getCurrentInstance()

const savedUsername = Cookies.get("zzyl-username")
const loginForm = ref({
  username: savedUsername || "",
  password: "",
  rememberMe: Boolean(savedUsername),
  code: "",
  uuid: ""
})

const loginRules = {
  username: [{ required: true, trigger: "blur", message: "请输入账号" }],
  password: [{ required: true, trigger: "blur", message: "请输入密码" }],
  code: [{ required: true, trigger: "change", message: "请输入验证码" }]
}

const { captchaEnabled, codeUrl, getCode, refreshAfterFailure } = useCaptcha(loginForm)
const loading = ref(false)
// 注册开关
const register = ref(false)
const redirect = ref(undefined)

watch(route, (newRoute) => {
    redirect.value = newRoute.query && newRoute.query.redirect
}, { immediate: true })

function handleLogin() {
  if (loading.value) return
  proxy.$refs.loginRef.validate(valid => {
    if (valid) {
      loading.value = true
      // 调用action的登录方法
      userStore.login(loginForm.value).then(() => {
        if (loginForm.value.rememberMe) {
          Cookies.set("zzyl-username", loginForm.value.username.trim(), { expires: 30 })
        } else {
          Cookies.remove("zzyl-username")
        }
        const query = route.query
        const otherQueryParams = Object.keys(query).reduce((acc, cur) => {
          if (cur !== "redirect") {
            acc[cur] = query[cur]
          }
          return acc
        }, {})
        router.push({ path: redirect.value || "/", query: otherQueryParams })
      }).catch(error => {
        loading.value = false
        refreshAfterFailure(error)
      })
    }
  })
}

getCode()
</script>

<style scoped>
@font-face {
  font-family: "Zhi Mang Xing";
  src: url("@/assets/fonts/zhi-mang-xing-verse.woff2") format("woff2");
  font-display: swap;
}
.auth-page {
  --button: #8a442d;
  --el-text-color-placeholder: #82746a;
  --mist: #fffaf2;
  position: relative;
  isolation: isolate;
  display: grid;
  grid-template-columns: minmax(0, 1fr) clamp(448px, 38vw, 720px);
  background: #eed6c4;
  min-height: 100%;
}
.auth-page::before {
  content: '';
  position: absolute;
  z-index: -1;
  inset: 0;
  background:
    linear-gradient(90deg, transparent 45%, color-mix(in srgb, var(--mist) 88%, transparent) 70%, var(--mist) 94%),
    url("@/assets/images/evening-pasture.webp") 20% 57% / cover no-repeat;
}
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
.account {
  display: grid;
  place-items: center;
  padding-block: 50px;
}
.form-wrap { width: min(69%, 400px); }
h1 {
  margin: 0 0 clamp(34px, 5.3vh, 62px);
  font: 700 clamp(30px, 2.3vw, 40px)/1.3 var(--serif);
  letter-spacing: .09em;
}
.el-form-item { margin-bottom: 26px; }
.el-form-item :deep(.el-form-item__label) {
  color: var(--ink);
  font-size: 14px;
  font-weight: 500;
  letter-spacing: .12em;
  line-height: 1.45;
  margin: 0 0 6px;
}
.el-form-item :deep(.el-input__wrapper) {
  min-height: 46px;
  background: transparent;
  border-radius: 0;
  box-shadow: inset 0 -1px #75513954;
  padding-inline: 0;
}
.el-form-item :deep(.el-input__wrapper.is-focus) { box-shadow: inset 0 -2px var(--brand); }
.el-form-item.is-error :deep(.el-input__wrapper) { box-shadow: inset 0 -2px var(--el-color-danger); }
.el-form-item :deep(.el-input__inner) { font-size: 16px; color: var(--ink); }
.captcha :deep(.el-form-item__content) { display: grid; grid-template-columns: minmax(0, 1fr) 106px; gap: 18px; }
.login-code {
  height: 42px;
  color: var(--brand);
  background: transparent;
  border: none;
  border-radius: 4px;
  padding: 0;
  overflow: hidden;
  cursor: pointer;
}
.login-code img { width: 100%; height: 100%; object-fit: contain; display: block; }
.remember { display: flex; width: fit-content; margin: -6px 0 29px; color: var(--secondary); }
.remember :deep(.el-checkbox__inner) { border-radius: 3px; border-color: #9a806a; background-color: transparent; }
.remember :deep(.is-checked .el-checkbox__inner) { background-color: var(--button); }
.account .el-button.el-button--primary {
  width: 100%;
  height: 52px;
  padding-inline: 23px;
  border-radius: 6px;
  --el-button-bg-color: var(--button);
  --el-button-border-color: var(--button);
}
.el-button :deep(span) {
  display: flex;
  justify-content: space-between;
  width: 100%;
  font-size: 16px;
  letter-spacing: .22em;
}
.link-type { display: block; margin-top: 16px; color: var(--brand); text-align: center; }
@media (prefers-reduced-motion: no-preference) {
  .el-button svg { transition: transform .25s ease; }
  .el-button:hover svg { transform: translateX(5px); }
}
html.dark .auth-page { --mist: #2b211d; --el-text-color-placeholder: #c1b5ad; }
html.dark .el-form-item :deep(.el-input__wrapper:not(.is-focus)) { box-shadow: inset 0 -1px #f2d6c557; }
@media (max-height: 700px) {
  .account { padding-block: 32px; }
  h1 { margin-bottom: 29px; }
  .el-form-item { margin-bottom: 22px; }
  .remember { margin-bottom: 19px; }
}
@media (max-width: 1120px) {
  .auth-page { grid-template-columns: minmax(0, 1fr) 41%; }
  .auth-page::before { background-position-x: 0, 32%; }
  .form-wrap { width: 78%; }
}
@media (max-width: 790px), (max-aspect-ratio: 3 / 4) {
  .auth-page { display: flex; flex-direction: column; }
  .auth-page::before { display: none; }
  .landscape {
    height: clamp(195px, 35svh, 420px);
    background: url("@/assets/images/evening-pasture.webp") 24% 68% / cover;
  }
  header { font-size: 16px; gap: 7px; padding: 18px 5.8vw; }
  header img { width: 29px; height: 29px; }
  figure { top: 12%; left: auto; right: 9%; transform: none; font-size: clamp(24px, min(3.2svh, 7.8vw), 40px); gap: .45em; }
  figcaption { font-size: 11px; gap: 8px; }
  .account { flex: 1; background: var(--paper); padding: 30px 0 38px; }
  .form-wrap { width: min(86%, 420px); }
  h1 { font-size: 26px; margin-bottom: 22px; }
  .el-form-item { margin-bottom: 21px; }
  .el-form-item :deep(.el-input__wrapper) { min-height: 40px; }
  .el-form-item :deep(.el-form-item__label) { margin-bottom: 2px; }
  .remember { margin-bottom: 16px; }
  .account .el-button.el-button--primary { height: 48px; }
}
@media (max-width: 370px) {
  header { font-size: 14px; padding-inline: 5vw; gap: 5px; }
  header img { width: 25px; height: 25px; }
  figure { right: 5%; }
}
@media (max-width: 790px) and (max-height: 745px) {
  .landscape { height: clamp(171px, 29svh, 213px); }
  .account { padding-block: 20px; }
  figure { top: 10%; font-size: 22px; }
  figcaption { font-size: 10px; gap: 5px; }
  h1 { font-size: 24px; margin-bottom: 17px; }
  .el-form-item { margin-bottom: 19px; }
  .remember { margin-bottom: 12px; }
}
</style>
