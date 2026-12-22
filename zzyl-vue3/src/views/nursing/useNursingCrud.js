import { computed, getCurrentInstance, ref } from 'vue'

// 三个护理页面沿用若依的列表、详情和导出协议，表单字段由各自页面定义。
export function useNursingCrud({ name, resource, empty, list, detail, add, update, remove, prepare }) {
  const { proxy } = getCurrentInstance()
  const { nursing_status: statusOptions } = proxy.useDict('nursing_status')
  const queryRef = ref()
  const editRef = ref()
  const queryParams = ref({ pageNum: 1, pageSize: 10 })
  const showSearch = ref(true)
  const rows = ref([])
  const total = ref(0)
  const ids = ref([])
  const loading = ref(false)
  const saving = ref(false)
  const form = ref(empty())
  const open = ref(false)
  const title = computed(() => (form.value.id == null ? '添加' : '修改') + name)
  let requestId = 0

  async function getList() {
    const current = ++requestId
    loading.value = true
    try {
      const response = await list({ ...queryParams.value })
      if (current !== requestId) return
      rows.value = response.rows
      total.value = response.total
      ids.value = []
    } catch {
      // 请求拦截器已显示错误，避免把上一次的结果当作本次搜索结果。
      if (current === requestId) {
        rows.value = []
        total.value = 0
        ids.value = []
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

  function handleSelectionChange(selection) {
    ids.value = selection.map(item => item.id)
  }

  async function showEditor(id) {
    try {
      const item = id == null ? empty() : (await detail(id)).data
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
    const selected = row?.id != null ? [row.id] : ids.value
    if (!selected.length) return
    try {
      await proxy.$modal.confirm('是否确认删除' + name + '编号为“' + selected.join('、') + '”的数据项？')
      await remove(selected.join(','))
      proxy.$modal.msgSuccess('删除成功')
      if (rows.value.length === selected.length && queryParams.value.pageNum > 1) {
        queryParams.value.pageNum--
      }
      await getList()
    } catch {
      // 取消或删除失败时保留当前列表。
    }
  }

  function handleExport() {
    proxy.download('nursing/' + resource + '/export', { ...queryParams.value }, name + '_' + Date.now() + '.xlsx')
  }

  getList()
  return {
    statusOptions, queryRef, editRef, queryParams, showSearch, rows, total, ids, loading, saving, form, open, title,
    getList, handleQuery, resetQuery, handleSelectionChange, showEditor, submitForm, handleDelete, handleExport
  }
}
