"use strict";
const common_vendor = require("../../../common/vendor.js");
const pages_api_appointment = require("../../api/appointment.js");
const pages_api_family = require("../../api/family.js");
require("../../../utils/request.js");
require("../../../utils/env.js");
if (!Math) {
  (VisitPopup + LookPopup)();
}
const VisitPopup = () => "./VisitPopup.js";
const LookPopup = () => "../../../components/Binding/index.js";
const _sfc_main = {
  __name: "Appointment",
  setup(__props) {
    const store = common_vendor.useStore();
    const popupVisit = common_vendor.ref(null);
    const popupLook = common_vendor.ref(null);
    const isClick = common_vendor.ref(false);
    const handleVisit = async type => {
      if (isClick.value) return;
      if (!common_vendor.index.getStorageSync("token")) {
        common_vendor.index.navigateTo({ url: "/pages/login/index" });
        return;
      }
      isClick.value = true;
      try {
        const res = await pages_api_appointment.cancelCount();
        if (res.code === 401) return;
        if (res.code !== 200 || !Number.isInteger(res.data)) throw new Error();
        if (res.data >= 3) return popupVisit.value.popup.open();
        if (type === 1) {
          const family = await pages_api_family.getAllElderList();
          if (family.code === 401) return;
          if (family.code !== 200 || !Array.isArray(family.data)) throw new Error();
          if (!family.data.length) return popupLook.value.popup.open();
        }
        store.commit("user/setAppointmentType", type);
        common_vendor.index.navigateTo({ url: "/subPages/appointment/index" });
      } catch {
        common_vendor.index.showToast({ title: "预约信息暂时无法读取，请稍后重试。", icon: "none" });
      } finally {
        isClick.value = false;
      }
    };
    return (_ctx, _cache) => {
      return {
        a: common_vendor.o(($event) => handleVisit(1)),
        b: common_vendor.o(($event) => handleVisit(0)),
        c: common_vendor.sr(popupVisit, "da69f72e-0", {
          "k": "popupVisit"
        }),
        d: common_vendor.sr(popupLook, "da69f72e-1", {
          "k": "popupLook"
        })
      };
    };
  }
};
const Component = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__file", "pages/index/components/Appointment.vue"]]);
wx.createComponent(Component);
