"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { readFileSync } = require("node:fs");
const { dirname, join } = require("node:path");
const source = file => readFileSync(join(__dirname, "../../zzyl-mp-weixin", file), "utf8");
const visit = "subPages/appointment/index";
const service = "pages/service/details";

test("预约与护理下单按组件加载日期弹窗，别名不覆盖原生滚轮，也不误注册成页面", () => {
  const app = JSON.parse(source("app.json"));
  const pages = [...app.pages, ...app.subPackages.flatMap(group => group.pages.map(path => join(group.root, path)))];
  const aliases = new Set();
  for (const page of [visit, service]) {
    const { usingComponents } = JSON.parse(source(page + ".json"));
    const [alias, component] = Object.entries(usingComponents).find(([, path]) => path.endsWith("/PickerView"));
    assert.notEqual(alias, "picker-view");
    aliases.add(alias);
    const path = join(dirname(page), component);
    assert.ok(pages.includes(page));
    assert.ok(!pages.includes(path));
    assert.ok(!source("app.js").includes(path));
    assert.ok(!source("common/vendor.js").includes(path.replace(/^subPages\//, "")));
    assert.ok(source(page + ".js").includes('"' + component + '.js"'));
    const template = source(page + ".wxml");
    assert.ok(template.includes("<" + alias + " ") && template.includes("</" + alias + ">"));
    assert.ok(template.includes('u-r="pickerPopup"') && template.includes("bindbindPicker="));
    assert.equal(JSON.parse(source(path + ".json")).component, true);
    assert.match(source(path + ".js"), /wx\.createComponent\(/);
    assert.match(source(path + ".wxml"), /<picker-view\s/);
    assert.match(source(path + ".wxml"), /北京时间/);
  }
  assert.equal(aliases.size, 2);
});

const { open, tick } = require("./mini-booking.cjs");
function clock(instant) {
  return class extends Date {
    static time = Date.parse(instant);
    static now() { return this.time; }
    constructor(...args) { super(...(args.length ? args : [new.target.time])); }
  };
}

function picker(page, Clock, props = {}) {
  const path = join(dirname(page), "components/PickerView");
  const instance = open(path, undefined, {}, Clock).setup(props);
  if (instance.mount) instance.mount();
  instance.refs.popup.value = { open() {}, close() {} };
  return instance;
}

function selection(view, timed = false) {
  const columns = timed ? ["c", "d", "e", "f", "g"] : ["c", "d", "e"];
  const indexes = timed ? view.i : view.g;
  return columns.map((key, i) => Number(view[key][indexes[i]]?.a));
}

test("预约从一月底切到二月按当月天数截断，闰日跨年后显示与提交的日期一致", () => {
  for (const [year, last] of [[2027, 28], [2028, 29]]) {
    const item = picker(visit, clock(year + "-01-31T12:00:00+08:00"));
    item.render().h({ detail: { value: [0, 1, 0] } });
    assert.deepEqual(selection(item.render()), [year, 2, last]);
    if (last === 29) {
      item.render().h({ detail: { value: [1, 1, 28] } });
      assert.deepEqual(selection(item.render()), [2029, 2, 28]);
    }
    item.render().i();
    assert.equal(item.events[0][1], (last === 29 ? 2029 : year) + ".2.28");
    assert.deepEqual(item.events.map(e => e[0]), ["bindPicker", "clearTime"]);
  }
});

test("预约日按北京时间跨年，打开后跨日会提示重新确认，不发送过期日期", () => {
  const Clock = clock("2026-12-31T15:59:00Z");
  const item = picker(visit, Clock);
  assert.deepEqual(selection(item.render()), [2026, 12, 31]);
  Clock.time = Date.parse("2026-12-31T16:01:00Z");
  item.render().i();
  assert.equal(item.events.length, 0);
  assert.match(item.messages[0], /重新/);
  assert.deepEqual(selection(item.render()), [2027, 1, 1]);
  item.render().i();
  assert.equal(item.events[0][1], "2027.1.1");
});

test("取消预约日期保留原时段，确认后按有效日期重查余量，旧结果不能覆盖", async () => {
  const Clock = clock("2027-01-31T02:00:00Z");
  const requests = [];
  const page = open(visit, () => new Promise(resolve => requests.push(resolve)), { appointmentType: 1 }, Clock).setup();
  page.mount();
  requests[0]({ code: 200, data: [{ time: Date.parse("2027-01-31T17:00:00+08:00"), count: 1 }] });
  await tick();
  page.render().g("17:00");
  const props = page.render().n;
  const item = picker(visit, Clock, props);
  page.refs.pickerPopup.value = { ...item.exposed, popup: item.refs.popup.value };
  page.render().c("bottom");
  item.render().h({ detail: { value: [0, 1, 0] } });
  item.render().a();
  assert.equal(requests.length, 1);
  assert.equal(item.events.length, 0);
  assert.equal(page.render().h.selected, "17:00");
  page.render().c("bottom");
  assert.deepEqual(selection(item.render()), [2027, 1, 31]);
  item.render().h({ detail: { value: [0, 1, 0] } });
  item.render().i();
  page.render().m(item.events[0][1]);
  assert.equal(page.requests[1].params.time, Date.parse("2027-02-28T00:00:00+08:00"));
  assert.equal(page.render().h.selected, "");
  assert.equal(page.render().h.allTimeAll.length, 0);
  page.render().m("2027.2.31");
  assert.equal(requests.length, 2);
  assert.equal(page.render().n.nowDate, "2027.02.28");
  page.render().m("2027.3.1");
  requests[2]({ code: 200, data: [{ count: 4 }] });
  requests[1]({ code: 200, data: [{ count: 2 }] });
  await tick();
  assert.equal(page.render().h.allTimeAll[0].count, 4);
  assert.equal(page.render().n.nowDate, "2027.03.01");
});

test("护理时间按北京时间预留三十分钟，23 点跨日、跨年、闰日均保留有效可选项", () => {
  for (const [instant, expected] of [
    ["2026-12-31T15:29:00Z", [2026, 12, 31, 23, 59]],
    ["2026-12-31T15:30:00Z", [2027, 1, 1, 0, 0]],
    ["2026-12-31T15:45:00Z", [2027, 1, 1, 0, 15]],
    ["2027-01-31T15:59:00Z", [2027, 2, 1, 0, 29]],
    ["2028-02-28T15:33:00Z", [2028, 2, 29, 0, 3]],
    ["2028-02-29T15:55:00Z", [2028, 3, 1, 0, 25]]
  ]) {
    const item = picker(service, clock(instant));
    const view = item.render();
    assert.deepEqual(selection(view, true), expected, instant);
    assert.equal(view.f[0].a.toString(), String(expected[3]).padStart(2, "0"));
    assert.equal(view.g[0].a.toString(), String(expected[4]).padStart(2, "0"));
    view.k();
    assert.deepEqual(item.events.map(e => e[0]), ["bindPicker", "clearTime", "closePicView"]);
    const { year, month, day, hour, mins } = item.events[0][2];
    assert.deepEqual([year, month, day, Number(hour), mins], expected);
  }
});

test("护理时间切换月份会修正月底并放开未来日的整天时间，再回当天限制最早小时和分钟", () => {
  const item = picker(service, clock("2028-01-31T12:05:00+08:00"));
  item.render().j({ detail: { value: [0, 1, 0, 0, 0] } });
  assert.deepEqual(selection(item.render(), true), [2028, 2, 29, 12, 35]);
  assert.equal(item.render().f.length, 24);
  assert.equal(item.render().g.length, 60);
  item.render().j({ detail: { value: [0, 1, 28, 0, 5] } });
  assert.deepEqual(selection(item.render(), true), [2028, 2, 29, 0, 5]);
  item.render().j({ detail: { value: [0, 0, 28, 0, 5] } });
  assert.deepEqual(selection(item.render(), true), [2028, 1, 31, 12, 35]);
  item.render().j({ detail: { value: [0, 0, 0, 1, 0] } });
  assert.equal(item.render().g.length, 60);
  item.render().j({ detail: { value: [0, 0, 0, 1, 0] } });
  assert.deepEqual(selection(item.render(), true), [2028, 1, 31, 13, 0]);
});

test("护理日期关闭后恢复已确认时间，切换跨年时间能在订单确认页按机构时间核对", async () => {
  const Clock = clock("2026-12-31T15:45:00Z");
  const user = { goodsData: {} };
  const page = open(service, async () => ({ code: 200, data: { id: 9, price: 12, canOrder: true } }), user, Clock).setup();
  page.load({ id: 9 });
  await tick();
  page.render().w({ id: 7, elderId: 5, elderName: "合成长者" });
  page.render().r("2027.1.3 9:5");
  const props = page.render().t;
  const item = picker(service, Clock, props);
  page.refs.pickerPopup.value = { ...item.exposed, popup: item.refs.popup.value };
  page.render().m();
  assert.deepEqual(selection(item.render(), true), [2027, 1, 3, 9, 5]);
  item.render().j({ detail: { value: [0, 0, 0, 1, 2] } });
  item.render().a();
  assert.deepEqual(item.events, [["closePicView"]]);
  page.render().s();
  assert.equal(page.render().l, "2027.01.03 09:05");
  page.render().m();
  assert.deepEqual(selection(item.render(), true), [2027, 1, 3, 9, 5]);
  item.render().j({ detail: { value: [0, 0, 0, 0, 2] } });
  item.render().k();
  const [, text, values] = item.events[1];
  page.render().r(text, values);
  assert.equal(page.render().l, "2027.01.01 00:15");
  page.render().p();
  assert.equal(page.url, "/pages/service/orderVerify");
  assert.equal(user.goodsData.selection.serviceTime, "2027-01-01 00:15:00");
  assert.equal(user.goodsData.selection.linkId, 7);
  const confirm = open("pages/service/orderVerify", async ({ url, params }) => ({
    code: 200, data: url === "/orders/check"
      ? { serviceTime: params.serviceTime, projectName: "合成护理", unit: "次", amount: 12 }
      : { id: 18 }
  }), user, Clock).setup();
  await confirm.load();
  await confirm.render().submit();
  assert.deepEqual(confirm.requests.map(r => r.url), ["/orders/check", "/orders"]);
  assert.ok(confirm.requests.every(r => r.params.serviceTime === "2027-01-01 00:15:00" && r.params.linkId === 7));
  assert.equal(confirm.url, "/subPages/order/details?id=18");
});

test("护理时间打开后已过期时不提交，详情拒绝无效日期和时间", () => {
  const Clock = clock("2027-03-31T23:10:00+08:00");
  const item = picker(service, Clock);
  Clock.time = Date.parse("2027-04-01T00:05:00+08:00");
  item.render().k();
  assert.equal(item.events.length, 0);
  assert.match(item.messages[0], /重新/);
  assert.deepEqual(selection(item.render(), true), [2027, 4, 1, 0, 35]);
  const page = open(service, undefined, {}, Clock).setup();
  for (const text of ["2027.04.31 12:15", "2027.05.01 24:00", "2027.05.01 10:60", "2027.4.1 undefined:35", "2027.4.1 00:05"]) {
    page.render().r(text);
    assert.equal(page.render().k, null);
  }
});

test("不同手机时区的跨年、闰日与夏令时日期均按北京时段构造请求", () => {
  const booking = require("../../zzyl-mp-weixin/utils/booking.js");
  const original = process.env.TZ;
  try {
    for (const zone of ["Asia/Shanghai", "America/Los_Angeles", "Pacific/Kiritimati", "UTC"]) {
      process.env.TZ = zone;
      for (const [instant, expected] of [
        ["2027-12-31T16:00:00Z", "2028-01-01 00:00:00"],
        ["2028-02-28T16:03:00Z", "2028-02-29 00:03:00"],
        ["2028-03-12T10:30:00Z", "2028-03-12 18:30:00"]
      ]) {
        const ms = Date.parse(instant);
        assert.equal(booking.requestTime(ms), expected, zone);
        assert.equal(booking.serviceStart(booking.day(ms) + " " + booking.clock(ms)), ms, zone);
        assert.equal(booking.dayStart(booking.day(ms)), Date.parse(expected.slice(0, 10) + "T00:00:00+08:00"), zone);
      }
    }
  } finally {
    if (original === undefined) delete process.env.TZ;
    else process.env.TZ = original;
  }
});
