<template>
  <AuthLayout heading="注册账号">
    <el-form ref="registerRef" :model="registerForm" :rules="registerRules" label-position="top" hide-required-asterisk>
      <el-form-item label="账号" prop="username">
        <el-input
          v-model="registerForm.username"
          type="text"
          size="large"
          auto-complete="off"
          placeholder="2 至 20 个字符"
        >
          <template #prefix><svg-icon icon-class="user" class="el-input__icon input-icon" /></template>
        </el-input>
      </el-form-item>
      <el-form-item label="密码" prop="password">
        <el-input
          v-model="registerForm.password"
          type="password"
          show-password
          size="large"
          auto-complete="off"
          placeholder="5 至 20 个字符"
          @keyup.enter="handleRegister"
        >
          <template #prefix><svg-icon icon-class="password" class="el-input__icon input-icon" /></template>
        </el-input>
      </el-form-item>
      <el-form-item label="确认密码" prop="confirmPassword">
        <el-input
          v-model="registerForm.confirmPassword"
          type="password"
          show-password
          size="large"
          auto-complete="off"
          @keyup.enter="handleRegister"
        >
          <template #prefix><svg-icon icon-class="password" class="el-input__icon input-icon" /></template>
        </el-input>
      </el-form-item>
      <el-form-item label="验证码" prop="code" v-if="captchaEnabled" class="captcha">
        <el-input
          size="large"
          v-model="registerForm.code"
          auto-complete="off"
          @keyup.enter="handleRegister"
        >
          <template #prefix><svg-icon icon-class="validCode" class="el-input__icon input-icon" /></template>
        </el-input>
        <button type="button" class="login-code" aria-label="刷新验证码" title="刷新验证码" @click="getCode">
          <img v-if="codeUrl" :src="codeUrl" alt="验证码" />
          <span v-else>刷新验证码</span>
        </button>
      </el-form-item>
      <el-button :loading="loading" type="primary" size="large" @click.prevent="handleRegister">
        注册
      </el-button>
      <router-link class="link-type" to="/login">返回登录</router-link>
    </el-form>
  </AuthLayout>
</template>

<script setup>
import { ElMessageBox } from "element-plus"
import { getCodeImg, register } from "@/api/login"
import AuthLayout from '@/components/AuthLayout/index.vue'

const router = useRouter()
const { proxy } = getCurrentInstance()

const registerForm = ref({
  username: "",
  password: "",
  confirmPassword: "",
  code: "",
  uuid: ""
})

const equalToPassword = (rule, value, callback) => {
  if (registerForm.value.password !== value) {
    callback(new Error("两次密码不一致，请重新输入"))
  } else {
    callback()
  }
}

const registerRules = {
  username: [
    { required: true, trigger: "blur", message: "请输入账号" },
    { min: 2, max: 20, message: "账号需填写 2 至 20 个字符", trigger: "blur" }
  ],
  password: [
    { required: true, trigger: "blur", message: "请输入密码" },
    { min: 5, max: 20, message: "密码需填写 5 至 20 个字符", trigger: "blur" },
    { pattern: /^[^<>"'|\\]+$/, message: "请移除尖括号、引号、反斜杠和竖线", trigger: "blur" }
  ],
  confirmPassword: [
    { required: true, trigger: "blur", message: "请再次输入密码" },
    { required: true, validator: equalToPassword, trigger: "blur" }
  ],
  code: [{ required: true, trigger: "change", message: "请输入验证码" }]
}

const codeUrl = ref("")
const loading = ref(false)
const captchaEnabled = ref(true)

function handleRegister() {
  proxy.$refs.registerRef.validate(valid => {
    if (valid) {
      loading.value = true
      register(registerForm.value).then(() => {
        ElMessageBox.alert("登录账号为 " + registerForm.value.username, "注册成功", {
          confirmButtonText: "去登录",
          type: "success",
        }).then(() => {
          router.push("/login")
        }).catch(() => {})
      }).catch(() => {
        loading.value = false
        if (captchaEnabled) {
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
      registerForm.value.uuid = res.uuid
    }
  })
}

getCode()
</script>
