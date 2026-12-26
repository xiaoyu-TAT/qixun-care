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
    const familyPopup = common_vendor.ref(null);
    const all = { elderName: "全部家人", elderId: -1 };
    const family = common_vendor.ref([]);
    const current = common_vendor.ref(all);
    const active = common_vendor.ref(0);
    const month = common_vendor.ref("");
    const bill = common_vendor.ref(null);
    const saving = common_vendor.ref(false);
    const familyError = common_vendor.ref("");
    let initialId;
    let target;
    let serial = 0;
    let lookup = 0;
    const session = () => common_vendor.index.getStorageSync("token");

    // 家人卡片传关联编号。旧入口中的 id 是老人编号，核对后固定使用当次关联。
    const { state, refresh, retry } = useMemberList(async params => {
      const id = ++lookup;
      const token = session();
      if (target && params.pageNum === 1) {
        current.value = null;
        familyError.value = "";
        try {
          const res = await getAllElderList();
          if (id !== lookup || token !== session() || res.code === 401) throw new Error();
          if (res.code !== 200 || !Array.isArray(res.data)) throw new Error();
          const rows = res.data.filter(row => validId(row.id) && validId(row.elderId)
            && (target.link == null || String(row.id) === target.link)
            && (target.elderId == null || String(row.elderId) === target.elderId));
          if (rows.length !== 1) {
            familyError.value = "家人关联已变更，请返回家人列表重新选择。";
            throw new Error();
          }
          current.value = rows[0];
          target = { link: String(rows[0].id), elderId: String(rows[0].elderId) };
        } catch {
          if (id === lookup && !familyError.value) familyError.value = "暂时无法核对家人，请稍后重试。";
          throw new Error();
        }
      }
      if (!current.value) throw new Error();
      if (current.value.elderId > 0) params.elderId = current.value.elderId;
      const result = await getBillList(params);
      if (id !== lookup || token !== session()) throw new Error();
      return result;
    });

    const search = () => {
      const params = {};
      if (active.value) params.confirmed = active.value - 1;
      if (month.value) params.month = month.value;
      return refresh(params);
    };
    const select = index => { active.value = index; return search(); };
    const choose = row => {
      if (!current.value || saving.value) return;
      close();
      target = row.id ? { link: String(row.id), elderId: String(row.elderId) } : null;
      current.value = row;
      return search();
    };
    const filterMonth = event => { month.value = event ? event.detail.value : ""; return search(); };
    const openFamily = async () => {
      const id = lookup;
      const token = session();
      try {
        const res = await getAllElderList();
        if (id !== lookup || token !== session() || res.code === 401) return;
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
      const token = session();
      bill.value = null;
      try {
        const res = await getBillDetail(id);
        if (request !== serial || token !== session() || res.code === 401) return;
        if (res.code !== 200 || !res.data || res.data.id !== Number(id)) throw new Error();
        bill.value = { ...res.data, price: decimalsReplenish(res.data.amount) };
      } catch {
        if (request === serial) tostTip("暂时无法查看此账单，请在我的账单中重试。");
      }
    };
    const confirm = async () => {
      if (saving.value || !bill.value || bill.value.confirmedAt) return;
      saving.value = true;
      const request = serial;
      const token = session();
      try {
        const res = await confirmBill(bill.value.id);
        if (request !== serial || token !== session() || res.code === 401) return;
        if (res.code === 200) tostTip("已登记核对");
        else if (res.code === 409) tostTip("账单状态已变化，请核对最新记录。");
        else throw new Error();
        bill.value = null;
        await search();
      } catch {
        if (request === serial && token === session()) tostTip("未能确认结果，请刷新账单核对。");
      } finally {
        if (request === serial) saving.value = false;
      }
    };
    common_vendor.onLoad(options => {
      if (options.link != null || options.id != null || options.name != null) {
        target = {
          link: options.link == null ? null : String(options.link),
          elderId: options.id == null && options.link != null ? null : String(options.id || "")
        };
      } else {
        initialId = options.billId;
      }
    });
    common_vendor.onShow(() => {
      saving.value = false;
      close();
      family.value = [];
      if (!target) current.value = all;
      if (validId(initialId)) openBill(initialId);
      initialId = null;
      return search();
    });
    return () => ({
      ...heading("我的账单"),
      b: !state.failed,
      d: common_vendor.o(openFamily),
      e: common_vendor.o(select),
      familyName: current.value ? current.value.elderName : "",
      checking: !current.value,
      familyError: familyError.value,
      retryFamily: common_vendor.o(search),
      month: month.value,
      monthChange: common_vendor.o(filterMonth),
      clearMonth: common_vendor.o(() => filterMonth()),
      i: common_vendor.p({ items: state.rows, more: state.more, active: active.value, loaded: state.loaded }),
      j: common_vendor.p({ handleToRefresh: retry }),
      k: common_vendor.sr(familyPopup, "047f72df-3", { k: "familyPopup" }),
      l: common_vendor.o(choose),
      m: current.value && common_vendor.p({ formData: current.value, allElderData: family.value }),
      openBill: common_vendor.o(openBill),
      close: common_vendor.o(close),
      confirm: common_vendor.o(confirm),
      detail: bill.value ? common_vendor.p({ bill: bill.value, saving: saving.value }) : null
    });
  }
};
const MiniProgramPage = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__scopeId", "data-v-047f72df"], ["__file", "subPages/bill/index.vue"]]);
wx.createPage(MiniProgramPage);
