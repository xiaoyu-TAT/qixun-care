"use strict";
const common_vendor = require("../../common/vendor.js");
const { tostTip, decimalsReplenish } = require("../../utils/index.js");
const { checkOrder, submitOrder } = require("../api/service.js");
const _sfc_main = {
  __name: "orderVerify",
  setup() {
    const store = common_vendor.useStore();
    const quote = common_vendor.ref(null);
    const loading = common_vendor.ref(false);
    const saving = common_vendor.ref(false);
    const message = common_vendor.ref("");
    const top = common_vendor.index.getMenuButtonBoundingClientRect().bottom + 12;
    let selection;
    let requestId;
    const session = common_vendor.index.getStorageSync("token");
    const sameSession = () => {
      if (session && session === common_vendor.index.getStorageSync("token")) return true;
      selection = null;
      quote.value = null;
      message.value = "登录状态已变化，请返回重新选择家人。";
      return false;
    };
    common_vendor.onShow(sameSession);
    const back = () => {
      if (getCurrentPages().length > 1) common_vendor.index.navigateBack({ delta: 1 });
      else common_vendor.index.redirectTo({ url: "/pages/service/index" });
    };
    const refresh = async () => {
      if (!sameSession() || !selection || loading.value || saving.value) return;
      loading.value = true;
      message.value = "";
      quote.value = null;
      try {
        const res = await checkOrder(selection);
        if (!sameSession() || res.code === 401) return;
        if (res.code !== 200 || !res.data) {
          message.value = res.code === 403 ? "家属关联或入住期限已变更，请返回重新选择。" :
            "无法核对当前项目，请检查已提交订单、服务时间及项目状态。";
          return;
        }
        quote.value = res.data;
        // 同一次确认的网络重试共用请求号，重新获取报价后才产生新号。
        requestId = "wx-order-" + Date.now().toString(36) + "-" + Math.random().toString(36).slice(2);
      } catch {
        message.value = "暂时无法核对订单，请稍后重试。";
      } finally {
        loading.value = false;
      }
    };
    common_vendor.onLoad(() => {
      const { selection: current, ...project } = store.state.user.goodsData;
      store.commit("user/setGoodsData", project);
      if (!current || current.projectId !== project.id) {
        message.value = "订单信息已失效，请返回护理项目重新选择。";
        return;
      }
      selection = current;
      return refresh();
    });
    const submit = async () => {
      if (!sameSession() || !quote.value || saving.value) return;
      saving.value = true;
      try {
        const result = await submitOrder({
          ...selection, requestId,
          expectedName: quote.value.projectName,
          expectedUnit: quote.value.unit || "",
          expectedAmount: Number(quote.value.amount).toFixed(2)
        });
        if (!sameSession() || result.code === 401) return;
        if (result.code === 200 && result.data && Number.isSafeInteger(result.data.id)) {
          quote.value = null;
          selection = null;
          store.commit("user/setOrderType", true);
          common_vendor.index.redirectTo({
            url: "/subPages/order/details?id=" + result.data.id,
            fail() { message.value = "订单已提交，请到我的订单查看。"; }
          });
          return;
        }
        if ([400, 403, 409].includes(result.code)) {
          quote.value = null;
          message.value = "服务信息或费用有变化，请先查看我的订单，再重新核对。";
          return;
        }
        tostTip("未能提交，请核对我的订单后重试。");
      } catch {
        tostTip("提交结果未知，请先到我的订单核对。");
      } finally {
        saving.value = false;
      }
    };
    return () => ({
      a: common_vendor.p({ title: "确认订单", isShowBack: true, handleToLink: back }),
      top: top + "px", quote: quote.value, message: message.value,
      price: quote.value ? decimalsReplenish(quote.value.amount) : "",
      loading: loading.value, saving: saving.value,
      submit: common_vendor.o(submit), retry: common_vendor.o(refresh),
      canRetry: !!selection, back: common_vendor.o(back)
    });
  }
};
const MiniProgramPage = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__scopeId", "data-v-c401c9b4"], ["__file", "pages/service/orderVerify.vue"]]);
wx.createPage(MiniProgramPage);
