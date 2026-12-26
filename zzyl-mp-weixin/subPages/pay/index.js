"use strict";
const common_vendor = require("../../common/vendor.js");
// 保留已分享的旧路由。忽略链接里的订单和支付参数，只从本人订单核对状态。
const _sfc_main = {
  __name: "index",
  setup() {
    common_vendor.onLoad(() => {
      common_vendor.index.redirectTo({ url: "/subPages/order/index" });
    });
    return () => ({});
  }
};
const MiniProgramPage = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__scopeId", "data-v-9b64448a"], ["__file", "subPages/pay/index.vue"]]);
wx.createPage(MiniProgramPage);
