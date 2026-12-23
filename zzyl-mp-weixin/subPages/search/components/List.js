"use strict";
const common_vendor = require("../../../common/vendor.js");
if (!Array) {
  const _easycom_uni_icons2 = common_vendor.resolveComponent("uni-icons");
  const _easycom_uni_load_more2 = common_vendor.resolveComponent("uni-load-more");
  (_easycom_uni_icons2 + _easycom_uni_load_more2)();
}
const _easycom_uni_icons = () => "../../../uni_modules/uni-icons/components/uni-icons/uni-icons.js";
const _easycom_uni_load_more = () => "../../../uni_modules/uni-load-more/components/uni-load-more/uni-load-more.js";
if (!Math) {
  (_easycom_uni_icons + _easycom_uni_load_more)();
}
const _sfc_main = {
  __name: "List",
  props: {
    // 列表数据
    itemData: {
      type: Array,
      default: () => []
    },
    moreStatus: {
      type: String,
      default: "noMore"
    },
    loadMore: Function,
    keyword: {
      type: String,
      default: ""
    }
  },
  emits: ["handleList"],
  setup(__props, { emit }) {
    const contentText = common_vendor.ref({
      // 加载状态说明
      contentdown: "点击或上拉加载更多",
      contentrefresh: "努力加载中...",
      contentnomore: "- 没有更多了 -"
    });
    return (_ctx, _cache) => {
      return common_vendor.e({
        a: __props.itemData.length > 0
      }, __props.itemData.length > 0 ? common_vendor.e({
        b: common_vendor.f(__props.itemData, (item, index, i0) => {
          const start = item.name.toLowerCase().indexOf(__props.keyword.toLowerCase());
          const end = start + __props.keyword.length;
          return {
            a: "4aba5fa0-0-" + i0,
            prefix: start < 0 ? item.name : item.name.slice(0, start),
            match: start < 0 ? "" : item.name.slice(start, end),
            suffix: start < 0 ? "" : item.name.slice(end),
            c: item.id,
            d: common_vendor.o(() => emit("handleList", item.name), index)
          };
        }),
        c: common_vendor.p({
          type: "search",
          size: "16"
        }),
        d: __props.itemData.length > 6
      }, __props.itemData.length > 6 ? {
        load: common_vendor.o(__props.loadMore),
        e: common_vendor.p({
          status: __props.moreStatus,
          ["content-text"]: contentText.value
        })
      } : {}) : {});
    };
  }
};
const Component = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__file", "subPages/search/components/List.vue"]]);
wx.createComponent(Component);
