import { ref } from 'vue'
import { getCodeImg } from '@/api/login'

export function useCaptcha(form) {
  const captchaEnabled = ref(true)
  const codeUrl = ref('')
  let requestId = 0

  async function getCode() {
    const current = ++requestId
    // 图片、标识和输入必须对应同一张验证码。
    codeUrl.value = ''
    form.value.uuid = ''
    form.value.code = ''
    try {
      const res = await getCodeImg()
      if (current !== requestId) return
      captchaEnabled.value = res.captchaEnabled === undefined ? true : res.captchaEnabled
      if (captchaEnabled.value) {
        codeUrl.value = 'data:image/jpeg;base64,' + res.img
        form.value.uuid = res.uuid
      }
    } catch {
      // 请求拦截器已提示失败，保留刷新按钮供用户重试。
    }
  }

  return { captchaEnabled, codeUrl, getCode }
}
