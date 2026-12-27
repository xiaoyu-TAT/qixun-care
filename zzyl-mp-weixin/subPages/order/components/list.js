"use strict";
const common_vendor = require("../../../common/vendor.js");
const { item, orderTabs } = require("../../records.js");
const _sfc_main = {
  __name: "list",
  props: { items: Array, active: Number, loaded: Boolean, more: String },
  emits: ["setTabIndex"],
  setup(props, { emit }) {
    return () => ({
      tabs: common_vendor.f(orderTabs, ({ label }, index) => ({
        label, selected: props.active === index,
        choose: common_vendor.o(() => emit("setTabIndex", index), index)
      })),
      items: common_vendor.f(props.items, row => ({
        ...item(row),
        open: common_vendor.o(() => common_vendor.index.navigateTo({
          url: "/subPages/order/details?id=" + row.id
        }), row.id)
      })),
      empty: props.loaded && !props.items.length,
      more: common_vendor.p({ status: props.more })
    });
  }
};
const Component = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__file", "subPages/order/components/list.vue"]]);
wx.createComponent(Component);
