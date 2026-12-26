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
