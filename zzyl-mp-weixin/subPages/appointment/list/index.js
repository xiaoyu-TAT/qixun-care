"use strict";
const common_vendor = require("../../../common/vendor.js");
const { useMemberList } = require("../../../utils/memberList.js");
const pages_api_appointment = require("../../../pages/api/appointment.js");
require("../../../utils/request.js");
require("../../../utils/env.js");
if (!Array) {
  const _component_NavBar = common_vendor.resolveComponent("NavBar");
  const _component_net_fail = common_vendor.resolveComponent("net-fail");
  (_component_NavBar + _component_net_fail)();
}
if (!Math) {
  (List + CancelPopup)();
}
const CancelPopup = () => "./components/CancelPopup.js";
const List = () => "./components/list.js";
const _sfc_main = {
  __name: "index",
  setup(__props) {
    const store = common_vendor.useStore();
    const users = store.state.user;
    const cancel = common_vendor.ref(null);
    const { state, refresh, load, retry } = useMemberList(pages_api_appointment.getList);
    const activeIndex = common_vendor.ref(0);
    const errorTipText = common_vendor.ref({ title: "取消预约", text: "" });
    const toast = title => common_vendor.index.showToast({ title, icon: "none" });
    let selected;
    let busy = false;
    common_vendor.onMounted(() => refresh());
    const setTabIndex = index => {
      selected = null;
      activeIndex.value = index;
      return refresh(index === 1 ? { status: 0 } : {});
    };
    const handleCancel = async id => {
      const row = state.rows.find(item => item.id === id && item.cancellable);
      if (busy || !row) return;
      selected = null;
      busy = true;
      try {
        const res = await pages_api_appointment.cancelCount();
        if (res.code === 401 || !state.rows.includes(row)) return;
        if (res.code !== 200 || !Number.isInteger(res.data)) throw new Error();
        selected = row;
        const warning = res.data >= 2 ? "取消后今天无法再预约。" : "当天取消 3 次后，当天无法再预约。";
        errorTipText.value = { title: "取消预约", text: warning + "确认取消 " + row.time.slice(0, 16) + " 的预约？" };
        cancel.value.popup.open();
      } catch {
        selected = null;
        toast("取消次数暂时无法读取，请稍后重试。");
      } finally {
        busy = false;
      }
    };
    const subCancel = async () => {
      if (busy || !selected || !state.rows.includes(selected)) return;
      const id = selected.id;
      selected = null;
      busy = true;
      try {
        const res = await pages_api_appointment.cancelReservation(id);
        if (res.code === 401) return;
        toast(res.code === 200 ? "取消成功" : "未能取消，请核对到访时间和预约状态。");
      } catch {
        toast("提交结果未知，请刷新并核对预约状态。");
      } finally {
        busy = false;
      }
      return refresh();
    };
    const handleToLink = () => {
      if (users.appointmentType !== null) {
        store.commit("setFootStatus", 0);
        store.commit("user/setAppointmentType", null);
      } else {
        store.commit("setFootStatus", 3);
      }
      common_vendor.index.navigateBack({
        delta: 1
      });
    };
    return (_ctx, _cache) => {
      return common_vendor.e({
        a: common_vendor.p({
          title: "我的预约",
          isShowBack: true,
          handleToLink
        }),
        b: !state.failed
      }, !state.failed ? {
        c: common_vendor.o(setTabIndex),
        d: common_vendor.o(handleCancel),
        e: common_vendor.o(load),
        f: common_vendor.p({
          activeIndex: activeIndex.value,
          itemData: state.rows,
          moreStatus: state.more,
          loading: state.loaded
        })
      } : {
        g: common_vendor.p({
          handleToRefresh: retry
        })
      }, {
        h: common_vendor.sr(cancel, "99bb77d9-3", {
          "k": "cancel"
        }),
        i: common_vendor.o(subCancel),
        j: common_vendor.p({
          errorTipText: errorTipText.value
        })
      });
    };
  }
};
const MiniProgramPage = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__scopeId", "data-v-99bb77d9"], ["__file", "subPages/appointment/list/index.vue"]]);
wx.createPage(MiniProgramPage);
