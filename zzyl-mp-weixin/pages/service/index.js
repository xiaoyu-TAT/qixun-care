"use strict";
const common_vendor = require("../../common/vendor.js");
const { useCatalog } = require("./catalog.js");
if (!Array) {
  const _component_NavBar = common_vendor.resolveComponent("NavBar");
  const _component_net_fail = common_vendor.resolveComponent("net-fail");
  const _component_UniFooter = common_vendor.resolveComponent("UniFooter");
  (_component_NavBar + _component_net_fail + _component_UniFooter)();
}
if (!Math) {
  List();
}
const List = () => "./components/List.js";
const _sfc_main = {
  __name: "index",
  setup(__props) {
    const { state, search, loadMore, retry } = useCatalog();
    const params = common_vendor.reactive({ name: "" });
    const capsuleBottom = common_vendor.ref();
    common_vendor.onLoad((option) => {
      common_vendor.index.getSystemInfo({
        success: () => {
          capsuleBottom.value = common_vendor.index.getMenuButtonBoundingClientRect().bottom + 55;
        }
      });
      params.name = decodeURIComponent(option.name || "");
      search(params.name);
    });
    common_vendor.onPullDownRefresh(async () => {
      await search(params.name);
      common_vendor.index.stopPullDownRefresh();
    });
    return (_ctx, _cache) => {
      return common_vendor.e({
        a: common_vendor.p({
          title: "护理服务",
          isShowBack: false,
          isShowSearch: true,
          params
        }),
        b: !state.failed
      }, !state.failed ? {
        e: common_vendor.p({
          itemData: state.items,
          moreStatus: state.status,
          loadMore,
          loading: state.loaded
        }),
        f: capsuleBottom.value + "px"
      } : {
        g: common_vendor.p({ handleToRefresh: retry })
      }, {
        h: common_vendor.p({ pagePath: "pages/service/index" })
      });
    };
  }
};
const MiniProgramPage = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__scopeId", "data-v-f6ccea2d"], ["__file", "pages/service/index.vue"]]);
wx.createPage(MiniProgramPage);
