"use strict";
const common_vendor = require("../../../../common/vendor.js");
if (!Array) {
  const _easycom_uni_load_more2 = common_vendor.resolveComponent("uni-load-more");
  _easycom_uni_load_more2();
}
const _easycom_uni_load_more = () => "../../../../uni_modules/uni-load-more/components/uni-load-more/uni-load-more.js";
if (!Math) {
  (_easycom_uni_load_more + EmptyPage)();
}
const EmptyPage = () => "../../../../components/EmptyPage/index.js";
const _sfc_main = {
  __name: "list",
  props: {
    activeIndex: Number,
    itemData: {
      type: Array,
      default: () => []
    },
    moreStatus: {
      type: String,
      default: "noMore"
    },
    loading: {
      type: Boolean,
      default: false
    }
  },
  emits: ["setTabIndex", "handleCancel", "onReachBottom"],
  setup(__props, { emit }) {
    const scrollinto = common_vendor.ref("tab0");
    const emptyInfo = common_vendor.ref("暂无符合条件的预约");
    const contentText = common_vendor.ref({
      // 加载状态说明
      contentdown: "上拉加载更多",
      contentrefresh: "努力加载中...",
      contentnomore: "- 没有更多了 -"
    });
    const capsuleBottom = common_vendor.ref();
    common_vendor.onLoad(() => {
      common_vendor.index.getSystemInfo({
        success: () => {
          capsuleBottom.value = common_vendor.index.getMenuButtonBoundingClientRect().bottom + 12;
        }
      });
    });
    const changeTab = index => {
      if (__props.activeIndex !== index) emit("setTabIndex", index);
    };
    const scrolltoupperHandle = () => emit("onReachBottom");
    return (_ctx, _cache) => {
      return common_vendor.e({
        a: common_vendor.f(["全部", "待到访"], (item, index2, i0) => {
          return {
            a: common_vendor.t(item),
            b: index2,
            c: common_vendor.n(__props.activeIndex === index2 ? "active" : ""),
            d: common_vendor.o(($event) => changeTab(index2), index2)
          };
        }),
        b: common_vendor.n(__props.activeIndex === 1 ? "active" : ""),
        c: scrollinto.value,
        d: common_vendor.f(__props.itemData, item => ({
          a: item.time.slice(0, 10).replace(/-/g, "."),
          b: item.type === 0 ? "参观预约" : "探访预约",
          c: item.type === 0 ? "tagApp" : "tagLook",
          d: item.mobile,
          e: item.time.slice(11, 16),
          f: item.status === 0,
          status: ["待到访", "已完成", "已取消", "已过期"][item.status],
          k: item.name,
          l: item.visitor,
          m: item.cancellable,
          n: common_vendor.o(() => emit("handleCancel", item.id), item.id),
          s: item.id
        })),
        e: __props.itemData.length > 6
      }, __props.itemData.length > 6 ? {
        f: common_vendor.p({
          status: __props.moreStatus,
          ["content-text"]: contentText.value
        })
      } : {}, {
        g: common_vendor.o(scrolltoupperHandle),
        h: __props.itemData.length === 0 && __props.loading
      }, __props.itemData.length === 0 && __props.loading ? {
        i: common_vendor.p({
          emptyInfo: emptyInfo.value
        })
      } : {}, {
        j: capsuleBottom.value + "px"
      });
    };
  }
};
const Component = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__file", "subPages/appointment/list/components/list.vue"]]);
wx.createComponent(Component);
