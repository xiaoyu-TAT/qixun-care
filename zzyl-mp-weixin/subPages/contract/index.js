"use strict";
const { getContractList } = require("../../pages/api/contract.js");

const STEP = 10;
const MAX_PAGE_SIZE = 100;
const session = () => wx.getStorageSync("token") || "";
const empty = () => ({
  rows: [], hasMore: false, busy: false, needsLogin: false, error: ""
});

// 编号已脱敏，可能重号。只展示摘要字段，用本次列表的行号区分。
function summary({ contractNo, elderName, signDate, startTime, endTime, status }, key) {
  return { key, contractNo, elderName, signDate, startTime, endTime, status };
}

function completeBatch(data, pageNum, pageSize) {
  if (!data || !Number.isSafeInteger(data.total) || data.total < 0
      || data.pages !== Math.ceil(data.total / pageSize)) return false;
  const remaining = Math.max(0, data.total - (pageNum - 1) * pageSize);
  return Array.isArray(data.records) && data.records.length === Math.min(pageSize, remaining)
    && data.records.every(row => row && row.status === "生效中");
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
    if (this.data.hasMore && !this.data.busy) return this.load(this.data.rows.length + STEP);
  },
  retry() {
    if (!this.data.busy) return this.load(this.limit);
  },
  login() {
    wx.navigateTo({ url: "/pages/login/index" });
  },

  async load(limit = STEP, restarted = false) {
    const request = ++this.sequence;
    const token = session();
    if (!token) {
      this.setData({ ...empty(), needsLogin: true });
      return;
    }
    if (this.owner !== token) limit = STEP;
    this.owner = token;
    this.limit = limit;
    this.setData(limit > STEP && !restarted ? { busy: true, error: "" } : { ...empty(), busy: true });

    // 续签可在总数不变时改变排序。每次从头读取要展示的记录，全部成功后整体替换。
    const pageSize = Math.min(limit, MAX_PAGE_SIZE);
    const rows = [];
    let total, revision;
    for (let pageNum = 1; rows.length < limit; pageNum++) {
      const response = await getContractList({ pageNum, pageSize }).catch(() => null);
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
      if (!completeBatch(data, pageNum, pageSize)) {
        this.setData({ ...empty(), error: response
          ? "暂时无法加载合同，请稍后重试。若问题持续，请联系养老机构。"
          : "合同加载失败，请检查网络后重试。" });
        return;
      }
      // 单批可兼容旧服务。跨批必须核对完整授权列表的版本，不能用脱敏编号去重。
      const multiple = pageNum > 1 || Math.min(limit, data.total) > pageSize;
      if (multiple && (typeof data.revision !== "string" || !data.revision.trim())) {
        this.setData({ ...empty(), error: "暂时无法核对合同列表，请下拉刷新或稍后重试。" });
        return;
      }
      if (pageNum === 1) {
        total = data.total;
        revision = data.revision;
      } else if (total !== data.total || revision !== data.revision) {
        // 变动可能来自解绑。清空旧记录，按原目标范围从头重读一次。
        if (!restarted) return this.load(limit, true);
        this.setData({ ...empty(), error: "合同列表仍在变化，请稍后下拉刷新或重试。" });
        return;
      }
      for (const row of data.records.slice(0, limit - rows.length)) rows.push(summary(row, rows.length));
      if (rows.length >= total) break;
    }
    this.setData({ rows, busy: false, hasMore: rows.length < total });
  }
});
