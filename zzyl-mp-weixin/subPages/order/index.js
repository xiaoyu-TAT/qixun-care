"use strict";
const common_vendor = require("../../common/vendor.js");
const { useMemberList } = require("../../utils/memberList.js");
const { getOrderList } = require("../../pages/api/order.js");
const { heading, orderTabs } = require("../records.js");
const _sfc_main = {
  __name: "index",
  setup() {
    const { state, refresh, retry } = useMemberList(getOrderList);
    const active = common_vendor.ref(0);
    const select = index => {
      if (!orderTabs[index]) return;
      const { status } = orderTabs[index];
      active.value = index;
      return refresh(status === null ? {} : { status });
    };
    common_vendor.onShow(() => refresh());
    return () => ({
      ...heading("我的订单"),
      b: !state.failed,
      c: common_vendor.o(select),
      f: common_vendor.p({ items: state.rows, more: state.more, active: active.value, loaded: state.loaded }),
      g: common_vendor.p({ handleToRefresh: retry })
    });
  }
};
const MiniProgramPage = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__scopeId", "data-v-fb08d78d"], ["__file", "subPages/order/index.vue"]]);
wx.createPage(MiniProgramPage);
