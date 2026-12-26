"use strict";
const common_vendor = require("../../common/vendor.js");
const { useCurrentOrder } = require("./current.js");
const { heading } = require("../records.js");
const _sfc_main = {
  __name: "details",
  setup() {
    const { state, load } = useCurrentOrder();
    return () => ({
      ...heading("订单详情"),
      order: state.order,
      loading: state.loading,
      pending: !!state.order && state.order.status === 0,
      retry: common_vendor.o(load),
      cancel: common_vendor.o(() => common_vendor.index.navigateTo({
        url: "/subPages/order/cancel?id=" + state.order.id
      })),
      viewBill: common_vendor.o(() => common_vendor.index.navigateTo({
        url: "/subPages/bill/index?billId=" + state.order.billId
      }))
    });
  }
};
const MiniProgramPage = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__scopeId", "data-v-efbca6f1"], ["__file", "subPages/order/details.vue"]]);
wx.createPage(MiniProgramPage);
