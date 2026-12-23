"use strict";
const common_vendor = require("../../common/vendor.js");
const { useCatalog } = require("../../pages/service/catalog.js");
if (!Array) {
  const _component_NavBar = common_vendor.resolveComponent("NavBar");
  const _easycom_uni_icons2 = common_vendor.resolveComponent("uni-icons");
  const _component_net_fail = common_vendor.resolveComponent("net-fail");
  (_component_NavBar + _easycom_uni_icons2 + _component_net_fail)();
}
const _easycom_uni_icons = () => "../../uni_modules/uni-icons/components/uni-icons/uni-icons.js";
if (!Math) {
  (_easycom_uni_icons + List + DeletePopup)();
}
const List = () => "./components/List.js";
const DeletePopup = () => "../../components/Operate/index.js";
const _sfc_main = {
  __name: "index",
  setup(__props) {
    const { state, search, clear, loadMore, retry } = useCatalog();
    const deleteRef = common_vendor.ref(null);
    const keyword = common_vendor.ref("");
    const capsuleBottom = common_vendor.ref();
    const searchHistoryData = common_vendor.ref([]);
    const updateKeyword = (value) => {
      keyword.value = value;
      const name = value.trim();
      if (name) search(name);
      else clear();
    };
    common_vendor.onLoad((option) => {
      common_vendor.index.getSystemInfo({
        success: () => {
          capsuleBottom.value = common_vendor.index.getMenuButtonBoundingClientRect().bottom + 10;
        }
      });
      updateKeyword(decodeURIComponent(option.name || ""));
    });
    common_vendor.onShow(() => {
      searchHistoryData.value = (common_vendor.index.getStorageSync("historyData") || []).slice(0, 10);
    });
    const subDelete = () => {
      common_vendor.index.removeStorage({ key: "historyData" });
      searchHistoryData.value = [];
      deleteRef.value.popup.close();
    };
    const showResults = (value) => {
      const name = value.trim();
      if (!name) return;
      const history = searchHistoryData.value.filter(item => item !== name);
      common_vendor.index.setStorageSync("historyData", [name, ...history].slice(0, 10));
      common_vendor.index.redirectTo({
        url: `/pages/service/index?name=${encodeURIComponent(name)}`
      });
    };
    const handleToLink = () => {
      common_vendor.index.redirectTo({ url: "/pages/service/index" });
    };
    return (_ctx, _cache) => {
      const showHistory = !keyword.value.trim() && searchHistoryData.value.length > 0;
      return common_vendor.e({
        a: common_vendor.p({
          title: "搜索护理服务",
          isShowBack: true,
          handleToLink
        }),
        b: !state.failed
      }, !state.failed ? common_vendor.e({
        c: common_vendor.p({ type: "search", size: "18" }),
        d: common_vendor.o(event => updateKeyword(event.detail.value)),
        e: keyword.value,
        f: !!keyword.value
      }, keyword.value ? {
        g: common_vendor.o(() => updateKeyword("")),
        h: common_vendor.p({ type: "clear", size: "18" })
      } : {}, {
        i: common_vendor.n(keyword.value.trim() ? "font-col" : ""),
        j: common_vendor.o(() => showResults(keyword.value)),
        m: common_vendor.o(showResults),
        o: common_vendor.p({
          itemData: state.items,
          moreStatus: state.status,
          loadMore,
          keyword: keyword.value.trim()
        }),
        noMatches: state.loaded && state.items.length === 0,
        p: showHistory
      }, showHistory ? {
        q: common_vendor.o(() => deleteRef.value.popup.open()),
        r: common_vendor.f(searchHistoryData.value, (item, index) => {
          return {
            a: common_vendor.t(item.length > 10 ? item.substring(0, 10) + "..." : item),
            b: index,
            c: common_vendor.o(() => showResults(item), index)
          };
        })
      } : {}, {
        s: capsuleBottom.value + "px"
      }) : {
        t: common_vendor.p({ handleToRefresh: retry })
      }, {
        v: common_vendor.sr(deleteRef, "e87c614f-6", { "k": "deleteRef" }),
        w: common_vendor.o(subDelete),
        x: common_vendor.p({ errorTipText: { title: "", text: "确定要清空搜索记录吗？" } })
      });
    };
  }
};
const MiniProgramPage = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__scopeId", "data-v-e87c614f"], ["__file", "subPages/search/index.vue"]]);
wx.createPage(MiniProgramPage);
