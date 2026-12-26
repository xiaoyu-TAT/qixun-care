"use strict";
const common_vendor = require("../../../common/vendor.js");
const { decimalsReplenish } = require("../../../utils/index.js");
const _sfc_main = {
  __name: "list",
  props: { items: Array, active: Number, loaded: Boolean, more: String },
  emits: ["setTabIndex", "openBill"],
  setup(props, { emit }) {
    return () => ({
      tabs: common_vendor.f(["全部", "待核对", "已核对"], (label, index) => ({
        label, selected: props.active === index,
        choose: common_vendor.o(() => emit("setTabIndex", index), index)
      })),
      items: common_vendor.f(props.items, row => ({
        id: row.id, projectName: row.projectName, elderName: row.elderName, createTime: row.createTime,
        price: decimalsReplenish(row.amount), state: row.confirmedAt ? "已核对" : "待核对",
        confirmed: !!row.confirmedAt, open: common_vendor.o(() => emit("openBill", row.id), row.id)
      })),
      empty: props.loaded && !props.items.length,
      more: common_vendor.p({ status: props.more })
    });
  }
};
const Component = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__file", "subPages/bill/components/list.vue"]]);
wx.createComponent(Component);
