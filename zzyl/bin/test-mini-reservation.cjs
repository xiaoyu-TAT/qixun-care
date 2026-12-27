"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { open, tick } = require("./mini-booking.cjs");

const first = { id: 88, elderId: 42, elderName: "家人甲" };
const second = { id: 89, elderId: 43, elderName: "家人乙" };
const path = "subPages/appointment/";

test("家人选择器只提交本次点选的人，列表刷新后不使用原来缓存的家人", () => {
  const props = { allElderData: [first, second], formData: {} };
  const picker = open("components/FamilyView/index").setup(props);
  picker.refs.popup.value = { close() {} };
  picker.render().c[1].c({ detail: {} });
  assert.equal(picker.events[0][1].id, second.id);
  props.allElderData = [first];
  picker.change();
  picker.render().c[0].c({ detail: {} });
  assert.equal(picker.events[1][1].id, first.id);
});

test("探访和参观只显示后端开放的时段，约满不可点选", () => {
  for (const appType of [0, 1]) {
    const time = Date.parse("2035-06-01T09:00:00+08:00");
    const props = { appType, nowDate: "2035.06.01", allTimeAll: [{ time, count: 0 }, { time: time + 1800000, count: 2 }] };
    const picker = open(path + "components/TimeSelect").setup(props);
    const slots = picker.render().d;
    assert.equal(slots.length, 2);
    assert.equal(slots[0].a, "09:00");
    assert.equal(slots[0].remaining, "已约满");
    assert.equal(slots[1].remaining, "剩 2");
    slots[0].e();
    slots[1].e();
    assert.deepEqual(picker.events, [["getTime", "09:30"]]);
  }
});

test("切换日期忽略旧余量，探访提交关联号和老人号，失败保留输入且禁止重复送出", async () => {
  const pending = [];
  const page = open(path + "index", () => new Promise(resolve => pending.push(resolve)), { appointmentType: 1 }).setup();
  const draft = { name: "预约人", mobile: "138" + "0".repeat(8) };
  page.refs.form.value = { formData: draft };
  page.mount();
  page.render().m("2035.6.1");
  assert.equal(page.requests[1].params.type, 1);
  const time = Date.parse("2035-06-01T09:00:00+08:00");
  assert.equal(page.requests[1].params.time, time - 9 * 3600000);
  pending[1]({ code: 200, data: [{ time, count: 2 }] });
  pending[0]({ code: 200, data: [] });
  await tick();
  assert.equal(page.render().h.allTimeAll.length, 1);
  page.render().p(first);
  page.render().g("09:00");
  const submitted = page.render().i();
  await page.render().i();
  assert.equal(page.requests.length, 3);
  const params = page.requests[2].params;
  assert.equal(params.linkId, 88);
  assert.equal(params.elderId, 42);
  assert.equal(params.time, "2035-06-01 09:00:00");
  pending[2]({ code: 500, msg: "内部详情" });
  await tick();
  assert.equal(page.url, undefined);
  assert.equal(draft.name, "预约人");
  assert.equal(page.messages.includes("内部详情"), false);
  pending[3]({ code: 200, data: [{ time, count: 1 }] });
  await submitted;
  page.render().g("09:00");
  const retry = page.render().i();
  pending[4]({ code: 200 });
  await retry;
  assert.equal(page.url, "/subPages/appointment/list/index");
});

test("首页未登录不访问会员接口，探访先核对本人家属，达到当日取消上限不放行", async () => {
  const page = open("pages/index/components/Appointment", async ({ url }) =>
    url === "/reservation/cancelled-count" ? { code: 200, data: 1 } : { code: 200, data: [first] }).setup();
  page.storage.token = "";
  await page.render().a();
  assert.equal(page.url, "/pages/login/index");
  assert.equal(page.requests.length, 0);
  page.storage.token = "模拟会话";
  await page.render().a();
  assert.equal(page.url, "/subPages/appointment/index");
  assert.equal(page.store.state.user["user/setAppointmentType"], 1);
  const blocked = open("pages/index/components/Appointment", async () => ({ code: 200, data: 3 })).setup();
  let warned = false;
  blocked.refs.popupVisit.value = { popup: { open() { warned = true; } } };
  await blocked.render().b();
  assert.equal(warned, true);
  assert.equal(blocked.url, undefined);
});

