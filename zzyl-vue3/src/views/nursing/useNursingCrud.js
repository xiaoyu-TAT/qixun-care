import { computed, getCurrentInstance, ref } from 'vue'

// 护理和房型页面沿用若依的列表和详情协议，表单字段由各自页面定义。
export function useNursingCrud({ name, resource, empty, list, detail, add, update, remove, prepare }) {
  const { proxy } = getCurrentInstance()
  const dictType = `nursing_${resource}_status`
  const statusOptions = proxy.useDict(dictType)[dictType]
  const queryRef = ref()
  const editRef = ref()
  const queryParams = ref({ pageNum: 1, pageSize: 10 })
  const showSearch = ref(true)
  const rows = ref([])
  const total = ref(0)
  const changing = ref(null)
  const loading = ref(false)
  const failed = ref(false)
  const saving = ref(false)
  const form = ref(empty())
  const open = ref(false)
  const title = computed(() => (form.value.id == null ? '添加' : '修改') + name)
  let requestId = 0

  async function getList() {
    const current = ++requestId
    loading.value = true
    failed.value = false
    try {
      const response = await list({ ...queryParams.value })
      if (current !== requestId) return
      rows.value = response.rows
      total.value = response.total
    } catch {
      // 请求拦截器已显示错误，避免把上一次的结果当作本次搜索结果。
      if (current === requestId) {
        failed.value = true
        rows.value = []
        total.value = 0
      }
    } finally {
      if (current === requestId) loading.value = false
    }
  }

  function handleQuery() {
    queryParams.value.pageNum = 1
    getList()
  }

  function resetQuery() {
    queryRef.value.resetFields()
    handleQuery()
  }

  function rowNumber(index) {
    const { pageNum, pageSize } = queryParams.value
    return (pageNum - 1) * pageSize + index + 1
  }

  async function toggleStatus(row) {
    if (changing.value != null) return
    const enabled = Number(row.status) === 1
    const action = enabled ? '禁用' : '启用'
    changing.value = row.id
    try {
      await proxy.$modal.confirm(`确认${action}${name}“${resource === 'plan' ? row.planName : row.name}”吗？`)
      // 列表不携带计划明细，切换状态时不改动项目关联。
      await update({ ...row, status: enabled ? 0 : 1 })
      proxy.$modal.msgSuccess(`已${action}`)
      await getList()
    } catch {
      // 取消或失败时不更改本地状态，错误由请求拦截器提示。
    } finally {
      changing.value = null
    }
  }

  async function showEditor(id) {
    try {
      const item = id == null ? empty() : (await detail(id)).data
      item.status = String(item.status)
      if (prepare) await prepare(item)
      form.value = item
      open.value = true
    } catch {
      // 详情或关联数据加载失败时保持弹窗关闭。
    }
  }

  async function submitForm() {
    if (saving.value) return
    saving.value = true
    try {
      if (!await editRef.value.validate().catch(() => false)) return
      const editing = form.value.id != null
      await (editing ? update : add)(form.value)
      proxy.$modal.msgSuccess(editing ? '修改成功' : '新增成功')
      open.value = false
      await getList()
    } catch {
      // 保存失败时保留输入，允许修改后重试。
    } finally {
      saving.value = false
    }
  }

  async function handleDelete(row) {
    try {
      await proxy.$modal.confirm('是否确认删除' + name + '“' + (resource === 'plan' ? row.planName : row.name) + '”？')
      await remove(row.id)
      proxy.$modal.msgSuccess('删除成功')
      if (rows.value.length === 1 && queryParams.value.pageNum > 1) {
        queryParams.value.pageNum--
      }
      await getList()
    } catch {
      // 取消或删除失败时保留当前列表。
    }
  }

  getList()
  return {
    statusOptions, queryRef, editRef, queryParams, showSearch, rows, total, changing, loading, failed, saving, form, open, title,
    getList, handleQuery, resetQuery, rowNumber, toggleStatus, showEditor, submitForm, handleDelete
  }
}
