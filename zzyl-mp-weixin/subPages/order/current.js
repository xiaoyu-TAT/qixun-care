"use strict";
const vendor = require("../../common/vendor.js");
const { getOrderDetail } = require("../../pages/api/order.js");
const { validId, item } = require("../records.js");

// 详情和取消页都重新读取本人订单，不接受链接中的名称、金额或状态。
function useCurrentOrder(clearDraft) {
  const state = vendor.reactive({ order: null, loading: false });
  let id;
  let serial = 0;
  const load = async () => {
    const current = ++serial;
    state.order = null;
    if (clearDraft) clearDraft();
    if (!validId(id)) return;
    const session = vendor.index.getStorageSync("token");
    state.loading = true;
    try {
      const res = await getOrderDetail(id);
      if (current !== serial || session !== vendor.index.getStorageSync("token")) return;
      if (res.code !== 200 || !res.data || res.data.id !== Number(id)) return;
      state.order = item(res.data);
    } catch {
      // 保持详情为空，由页面提供重试入口。
    } finally {
      if (current === serial) state.loading = false;
      vendor.index.stopPullDownRefresh();
    }
  };
  vendor.onLoad(options => { id = options.id; });
  vendor.onShow(load);
  vendor.onPullDownRefresh(load);
  return { state, load };
}
exports.useCurrentOrder = useCurrentOrder;
