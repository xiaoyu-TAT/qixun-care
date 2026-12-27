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
        />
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
        />
      </el-form-item>
      <el-form-item label="确认密码" prop="confirmPassword">
        <el-input
          v-model="registerForm.confirmPassword"
          type="password"
          show-password
          size="large"
          auto-complete="off"
          placeholder="请再次输入密码"
          @keyup.enter="handleRegister"
        />
      </el-form-item>
      <el-form-item label="验证码" prop="code" v-if="captchaEnabled" class="captcha">
        <el-input
          size="large"
          v-model="registerForm.code"
          auto-complete="off"
          placeholder="请输入验证码"
          :disabled="!codeUrl"
          :validate-event="!!codeUrl"
          @keyup.enter="handleRegister"
        />
        <button type="button" class="login-code" aria-label="刷新验证码" title="刷新验证码" @click="getCode">
          <img v-if="codeUrl" :src="codeUrl" alt="验证码" />
          <span v-else>刷新验证码</span>
        </button>
      </el-form-item>
      <el-button :loading="loading" type="primary" size="large" @click.prevent="handleRegister">
        注册
        <svg width="34" height="16" aria-hidden="true" viewBox="0 0 34 16" fill="none">
          <path d="M1 8H32L25 1M32 8L25 15" stroke="currentColor" stroke-width="1.4" />
        </svg>
      </el-button>
      <router-link class="link-type" to="/login">返回登录</router-link>
    </el-form>
  </AuthLayout>
</template>

<script setup>
import { ElMessageBox } from "element-plus"
import { register } from "@/api/login"
import { useCaptcha } from "@/composables/useCaptcha"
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

const { captchaEnabled, codeUrl, getCode, refreshAfterFailure } = useCaptcha(registerForm)
const loading = ref(false)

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
.el-form-item {
  --underline: #75513954;
  margin-bottom: 24px;
}
html.dark .el-form-item { --underline: #f2d6c557; }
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
  box-shadow: inset 0 -1px var(--underline);
  padding-inline: 0;
}
.el-form-item :deep(.el-input__wrapper.is-focus) { box-shadow: inset 0 -2px var(--brand); }
.el-form-item.is-error :deep(.el-input__wrapper) { box-shadow: inset 0 -2px var(--el-color-danger); }
.el-form-item :deep(.el-input__inner) { font-size: 16px; color: var(--ink); }
.captcha :deep(.el-form-item__content) {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 106px;
  gap: 18px;
}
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
.el-form .el-button.el-button--primary {
  width: 100%;
  height: 52px;
  padding-inline: 23px;
  --el-button-bg-color: #8a442d;
  --el-button-border-color: #8a442d;
}
.el-button :deep(span) {
  display: flex;
  justify-content: space-between;
  width: 100%;
  font-size: 16px;
  letter-spacing: .22em;
}
.link-type { display: block; margin: 16px auto 0; width: fit-content; color: var(--brand); }
.link-type:hover { text-decoration: underline; text-underline-offset: 4px; }
@media (prefers-reduced-motion: no-preference) {
  .el-button svg { transition: transform .25s ease; }
  .el-button:hover svg { transform: translateX(5px); }
}
@media (max-height: 760px), (max-width: 790px), (max-aspect-ratio: 3 / 4) {
  .el-form-item { margin-bottom: 21px; }
  .el-form-item :deep(.el-input__wrapper) { min-height: 40px; }
  .el-form-item :deep(.el-form-item__label) { margin-bottom: 2px; }
  .el-form .el-button.el-button--primary { height: 48px; }
}
</style>
