"use strict";
const common_vendor = require("../../common/vendor.js");
const utils_index = require("../../utils/index.js");
const pages_api_family = require("../api/family.js");
const pages_api_service = require("../api/service.js");
require("../../utils/request.js");
require("../../utils/env.js");
if (!Array) {
  const _component_NavBar = common_vendor.resolveComponent("NavBar");
  const _component_net_fail = common_vendor.resolveComponent("net-fail");
  (_component_NavBar + _component_net_fail)();
}
if (!Math) {
  (PickerView + FamilyView + LookPopup)();
}
const LookPopup = () => "../../components/Binding/index.js";
const FamilyView = () => "../../components/FamilyView/index.js";
const PickerView = () => "./components/PickerView.js";
const _sfc_main = {
  __name: "details",
  setup(__props) {
    const store = common_vendor.useStore();
    const users = store.state.user;
    let token = common_vendor.index.getStorageSync("token");
    const routes = getCurrentPages();
    const curRoute = routes[routes.length - 1].route;
    const baseData = common_vendor.ref({});
    const imageFailed = common_vendor.ref(false);
    const formData = common_vendor.ref({});
    const netStatus = common_vendor.ref(true);
    const offShelf = common_vendor.ref(false);
    const goodsId = common_vendor.ref(null);
    const isClick = common_vendor.ref(false);
    const familyPopup = common_vendor.ref(null);
    const allElderData = common_vendor.ref([]);
    const pickerPopup = common_vendor.ref();
    const nowDate = common_vendor.ref(null);
    const popupLook = common_vendor.ref(null);
    const capsuleBottom = common_vendor.ref();
    const selecting = common_vendor.ref(false);
    const ispicView = common_vendor.ref(false);
    const serviceVal = common_vendor.ref("service");
    common_vendor.onLoad((option) => {
      common_vendor.index.getSystemInfo({
        success: () => {
          capsuleBottom.value = common_vendor.index.getMenuButtonBoundingClientRect().bottom + 11;
        }
      });
      const id = option.id || users.goodsData.id;
      if (!/^[1-9]\d*$/.test(String(id))) {
        netStatus.value = false;
        offShelf.value = true;
        return;
      }
      goodsId.value = id;
      getData();
    });
    common_vendor.onShow(() => {
      isClick.value = false;
      const session = common_vendor.index.getStorageSync("token");
      if (token !== session || users.isOrderType) {
        token = session;
        formData.value = {};
        nowDate.value = null;
        allElderData.value = [];
        store.commit("user/setOrderType", false);
        if (goodsId.value) getData();
      }
    });
    const login = () => {
      store.commit("setRouter", curRoute);
      common_vendor.index.navigateTo({ url: "/pages/login/index" });
    };
    const handleFamily = async type => {
      if (!token) return login();
      if (selecting.value || isClick.value) return;
      selecting.value = true;
      try {
        const res = await pages_api_family.getAllElderList();
        if (res.code === 401) return;
        if (res.code !== 200 || !Array.isArray(res.data)) throw new Error();
        allElderData.value = res.data;
        if (!res.data.length) popupLook.value.popup.open();
        else familyPopup.value.popup.open(type);
      } catch {
        utils_index.tostTip("家人信息暂时无法读取，请稍后重试。");
      } finally {
        selecting.value = false;
      }
    };
    const closePicView = () => {
      ispicView.value = false;
    };
    let serial = 0;
    const getData = async () => {
      const current = ++serial;
      try {
        const res = await pages_api_service.goodsDetail(goodsId.value);
        if (current !== serial) return;
        offShelf.value = res.code === 404;
        if (res.code !== 200 || !res.data) {
          netStatus.value = false;
          return;
        }
        baseData.value = res.data;
        store.commit("user/setGoodsData", baseData.value);
        imageFailed.value = false;
        netStatus.value = true;
      } catch {
        if (current === serial) netStatus.value = false;
      }
    };
    const handleToRefresh = () => {
      getData();
    };
    const handleTime = type => {
      if (!token) return login();
      if (isClick.value) return;
      if (!nowDate.value) {
        const now = new Date();
        pickerPopup.value.getMon(now);
        pickerPopup.value.getDate(now);
        pickerPopup.value.getHour(now);
        pickerPopup.value.getMins(now);
      }
      pickerPopup.value.popup.open(type);
      ispicView.value = true;
    };
    const handleSub = () => {
      if (isClick.value || baseData.value.canOrder === false) return;
      if (!token) return login();
      const { linkId, elderId } = formData.value;
      if (!linkId || !elderId) return utils_index.tostTip("请选择服务家人。");
      if (!nowDate.value) return utils_index.tostTip("请选择期望服务时间。");
      const serviceTime = nowDate.value.replace(/\./g, "-") + ":00";
      const planned = Date.parse(serviceTime.replace(" ", "T") + "+08:00");
      if (!Number.isFinite(planned) || planned <= Date.now()) return utils_index.tostTip("请重新选择之后的服务时间。");
      isClick.value = true;
      // 关联编号仅保存在内存中，确认页读取后立即清除。
      store.commit("user/setGoodsData", {
        ...baseData.value, selection: { projectId: baseData.value.id, elderId, linkId, serviceTime }
      });
      common_vendor.index.navigateTo({
        url: "/pages/service/orderVerify",
        fail() {
          store.commit("user/setGoodsData", baseData.value);
          isClick.value = false;
          utils_index.tostTip("确认页暂时无法打开，请重试。");
        }
      });
    };
    const bindPicker = (val, time) => {
      const pad = n => String(n).padStart(2, "0");
      const [day, clock] = val.split(" ");
      const [hour, minutes] = clock.split(":");
      nowDate.value = day.split(".").map(pad).join(".") + " " + pad(time ? time.hour : hour) + ":" + pad(time ? time.mins : minutes);
    };
    const bindFamily = val => {
      formData.value = { name: val.elderName, elderId: val.elderId, linkId: val.id };
    };
    const handleToLink = () => {
      const previous = routes[routes.length - 2];
      if (previous && previous.route === "pages/service/index") {
        common_vendor.index.navigateBack();
        return;
      }
      common_vendor.index.reLaunch({
        url: `/pages/service/index`
      });
    };
    return (_ctx, _cache) => {
      return common_vendor.e({
        a: common_vendor.p({
          title: "服务详情",
          isShowBack: true,
          handleToLink
        }),
        b: netStatus.value,
        ready: !!baseData.value.id,
        offShelf: offShelf.value,
        login: common_vendor.o(login),
        guest: !token,
        saving: isClick.value,
        backToList: common_vendor.o(handleToLink),
        canOrder: netStatus.value && !!baseData.value.id && baseData.value.canOrder !== false
      }, netStatus.value ? common_vendor.e({
        c: imageFailed.value ? "" : baseData.value.image,
        imageError: common_vendor.o(() => { imageFailed.value = true; }),
        d: common_vendor.t(baseData.value.name),
        e: common_vendor.t(baseData.value.nursingRequirement),
        f: baseData.value.price == null ? "" : common_vendor.t(utils_index.decimalsReplenish(baseData.value.price)),
        g: common_vendor.t(baseData.value.unit),
        h: formData.value.name
      }, formData.value.name ? {
        i: common_vendor.t(formData.value.name)
      } : {}, {
        j: common_vendor.o(($event) => handleFamily("bottom")),
        k: nowDate.value
      }, nowDate.value ? {
        l: common_vendor.t(nowDate.value)
      } : {}, {
        m: common_vendor.o(($event) => handleTime("bottom")),
        n: capsuleBottom.value + "px"
      }) : {
        o: common_vendor.p({
          handleToRefresh
        })
      }, {
        p: common_vendor.o(handleSub),
        q: common_vendor.sr(pickerPopup, "8d98c490-2", {
          "k": "pickerPopup"
        }),
        r: common_vendor.o(bindPicker),
        s: common_vendor.o(closePicView),
        t: common_vendor.p({
          nowDate: nowDate.value,
          ispicView: ispicView.value
        }),
        v: common_vendor.sr(familyPopup, "8d98c490-3", {
          "k": "familyPopup"
        }),
        w: common_vendor.o(bindFamily),
        x: common_vendor.p({
          serviceVal: serviceVal.value,
          formData: formData.value,
          allElderData: allElderData.value
        }),
        y: common_vendor.sr(popupLook, "8d98c490-4", {
          "k": "popupLook"
        })
      });
    };
  }
};
const MiniProgramPage = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__scopeId", "data-v-8d98c490"], ["__file", "pages/service/details.vue"]]);
wx.createPage(MiniProgramPage);
