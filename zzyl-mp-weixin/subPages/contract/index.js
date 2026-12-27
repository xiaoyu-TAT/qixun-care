"use strict";
const { getContractList } = require("../../pages/api/contract.js");

const session = () => wx.getStorageSync("token") || "";
const empty = () => ({
  rows: [], page: 0, total: 0, hasMore: false, busy: false, needsLogin: false, error: ""
});

// 编号已脱敏，可能重号。列表用页码和行号区分，不将其他响应字段传给视图。
function summary({ contractNo, elderName, signDate, startTime, endTime, status }, key) {
  return { key, contractNo, elderName, signDate, startTime, endTime, status };
}

Page({
  data: empty(),
  onLoad() {
    this.sequence = 0;
  },
  onShow() {
    return this.load();
  },
  onHide() {
    this.sequence++;
    this.owner = "";
    this.setData(empty());
  },
  onUnload() {
    this.sequence++;
  },
  async onPullDownRefresh() {
    try {
      await this.load();
    } finally {
      wx.stopPullDownRefresh();
    }
  },
  onReachBottom() {
    if (this.data.hasMore && !this.data.busy && !this.data.error) return this.load(true);
  },
  retry() {
    if (!this.data.busy) return this.load(this.data.page > 0);
  },
  login() {
    wx.navigateTo({ url: "/pages/login/index" });
  },

  async load(more = false) {
    const request = ++this.sequence;
    const token = session();
    if (!token) {
      this.setData({ ...empty(), needsLogin: true });
      return;
    }
    const append = more && this.owner === token;
    const pageNum = append ? this.data.page + 1 : 1;
    this.owner = token;
    this.setData(append ? { busy: true, error: "" } : { ...empty(), busy: true });

    const response = await getContractList({ pageNum, pageSize: 10 }).catch(() => null);
    if (request !== this.sequence) return;
    const current = session();
    if (current !== token || (response && response.code === 401)) {
      // 401 的会话清理和自动跳转由统一请求层处理。
      this.setData(current && current !== token
        ? { ...empty(), error: "登录账号已变更，请重新加载合同。" }
        : { ...empty(), needsLogin: true });
      return;
    }
    if (response && response.code === 403) {
      this.setData({ ...empty(), error: "暂无查看权限，请在「家人」中核对绑定和入住状态，或联系养老机构。" });
      return;
    }
    const data = response && response.code === 200 && response.data;
    if (!data || !Array.isArray(data.records) || !Number.isInteger(data.total) || !Number.isInteger(data.pages)
        || data.records.some(row => !row || row.status !== "生效中")) {
      this.setData({ busy: false, error: response
        ? "暂时无法加载合同，请稍后重试。若问题持续，请联系养老机构。"
        : "合同加载失败，请检查网络后重试。" });
      return;
    }
    // 翻页期间绑定或合同总数发生变化，重新核对首页，避免保留失效的合同。
    if (append && data.total !== this.data.total) return this.load();
    const items = data.records.map((row, i) => summary(row, pageNum + "-" + i));
    const rows = append ? this.data.rows.concat(items) : items;
    this.setData({
      rows, page: pageNum, total: data.total, busy: false,
      hasMore: items.length > 0 && pageNum < data.pages && rows.length < data.total
    });
  }
});
