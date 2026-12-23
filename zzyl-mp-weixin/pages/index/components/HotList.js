"use strict";
const common_vendor = require("../../../common/vendor.js");
const _sfc_main = {
  __name: "HotList",
  props: {
    // 房型信息
    baseData: {
      type: Array,
      default: () => []
    }
  },
  setup(__props) {
    const unavailable = common_vendor.reactive({});
    return (_ctx, _cache) => {
      return {
        a: common_vendor.f(__props.baseData, (item, index, i0) => {
          return {
            a: unavailable[item.photo] ? "" : item.photo,
            b: common_vendor.t(item.name),
            c: common_vendor.t(item.introduction),
            d: item.id,
            failed: common_vendor.o(() => { unavailable[item.photo] = true; }, index)
          };
        })
      };
    };
  }
};
const Component = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__file", "pages/index/components/HotList.vue"]]);
wx.createComponent(Component);
