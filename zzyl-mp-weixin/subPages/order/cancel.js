"use strict";
const common_vendor = require("../../common/vendor.js");
const { cancelOrder } = require("../../pages/api/order.js");
const { tostTip } = require("../../utils/index.js");
const { useCurrentOrder } = require("./current.js");
const { heading } = require("../records.js");
const _sfc_main = {
  __name: "cancel",
  setup() {
    const { state, load } = useCurrentOrder();
    const saving = common_vendor.ref(false);
    const submit = async () => {
      if (saving.value || !state.order || state.order.status !== 0) return;
      saving.value = true;
      try {
        const res = await cancelOrder(state.order.id);
        if (res.code === 401) return;
        if (res.code === 200) {
          state.order = null;
          tostTip("订单已取消");
          common_vendor.index.navigateBack({ delta: 1 });
          return;
        }
        tostTip("暂时无法取消，请核对订单状态。");
      } catch {
        tostTip("提交结果未知，请核对订单状态。");
      } finally {
        saving.value = false;
      }
      return load();
    };
    return () => ({
      ...heading("取消订单"),
      order: state.order,
      loading: state.loading,
      retry: common_vendor.o(load),
      submit: common_vendor.o(submit),
      saving: saving.value
    });
  }
};
const MiniProgramPage = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__scopeId", "data-v-97264757"], ["__file", "subPages/order/cancel.vue"]]);
wx.createPage(MiniProgramPage);
