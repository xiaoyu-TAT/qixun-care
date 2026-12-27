"use strict";
const common_vendor = require("../../common/vendor.js");
const utils_index = require("../../utils/index.js");
const booking = require("../../utils/booking.js");
const utils_validate = require("../../utils/validate.js");
const pages_api_appointment = require("../../pages/api/appointment.js");
const pages_api_family = require("../../pages/api/family.js");
require("../../utils/request.js");
require("../../utils/env.js");
if (!Array) {
  const _component_NavBar = common_vendor.resolveComponent("NavBar");
  _component_NavBar();
}
if (!Math) {
  (VisitApp + TimeSelect + PickerView + FamilyView)();
}
const VisitApp = () => "./components/VisitApp.js";
const PickerView = () => "./components/PickerView.js";
const FamilyView = () => "../../components/FamilyView/index.js";
const TimeSelect = () => "./components/TimeSelect.js";
const _sfc_main = {
  __name: "index",
  setup(__props) {
    const store = common_vendor.useStore();
    const users = store.state.user;
    const pickerPopup = common_vendor.ref();
    const time = common_vendor.ref(null);
    const familyPopup = common_vendor.ref(null);
    const formData = common_vendor.ref({});
    const form = common_vendor.ref(null);
    const nowDate = common_vendor.ref();
    const appType = users.appointmentType === 0 ? 0 : 1;
    const timeText = common_vendor.ref("");
    const isClick = common_vendor.ref(false);
    const allTimeAll = common_vendor.ref([]);
    const ispicView = common_vendor.ref(false);
    const allElderData = common_vendor.ref([]);
    const capsuleBottom = common_vendor.ref();
    common_vendor.onLoad(() => {
      common_vendor.index.getSystemInfo({
        success: () => {
          capsuleBottom.value = common_vendor.index.getMenuButtonBoundingClientRect().bottom + 12;
        }
      });
    });
    let serial = 0;
    const loading = common_vendor.ref(false);
    const failed = common_vendor.ref(false);
    const getSearchList = async () => {
      const id = ++serial;
      loading.value = true;
      failed.value = false;
      timeText.value = "";
      allTimeAll.value = [];
      try {
        const res = await pages_api_appointment.getAllList({ time: booking.dayStart(nowDate.value), type: appType });
        if (id !== serial || res.code === 401) return;
        if (res.code !== 200 || !Array.isArray(res.data)) throw new Error();
        allTimeAll.value = res.data;
      } catch {
        if (id === serial) failed.value = true;
      } finally {
        if (id === serial) loading.value = false;
      }
    };
    common_vendor.onMounted(() => {
      nowDate.value = booking.today();
      getSearchList();
    });
    const viewList = common_vendor.ref(false);
    let session = common_vendor.index.getStorageSync("token");
    common_vendor.onShow(() => {
      const current = common_vendor.index.getStorageSync("token");
      if (current === session) return;
      session = current;
      if (form.value) form.value.formData = {};
      formData.value = {};
      allElderData.value = [];
      viewList.value = false;
      return getSearchList();
    });
    const handleSub = async () => {
      if (isClick.value || loading.value) return;
      const base = form.value.formData;
      const tip = utils_index.tostTip;
      if (!base.name || !base.name.trim()) return tip("请填写预约人姓名。");
      if (!utils_validate.isPhone(base.mobile)) return tip("请填写正确的 11 位手机号。");
      if (appType === 0 && (!base.visitor || !base.visitor.trim())) return tip("请填写家人姓名。");
      if (appType === 1 && !base.linkId) return tip("请选择要探访的家人。");
      const slot = allTimeAll.value.find(item => booking.clock(item.time) === timeText.value && item.count > 0);
      if (!slot) return tip("请选择有剩余名额的时段。");
      if (slot.time <= Date.now()) {
        tip("该时段已开始，请重新选择。");
        return getSearchList();
      }
      const params = {
        type: appType,
        time: booking.requestTime(slot.time),
        name: base.name.trim(),
        mobile: base.mobile,
        ...(appType === 0 ? { visitor: base.visitor.trim() } : { elderId: base.elderId, linkId: base.linkId })
      };
      viewList.value = false;
      isClick.value = true;
      try {
        const res = await pages_api_appointment.addReservation(params);
        if (res.code === 401) return;
        if (res.code === 200) {
          tip("预约成功");
          form.value.formData = {};
          common_vendor.index.redirectTo({ url: "/subPages/appointment/list/index" });
          return;
        }
        const next = booking.reservationFailure(res);
        tip(next.tip);
        viewList.value = !!next.viewList;
        if (!next.refresh) return;
      } catch {
        tip("提交结果未知，请先到我的预约核对。");
        viewList.value = true;
      } finally {
        isClick.value = false;
      }
      return getSearchList();
    };
    const handleTime = type => {
      if (!isClick.value) pickerPopup.value.open(type);
    };
    const handleFamily = async type => {
      if (isClick.value) return;
      try {
        const res = await pages_api_family.getAllElderList();
        if (res.code === 401) return;
        if (res.code !== 200 || !Array.isArray(res.data)) throw new Error();
        if (!res.data.length) return utils_index.tostTip("请先在我的家人中绑定在住家人。");
        allElderData.value = res.data;
        familyPopup.value.popup.open(type);
      } catch {
        utils_index.tostTip("家人信息暂时无法读取，请稍后重试。");
      }
    };
    const bindPicker = val => {
      const start = booking.dayStart(val);
      if (!Number.isFinite(start) || start < booking.dayStart(booking.today())) {
        return utils_index.tostTip("预约日期无效，请重新选择。");
      }
      nowDate.value = booking.day(start);
      ispicView.value = true;
      getSearchList();
    };
    const clearTime = () => { timeText.value = ""; };
    const bindFamily = val => {
      Object.assign(form.value.formData, { visitor: val.elderName, elderId: val.elderId, linkId: val.id });
      formData.value = { elderId: val.elderId };
    };
    const getDateTime = val => { timeText.value = val; };
    const handleToLink = () => {
      common_vendor.index.navigateBack({
        delta: 1
      });
    };
    return (_ctx, _cache) => {
      return {
        a: common_vendor.p({
          title: common_vendor.unref(appType) === 0 ? "参观预约" : "探访预约",
          isShowBack: true,
          handleToLink
        }),
        b: common_vendor.sr(form, "e98dc5bd-1", {
          "k": "form"
        }),
        c: common_vendor.o(handleTime),
        d: common_vendor.o(handleFamily),
        e: common_vendor.p({
          nowDate: nowDate.value,
          formData: formData.value
        }),
        f: common_vendor.sr(time, "e98dc5bd-2", {
          "k": "time"
        }),
        g: common_vendor.o(getDateTime),
        h: common_vendor.p({
          allTimeAll: allTimeAll.value,
          selected: timeText.value,
          loading: loading.value,
          failed: failed.value
        }),
        i: common_vendor.o(handleSub),
        retry: common_vendor.o(getSearchList),
        saving: isClick.value,
        viewList: viewList.value,
        openList: common_vendor.o(() => common_vendor.index.navigateTo({ url: "/subPages/appointment/list/index" })),
        j: capsuleBottom.value + "px",
        k: common_vendor.sr(pickerPopup, "e98dc5bd-3", {
          "k": "pickerPopup"
        }),
        l: common_vendor.o(clearTime),
        m: common_vendor.o(bindPicker),
        n: common_vendor.p({
          nowDate: nowDate.value,
          ispicView: ispicView.value
        }),
        o: common_vendor.sr(familyPopup, "e98dc5bd-4", {
          "k": "familyPopup"
        }),
        p: common_vendor.o(bindFamily),
        q: common_vendor.p({
          formData: formData.value,
          allElderData: allElderData.value
        })
      };
    };
  }
};
const MiniProgramPage = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__scopeId", "data-v-e98dc5bd"], ["__file", "subPages/appointment/index.vue"]]);
wx.createPage(MiniProgramPage);
