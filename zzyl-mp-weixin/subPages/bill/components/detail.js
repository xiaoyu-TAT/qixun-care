"use strict";
const common_vendor = require("../../../common/vendor.js");
const _sfc_main = {
  __name: "detail",
  props: { bill: Object, saving: Boolean },
  emits: ["close", "confirm"],
  setup(props, { emit }) {
    return () => ({
      bill: props.bill, saving: props.saving,
      close: common_vendor.o(() => emit("close")),
      confirm: common_vendor.o(() => emit("confirm"))
    });
  }
};
const Component = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__file", "subPages/bill/components/detail.vue"]]);
wx.createComponent(Component);
