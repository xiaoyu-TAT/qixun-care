"use strict";
const common_vendor = require("../../common/vendor.js");
const utils_index = require("../../utils/index.js");
const utils_validate = require("../../utils/validate.js");
const pages_api_family = require("../api/family.js");
const pages_api_login = require("../api/login.js");
require("../../utils/request.js");
require("../../utils/env.js");
if (!Array) {
  const _component_NavBar = common_vendor.resolveComponent("NavBar");
  _component_NavBar();
}
if (!Math) {
  BoundForm();
}
const BoundForm = () => "./components/BoundForm.js";
const _sfc_main = {
  __name: "binding",
  setup(__props) {
    const store = common_vendor.useStore();
    const form = common_vendor.ref({});
    const isClick = common_vendor.ref(false);
    const phoneState = common_vendor.ref("loading");
    const savingPhone = common_vendor.ref(false);
    const pages = getCurrentPages();
    const page = common_vendor.ref();
    const capsuleBottom = common_vendor.ref();
    common_vendor.onLoad(() => {
      common_vendor.index.getSystemInfo({
        success: () => {
          capsuleBottom.value = common_vendor.index.getMenuButtonBoundingClientRect().bottom + 12;
        }
      });
      page.value = pages[pages.length - 1].options;
    });
    const checkPhone = async () => {
      if (savingPhone.value) return;
      phoneState.value = "loading";
      try {
        const res = await pages_api_login.getPhoneStatus();
        if (res.code === 401) return;
        if (res.code === 200 && typeof res.data === "boolean") {
          phoneState.value = res.data ? "bound" : "unbound";
        } else {
          phoneState.value = "failed";
        }
      } catch {
        phoneState.value = "failed";
      }
    };
    common_vendor.onShow(checkPhone);
    const showPhoneError = (content) => {
      common_vendor.index.showModal({ title: "未能绑定手机号", content, showCancel: false });
    };
    const authorizePhone = async ({ detail = {} }) => {
      if (savingPhone.value) return;
      const { errMsg = "", code } = detail;
      if (errMsg.includes("no permission")) {
        showPhoneError("当前小程序没有手机号验证权限，请联系管理员开通。你仍可使用其他无需手机号的功能。");
        return;
      }
      if (errMsg.includes("user deny") || errMsg.includes("cancel") || (errMsg === "getPhoneNumber:ok" && !code)) {
        showPhoneError("未取得手机号授权，请重新选择合同登记的家属手机号并允许授权。");
        return;
      }
      if (errMsg !== "getPhoneNumber:ok") {
        showPhoneError("微信手机号验证暂时不可用，请稍后重试。若问题持续，请联系管理员。");
        return;
      }
      savingPhone.value = true;
      try {
        const res = await pages_api_login.bindPhone(code);
        if (res.code === 401) return;
        if (res.code === 200 && res.data === true) {
          phoneState.value = "bound";
          utils_index.tostTip("手机号已绑定");
        } else if (res.code === 400 || res.msg === "微信手机号校验失败，请重新授权") {
          showPhoneError("手机号验证失败，请重新授权。");
        } else {
          showPhoneError("手机号绑定服务暂时不可用，请稍后重试。若问题持续，请联系管理员。");
        }
      } catch {
        showPhoneError("请检查网络后重新授权手机号。");
      } finally {
        savingPhone.value = false;
      }
    };
    const handleSub = async () => {
      if (phoneState.value !== "bound" || savingPhone.value) return;
      if (!isClick.value) {
        isClick.value = true;
        const baseData = form.value.formData;
        if (baseData.name === "" || !baseData.name) {
          utils_index.tostTip("绑定内容不能为空");
          isClick.value = false;
          return false;
        }
        if (baseData.idCard === "" || !baseData.idCard) {
          utils_index.tostTip("绑定内容不能为空");
          isClick.value = false;
          return false;
        }
        if (baseData.remark === "" || !baseData.remark) {
          utils_index.tostTip("绑定内容不能为空");
          isClick.value = false;
          return false;
        }
        if (!utils_validate.validateIdentityCard(baseData.idCard)) {
          isClick.value = false;
          utils_index.tostTip("身份证号格式错误");
          return false;
        }
        await pages_api_family.elderBinging(baseData).then((res) => {
          if (res.code === 200) {
            utils_index.tostTip("绑定成功");
            form.value.clearFrom();
            setTimeout(() => {
              store.commit("setFootStatus", 1);
              common_vendor.index.navigateTo({
                url: "/pages/family/index"
              });
            }, 500);
          } else if (res.code !== 401) {
            utils_index.tostTip(res.msg || "绑定失败，请核对入住信息后重试。");
          }
        }).catch(() => {
          utils_index.tostTip("绑定失败，请检查网络后重试。");
        }).finally(() => {
          isClick.value = false;
        });
      }
    };
    const handleToLink = () => {
      if (page.value.str !== "home") {
        store.commit("setFootStatus", 1);
      }
      common_vendor.index.navigateBack({
        delta: 1
      });
    };
    return (_ctx, _cache) => {
      return {
        a: common_vendor.p({
          title: "绑定家人",
          isShowBack: true,
          handleToLink
        }),
        b: common_vendor.sr(form, "71f9d140-1", {
          "k": "form"
        }),
        c: common_vendor.o(_ctx.handleTime),
        d: common_vendor.o(_ctx.handleFamily),
        e: common_vendor.p({
          nowDate: _ctx.nowDate
        }),
        f: common_vendor.o(handleSub),
        g: capsuleBottom.value + "px",
        phoneState: phoneState.value,
        savingPhone: savingPhone.value,
        authorizePhone: common_vendor.o(authorizePhone),
        retryPhone: common_vendor.o(checkPhone)
      };
    };
  }
};
const MiniProgramPage = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__scopeId", "data-v-71f9d140"], ["__file", "pages/family/binding.vue"]]);
wx.createPage(MiniProgramPage);
