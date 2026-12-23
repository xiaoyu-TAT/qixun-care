"use strict";
const common_vendor = require("../../common/vendor.js");
const pages_api_login = require("../api/login.js");
require("../../utils/request.js");
require("../../utils/env.js");
const loginMessages = new Set([
  "微信登录配置有误，请联系管理员检查小程序配置。",
  "微信登录请求频繁，请稍后再试。",
  "微信暂时限制了本次登录，请核对微信账号状态后重试。"
]);
if (!Array) {
  const _easycom_uni_popup2 = common_vendor.resolveComponent("uni-popup");
  _easycom_uni_popup2();
}
const _easycom_uni_popup = () => "../../uni_modules/uni-popup/components/uni-popup/uni-popup.js";
if (!Math) {
  (NavBar + _easycom_uni_popup)();
}
const NavBar = () => "../../components/Navbar/index.js";
const _sfc_main = {
  __name: "index",
  setup(__props) {
    const store = common_vendor.useStore();
    const popup = common_vendor.ref();
    const router = common_vendor.ref(store.state.router);
    const capsuleBottom = common_vendor.ref();
    common_vendor.onLoad(() => {
      common_vendor.index.getSystemInfo({
        success: () => {
          capsuleBottom.value = common_vendor.index.getMenuButtonBoundingClientRect().bottom + 12;
        }
      });
    });
    const loggingIn = common_vendor.ref(false);
    const showLoginError = (content) => {
      loggingIn.value = false;
      common_vendor.index.showModal({ title: "暂时无法登录", content, showCancel: false });
    };
    const submitLogin = async (code) => {
      let res;
      try {
        res = await pages_api_login.login(code);
      } catch {
        showLoginError("登录失败，请检查网络后重试。");
        return;
      }
      if (res.code === 400 || res.msg === "微信登录凭证校验失败，请重新登录") {
        showLoginError("微信登录凭证无效，请重新登录。");
        return;
      }
      if (res.msg === "尚未配置微信小程序登录，请联系管理员") {
        showLoginError("微信登录尚未配置，请联系管理员。");
        return;
      }
      if (res.code !== 200 || !res.data || !res.data.token) {
        showLoginError(loginMessages.has(res.msg) ? res.msg : "登录服务暂时不可用，请稍后重试。若问题持续，请联系管理员。");
        return;
      }
      common_vendor.index.setStorageSync("token", res.data.token);
      common_vendor.index.setStorageSync("nickName", res.data.nickName);
      common_vendor.index.showToast({ title: "登录成功", duration: 1e3, icon: "none" });
      const pages = getCurrentPages();
      const previous = pages[pages.length - 2];
      store.commit("setRouter", null);
      // 直接返回已有页面，只有被替换的来源页才需要重新打开。
      if (previous && (!router.value || previous.route === router.value)) {
        common_vendor.index.navigateBack({ delta: 1 });
      } else {
        common_vendor.index.redirectTo({ url: "/" + (router.value || "pages/index/index") });
      }
    };
    const handleLogin = () => {
      if (loggingIn.value) return;
      loggingIn.value = true;
      const fail = () => showLoginError("微信登录失败，请稍后重新登录。");
      common_vendor.wx$1.login({
        success({ code }) {
          if (code) submitLogin(code);
          else fail();
        },
        fail
      });
    };
    const handleClose = () => {
      popup.value.close();
    };
    const handleToLink = () => {
      common_vendor.index.navigateBack({
        delta: 1
      });
    };
    return (_ctx, _cache) => {
      return {
        a: common_vendor.p({
          title: "登录",
          isShowBack: true,
          handleToLink
        }),
        b: common_vendor.o(handleLogin),
        loggingIn: loggingIn.value,
        c: common_vendor.o(handleClose),
        d: common_vendor.o(handleLogin),
        e: common_vendor.sr(popup, "d08ef7d4-1", {
          "k": "popup"
        }),
        f: common_vendor.p({
          type: "bottom",
          ["safe-area"]: false
        }),
        g: capsuleBottom.value + "px"
      };
    };
  }
};
const MiniProgramPage = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__scopeId", "data-v-d08ef7d4"], ["__file", "pages/login/index.vue"]]);
wx.createPage(MiniProgramPage);
