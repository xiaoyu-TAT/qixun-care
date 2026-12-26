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
