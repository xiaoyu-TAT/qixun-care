<template>
  <AuthLayout heading="账号登录">
    <el-form ref="loginRef" :model="loginForm" :rules="loginRules" label-position="top" hide-required-asterisk>
      <el-form-item label="账号" prop="username">
        <el-input
          v-model="loginForm.username"
          type="text"
          size="large"
          autocomplete="username"
          placeholder="请输入账号"
        >
          <template #prefix><svg-icon icon-class="user" class="el-input__icon input-icon" /></template>
        </el-input>
      </el-form-item>
      <el-form-item label="密码" prop="password">
        <el-input
          v-model="loginForm.password"
          type="password"
          size="large"
          autocomplete="current-password"
          placeholder="请输入密码"
          @keyup.enter="handleLogin"
        >
          <template #prefix><svg-icon icon-class="password" class="el-input__icon input-icon" /></template>
        </el-input>
      </el-form-item>
      <el-form-item label="验证码" prop="code" v-if="captchaEnabled" class="captcha">
        <el-input
          v-model="loginForm.code"
          size="large"
          autocomplete="off"
          placeholder="请输入验证码"
          @keyup.enter="handleLogin"
        >
          <template #prefix><svg-icon icon-class="validCode" class="el-input__icon input-icon" /></template>
        </el-input>
        <button type="button" class="login-code" aria-label="刷新验证码" title="点击刷新验证码" @click="getCode">
          <img :src="codeUrl" alt="验证码" />
        </button>
      </el-form-item>
      <el-checkbox v-model="loginForm.rememberMe" class="remember">记住账号</el-checkbox>
      <el-button :loading="loading" type="primary" size="large" @click.prevent="handleLogin">
        {{ loading ? '登录中…' : '登录' }}
      </el-button>
      <router-link v-if="register" class="link-type" to="/register">立即注册</router-link>
    </el-form>
  </AuthLayout>
</template>

<script setup>
import { getCodeImg } from "@/api/login"
import Cookies from "js-cookie"
import useUserStore from '@/store/modules/user'
import AuthLayout from '@/components/AuthLayout/index.vue'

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
