"use strict";
const common_vendor = require("../../common/vendor.js");
const { useMemberList } = require("../../utils/memberList.js");
const { getAllElderList } = require("../../pages/api/family.js");
const { getBillList, getBillDetail, confirmBill } = require("../../pages/api/bill.js");
const { tostTip, decimalsReplenish } = require("../../utils/index.js");
const { heading, validId } = require("../records.js");
const _sfc_main = {
  __name: "index",
  setup() {
    const { state, refresh, retry } = useMemberList(getBillList);
    const familyPopup = common_vendor.ref(null);
    const all = { elderName: "全部家人", elderId: -1 };
    const family = common_vendor.ref([]);
    const current = common_vendor.ref(all);
    const active = common_vendor.ref(0);
    const month = common_vendor.ref("");
    const bill = common_vendor.ref(null);
    const saving = common_vendor.ref(false);
    let initialId;
    let serial = 0;

    const search = () => {
      const params = {};
      if (active.value) params.confirmed = active.value - 1;
      if (month.value) params.month = month.value;
      if (current.value.elderId > 0) params.elderId = current.value.elderId;
      return refresh(params);
    };
    const select = index => { active.value = index; return search(); };
    const choose = row => { current.value = row; return search(); };
    const filterMonth = event => { month.value = event ? event.detail.value : ""; return search(); };
    const openFamily = async () => {
      try {
        const res = await getAllElderList();
        if (res.code === 401) return;
        if (res.code !== 200 || !Array.isArray(res.data)) throw new Error();
        family.value = [all, ...res.data];
        familyPopup.value.popup.open("bottom");
      } catch {
        tostTip("家人信息暂时无法读取，请稍后重试。");
      }
    };
    const close = () => {
      if (saving.value) return;
      serial++;
      bill.value = null;
    };
    const openBill = async id => {
      if (!validId(id) || saving.value) return;
      const request = ++serial;
      bill.value = null;
      try {
        const res = await getBillDetail(id);
        if (request !== serial || res.code === 401) return;
        if (res.code !== 200 || !res.data || res.data.id !== Number(id)) throw new Error();
        bill.value = { ...res.data, price: decimalsReplenish(res.data.amount) };
      } catch {
        if (request === serial) tostTip("暂时无法查看此账单，请在我的账单中重试。");
      }
    };
    const confirm = async () => {
      if (saving.value || !bill.value || bill.value.confirmedAt) return;
      saving.value = true;
      try {
        const res = await confirmBill(bill.value.id);
        if (res.code === 401) return;
        if (res.code === 200) tostTip("已登记核对");
        else if (res.code === 409) tostTip("账单状态已变化，请核对最新记录。");
        else throw new Error();
        bill.value = null;
        await search();
      } catch {
        tostTip("未能确认结果，请刷新账单核对。");
      } finally {
        saving.value = false;
      }
    };
    common_vendor.onLoad(options => { initialId = options.billId; });
    common_vendor.onShow(() => {
      close();
      if (validId(initialId)) openBill(initialId);
      initialId = null;
      return search();
    });
    return () => ({
      ...heading("我的账单"),
      b: !state.failed,
      d: common_vendor.o(openFamily),
      e: common_vendor.o(select),
      familyName: current.value.elderName,
      month: month.value,
      monthChange: common_vendor.o(filterMonth),
      clearMonth: common_vendor.o(() => filterMonth()),
      i: common_vendor.p({ items: state.rows, more: state.more, active: active.value, loaded: state.loaded }),
      j: common_vendor.p({ handleToRefresh: retry }),
      k: common_vendor.sr(familyPopup, "047f72df-3", { k: "familyPopup" }),
      l: common_vendor.o(choose),
      m: common_vendor.p({ formData: current.value, allElderData: family.value }),
      openBill: common_vendor.o(openBill),
      close: common_vendor.o(close),
      confirm: common_vendor.o(confirm),
      detail: bill.value ? common_vendor.p({ bill: bill.value, saving: saving.value }) : null
    });
  }
};
const MiniProgramPage = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__scopeId", "data-v-047f72df"], ["__file", "subPages/bill/index.vue"]]);
wx.createPage(MiniProgramPage);
