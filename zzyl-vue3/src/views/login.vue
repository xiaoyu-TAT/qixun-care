<template>
  <div class="login" :style="{ backgroundImage: `url('${background}')` }">
    <el-form ref="loginRef" :model="loginForm" :rules="loginRules" class="login-form">
      <h1 class="title"><img :src="logo" alt="" />{{ title }}</h1>
      <el-form-item prop="username">
        <el-input
          v-model="loginForm.username"
          type="text"
          size="large"
          autocomplete="username"
          placeholder="账号"
        >
          <template #prefix><svg-icon icon-class="user" class="el-input__icon input-icon" /></template>
        </el-input>
      </el-form-item>
      <el-form-item prop="password">
        <el-input
          v-model="loginForm.password"
          type="password"
          size="large"
          autocomplete="current-password"
          placeholder="密码"
          @keyup.enter="handleLogin"
        >
          <template #prefix><svg-icon icon-class="password" class="el-input__icon input-icon" /></template>
        </el-input>
      </el-form-item>
      <el-form-item prop="code" v-if="captchaEnabled" class="captcha">
        <el-input
          v-model="loginForm.code"
          size="large"
          autocomplete="off"
          placeholder="验证码"
          @keyup.enter="handleLogin"
        >
          <template #prefix><svg-icon icon-class="validCode" class="el-input__icon input-icon" /></template>
        </el-input>
        <button type="button" class="login-code" aria-label="刷新验证码" title="点击刷新验证码" @click="getCode">
          <img :src="codeUrl" alt="验证码" />
        </button>
      </el-form-item>
      <el-checkbox v-model="loginForm.rememberMe" class="remember">记住账号</el-checkbox>
      <el-form-item style="margin: 0">
        <el-button
          :loading="loading"
          size="large"
          type="primary"
          style="width:100%;"
          @click.prevent="handleLogin"
        >
          <span v-if="!loading">登 录</span>
          <span v-else>登 录 中...</span>
        </el-button>
        <div style="float: right;" v-if="register">
          <router-link class="link-type" :to="'/register'">立即注册</router-link>
        </div>
      </el-form-item>
    </el-form>
  </div>
</template>

<script setup>
import { getCodeImg } from "@/api/login"
import Cookies from "js-cookie"
import useUserStore from '@/store/modules/user'
import logo from '@care-logo'
import background from '@care-background'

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
  username: [{ required: true, trigger: "blur", message: "请输入您的账号" }],
  password: [{ required: true, trigger: "blur", message: "请输入您的密码" }],
  code: [{ required: true, trigger: "change", message: "请输入验证码" }]
}

const codeUrl = ref("")
const loading = ref(false)
// 验证码开关
const captchaEnabled = ref(true)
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
      }).catch(() => {
        loading.value = false
        // 重新获取验证码
        if (captchaEnabled.value) {
          getCode()
        }
      })
    }
  })
}

function getCode() {
  getCodeImg().then(res => {
    captchaEnabled.value = res.captchaEnabled === undefined ? true : res.captchaEnabled
    if (captchaEnabled.value) {
      codeUrl.value = "data:image/gif;base64," + res.img
      loginForm.value.uuid = res.uuid
    }
  })
}

getCode()
</script>

<style lang="scss" scoped>
.login {
  display: grid;
  place-items: center;
  min-height: 100%;
  padding: 24px 16px;
  background: #e8f0ef center / cover no-repeat;
}

.login-form {
  width: min(430px, 100%);
  padding: clamp(26px, 4vw, 46px);
  border-radius: clamp(20px, 3vw, 40px);
  background: rgba(255, 255, 255, 0.88);
  backdrop-filter: blur(18px);
  box-shadow: 0 18px 64px rgba(19, 51, 53, 0.14);
  .input-icon {
    color: #008878;
    width: 16px;
    height: 16px;
  }
}

.title {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  margin: 0 0 34px;
  font-size: clamp(26px, 3vw, 34px);
  color: #009f8c;
  letter-spacing: 0.04em;
  img {
    width: 46px;
    height: 46px;
  }
}

.captcha :deep(.el-form-item__content) {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 112px;
  gap: 12px;
}

.login-code {
  height: 40px;
  padding: 0;
  background: white;
  border: 0;
  border-radius: 4px;
  overflow: hidden;
  cursor: pointer;
  img {
    width: 100%;
    height: 100%;
    object-fit: contain;
  }
}

@media (max-width: 360px) {
  .login-form {
    padding: 24px 16px;
  }
  .captcha :deep(.el-form-item__content) {
    gap: 8px;
  }
}

.remember {
  margin: 0 0 14px;
  color: #475858;
}

html.dark .login-form {
  background: rgba(28, 35, 39, 0.92);
  .remember {
    color: var(--el-text-color-regular);
  }
}
</style>
