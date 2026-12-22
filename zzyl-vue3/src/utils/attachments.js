import { ref, watch } from 'vue'
import { saveAs } from 'file-saver'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'
import { isExternal } from '@/utils/validate'

const api = import.meta.env.VITE_APP_BASE_API
export const isAttachment = path => path?.startsWith('/common/attachments/')

async function fetchAttachment(path) {
  const blob = await request({ url: path, responseType: 'blob', timeout: 30000 })
  if (!blob.size || blob.type.includes('application/json')) throw new Error('附件不可用')
  return blob
}

// 持久化相对路径，预览时才携带登录凭证取回文件。组件销毁或替换图片时释放浏览器对象。
export function useImageFiles(source) {
  const files = ref([])
  watch(source, (value, _, onCleanup) => {
    const items = Array.isArray(value) ? value : value?.split(',').filter(Boolean) || []
    const urls = []
    let expired = false
    onCleanup(() => {
      expired = true
      urls.forEach(url => URL.revokeObjectURL(url))
    })
    files.value = items.map(item => {
      if (typeof item !== 'string') return item
      const path = item.startsWith(api + '/') ? item.slice(api.length) : item
      const url = isAttachment(path) ? '' : isExternal(path) ? path : api + path
      return { name: path, path, url }
    })
    files.value.forEach(async file => {
      if (!isAttachment(file.path)) return
      try {
        const blob = await fetchAttachment(file.path)
        if (expired) return
        file.url = URL.createObjectURL(blob)
        urls.push(file.url)
      } catch {
        // 保留原引用，避免编辑其他字段时意外清空暂时无法预览的图片。
        if (!expired) file.url = ''
      }
    })
  }, { immediate: true, deep: true })
  return files
}

export async function downloadAttachment(path) {
  if (!isAttachment(path)) return
  try {
    saveAs(await fetchAttachment(path), path.split('/').pop())
  } catch {
    ElMessage.error('附件下载失败，请确认访问权限和存储配置')
  }
}
