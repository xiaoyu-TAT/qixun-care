"use strict";
const common_vendor = require("../../common/vendor.js");
const { useCurrentOrder } = require("./current.js");
const { heading } = require("../records.js");
const { reviewOrder } = require("../../pages/api/order.js");
const { tostTip } = require("../../utils/index.js");
const _sfc_main = {
  __name: "details",
  setup() {
    const rating = common_vendor.ref(0);
    const reviewNote = common_vendor.ref("");
    const saving = common_vendor.ref(false);
    const { state, load } = useCurrentOrder(() => {
      rating.value = 0;
      reviewNote.value = "";
    });
    const submitReview = async () => {
      const order = state.order;
      if (saving.value || !order || order.status !== 1 || !order.canReview) return;
      if (!rating.value) return tostTip("请先为本次服务评分。");
      const note = reviewNote.value.trim();
      if (note.length > 200) return tostTip("评价不能超过 200 个字符。");
      saving.value = true;
      try {
        const res = await reviewOrder(order.id, { rating: rating.value, reviewNote: note });
        if (order !== state.order || res.code === 401) return;
        if (res.code === 200) tostTip("评价已提交");
        else if (res.code === 409 || res.code === 403) tostTip("订单或家属关联已变化，请核对最新记录。");
        else return tostTip("暂时无法提交评价，请稍后重试。");
        await load();
      } catch {
        if (order === state.order) tostTip("提交结果未知，请下拉刷新后核对。");
      } finally {
        saving.value = false;
      }
    };
    return () => ({
      ...heading("订单详情"),
      order: state.order,
      loading: state.loading,
      pending: !!state.order && state.order.status === 0,
      retry: common_vendor.o(load),
      saving: saving.value,
      reviewNote: reviewNote.value,
      stars: common_vendor.f([1, 2, 3, 4, 5], value => ({
        value, selected: value === rating.value,
        choose: common_vendor.o(() => { if (!saving.value) rating.value = value; }, value)
      })),
      inputReview: common_vendor.o(event => {
        if (!saving.value) reviewNote.value = event.detail.value;
      }),
      submitReview: common_vendor.o(submitReview),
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