test("我的预约切换状态后仅保留新结果，分页失败重试同一页，末页不再请求", async () => {
  const pending = [];
  const page = open(path + "list/index", () => new Promise(resolve => pending.push(resolve))).setup();
  page.mount();
  page.render().c(1);
  assert.equal(page.requests[1].params.status, 0);
  const rows = Array.from({ length: 10 }, (_, n) => ({ id: n + 1 }));
  pending[1]({ code: 200, data: { rows, total: 11 } });
  pending[0]({ code: 200, data: { rows: [], total: 0 } });
  await tick();
  assert.equal(page.render().f.itemData.length, 10);
  page.render().e();
  page.reach();
  assert.equal(page.requests.length, 3);
  pending[2]({ code: 500 });
  await tick();
  assert.equal(page.render().b, false);
  page.render().g.handleToRefresh();
  assert.equal(page.requests[3].params.pageNum, 2);
  pending[3]({ code: 200, data: { rows: [{ id: 11 }], total: 11 } });
  await tick();
  assert.equal(page.render().f.itemData.length, 11);
  assert.equal(page.render().f.activeIndex, 1);
  page.reach();
  assert.equal(page.requests.length, 4);
});

test("取消只处理当前确认的可取消预约，重复点击不重复释放，失败不误报成功", async () => {
  let result = 500;
  const page = open(path + "list/index", async ({ url }) => {
    if (url.endsWith("/page")) return { code: 200, data: { rows: [{ id: 1, cancellable: false }, { id: 2, cancellable: true, time: "2035-06-01 09:00:00" }], total: 2 } };
    if (url.endsWith("/cancelled-count")) return { code: 200, data: 2 };
    return { code: result };
  }).setup();
  page.refs.cancel.value = { popup: { open() {} } };
  await page.mount();
  await page.render().d(1);
  assert.equal(page.requests.length, 1);
  await page.render().d(2);
  await Promise.all([page.render().i(), page.render().i()]);
  assert.equal(page.requests.filter(r => r.url === "/reservation/2/cancel").length, 1);
  assert.equal(page.messages.includes("取消成功"), false);
  result = 200;
  await page.render().d(2);
  await page.render().i();
  assert.equal(page.messages.includes("取消成功"), true);
  assert.equal(page.requests.at(-1).params.pageNum, 1);
});

test("我的预约按服务端日期时间与允许操作展示，长姓名不丢失取消按钮", () => {
  const props = {
    itemData: [
      { id: 3, type: 1, time: "2035-06-01 10:30:00", name: "预约人".repeat(5), visitor: "家人".repeat(6), status: 0, cancellable: true },
      { id: 4, type: 0, time: "2035-06-01 11:00:00", name: "预约人", visitor: "家人", status: 0, cancellable: false }
    ], activeIndex: 1
  };
  const page = open(path + "list/components/list").setup(props);
  const view = page.render();
  assert.equal(view.d[0].e, "10:30");
  assert.equal(view.d[0].m, true);
  assert.equal(view.d[1].m, false);
  view.d[0].n();
  view.g();
  assert.deepEqual(page.events, [["handleCancel", 3], ["onReachBottom"]]);
});

test("名额满、重复和取消超限分别指导下一步，保留表单，只在时段失效时清空选择", async () => {
  for (const [reason, message, refresh] of [
    ["FULL", /约满.*其他时段/, true], ["UNAVAILABLE", /其他时段/, true],
    ["DUPLICATE", /我的预约/, false], ["CANCEL_LIMIT", /明天/, false]
  ]) {
    const time = Date.parse("2035-06-01T09:00:00+08:00");
    const page = open(path + "index", async ({ url }) => url === "/reservation"
      ? { code: 500, reason, msg: "内部信息" }
      : { code: 200, data: [{ time, count: 1 }] }, { appointmentType: 0 }).setup();
    const draft = { name: "模拟访客", mobile: "138" + "0".repeat(8), visitor: "合成家人" };
    page.refs.form.value = { formData: draft };
    page.render().m("2035.6.1");
    await tick();
    page.render().g("09:00");
    await page.render().i();
    assert.match(page.messages.at(-1), message);
    assert.equal(page.messages.includes("内部信息"), false);
    assert.equal(page.render().saving, false);
    assert.equal(page.refs.form.value.formData, draft);
    assert.equal(draft.visitor, "合成家人");
    assert.equal(page.render().h.selected, refresh ? "" : "09:00");
    assert.equal(page.requests.length, refresh ? 3 : 2);
    assert.equal(page.url, undefined);
  }
});

test("切换登录后清除旧预约草稿与家人选择", async () => {
  const page = open(path + "index", async () => ({ code: 200, data: [] }), { appointmentType: 1 }).setup();
  page.refs.form.value = { formData: { name: "模拟访客" } };
  page.mount();
  page.render().p(first);
  page.render().g("09:00");
  page.storage.token = "另一模拟会话";
  await page.show();
  assert.equal(page.refs.form.value.formData.name, undefined);
  assert.equal(page.render().h.selected, "");
  assert.equal(page.render().q.formData.elderId, undefined);
});
