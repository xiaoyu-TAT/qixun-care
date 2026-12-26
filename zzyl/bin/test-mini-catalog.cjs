"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { readFileSync } = require("node:fs");
const { join } = require("node:path");
const { runInNewContext } = require("node:vm");

const tick = () => new Promise(resolve => setImmediate(resolve));
const rows = Array.from({ length: 12 }, (_, index) => ({
  id: index + 1, name: "护理" + index, price: 23, unit: "次", image: "/image/" + index
}));

// 使用编译后的页面、组件和 API，仅隔离微信运行环境、网络及本地存储。
function open(path, request) {
  const state = { requests: [], storage: {} };
  const wx = {
    createPage(page) {
      const render = page.setup();
      state.render = () => render({});
    },
    createComponent(component) { state.component = component; },
    getSystemInfo({ success }) { success({}); },
    getMenuButtonBoundingClientRect() { return { bottom: 80 }; },
    getStorageSync(key) { return state.storage[key] || ""; },
    setStorageSync(key, value) { state.storage[key] = value; },
    redirectTo({ url }) { state.url = url; },
    stopPullDownRefresh() {}
  };
  const vendor = {
    index: wx,
    _export_sfc: page => page, ref: value => ({ value }), reactive: value => value,
    t: value => value, p: value => value, n: value => value, o: fn => fn, sr() {},
    unref: value => value, e: (...args) => Object.assign({}, ...args), f: (items, fn) => items.map(fn),
    onLoad(fn) { state.load = fn; }, onShow(fn) { state.show = fn; },
    onReachBottom(fn) { state.reach = fn; }, onPullDownRefresh(fn) { state.refresh = fn; },
    useStore: () => ({ state: { user: { goodsData: {} } }, commit() {} })
  };
  function load(file) {
    const exports = {};
    const code = readFileSync(join(__dirname, "../../zzyl-mp-weixin", file + ".js"), "utf8");
    runInNewContext(code, {
      exports, wx, getCurrentPages: () => [{ route: path }],
      require(name) {
        if (name.endsWith("vendor.js")) return vendor;
        if (name.endsWith("request.js")) return {
          request(options) {
            state.requests.push(options);
            return request(options);
          }
        };
        if (name.endsWith("catalog.js")) return load("pages/service/catalog");
        if (name.endsWith("api/service.js")) return load("pages/api/service");
        if (name.endsWith("api/index.js")) return load("pages/api/index");
        if (name.endsWith("utils/index.js")) return load("utils/index");
        if (name.endsWith("utils/booking.js")) return load("utils/booking");
        if (name.endsWith("env.js") || name.endsWith("api/family.js")) return {};
        throw Error("未配置依赖 " + name);
      }
    });
    return exports;
  }
  load(path);
  return state;
}

test("服务列表与搜索按 rows 和 total 分页，重复触底和末页不多发请求", async () => {
  for (const path of ["pages/service/index", "subPages/search/index"]) {
    const page = open(path, async ({ params }) => ({
      code: 200, rows: params.pageNum === 1 ? rows.slice(0, 10) : rows.slice(10), total: rows.length
    }));
    const list = () => path === "pages/service/index" ? page.render().e : page.render().o;
    page.load({ name: encodeURIComponent("护理") });
    await tick();
    assert.equal(page.requests[0].url, "/orders/project/page");
    assert.deepEqual({ ...page.requests[0].params }, { name: "护理", pageNum: 1, pageSize: 10 });
    assert.equal(list().itemData.length, 10);
    list().loadMore();
    page.reach();
    await tick();
    assert.equal(list().itemData.length, 12);
    assert.equal(list().moreStatus, "noMore");
    page.reach();
    assert.equal(page.requests.length, 2);
  }
});

test("快速输入和清空不展示已过期的搜索结果，特殊字符按原文跳转", async () => {
  const pending = [];
  const page = open("subPages/search/index", () => new Promise(resolve => pending.push(resolve)));
  page.load({});
  page.show();
  const input = value => page.render().d({ detail: { value } });
  input("护理");
  input("护理[");
  pending[1]({ code: 200, rows: [], total: 0 });
  pending[0]({ code: 200, rows, total: rows.length });
  await tick();
  assert.equal(page.render().noMatches, true);
  input("护理&1");
  page.render().g();
  pending[2]({ code: 200, rows, total: rows.length });
  await tick();
  assert.equal(page.render().o.itemData.length, 0);
  assert.equal(page.render().noMatches, false);
  page.render().m("护理&1");
  assert.equal(page.url, "/pages/service/index?name=" + encodeURIComponent("护理&1"));
});

test("业务错误能重试，全程保留翻页位置", async () => {
  let retry = false;
  const page = open("pages/service/index", async ({ params }) => {
    if (params.pageNum === 1) return { code: 200, rows: rows.slice(0, 10), total: 12 };
    if (!retry) return { code: 500, msg: "内部详情" };
    return { code: 200, rows: rows.slice(10), total: 12 };
  });
  page.load({});
  await tick();
  await page.reach();
  assert.equal(page.render().b, false);
  retry = true;
  const fail = open("components/NetFail/index");
  const render = fail.component.setup(page.render().g);
  render().a();
  await tick();
  assert.equal(page.render().e.itemData.length, 12);
  assert.equal(page.requests[2].params.pageNum, 2);
});

test("服务详情保留现场图参数，区分只读、可下单和下架状态", async () => {
  for (const canOrder of [false, true, undefined]) {
    const page = open("pages/service/details", async () => ({
      code: 200, data: { ...rows[0], image: "/image?detail=true", canOrder }
    }));
    page.load({ id: 1 });
    await tick();
    assert.equal(page.requests[0].url, "/orders/project/1");
    assert.equal(page.render().canOrder, canOrder !== false);
    assert.equal(page.render().c, "/image?detail=true");
    page.render().imageError();
    assert.equal(page.render().c, "");
    assert.equal(page.render().d, rows[0].name);
  }
  const missing = open("pages/service/details", async () => ({ code: 404 }));
  missing.load({ id: 2 });
  await tick();
  assert.equal(missing.render().offShelf, true);
  assert.equal(missing.render().canOrder, false);
});

test("房型断网后能重新加载，单张图片失败时保留名称和介绍", async () => {
  const room = { id: 1, name: "双人间", introduction: "独立卫浴", photo: "/roomTypes/1/photo" };
  let connected = false;
  const page = open("pages/index/index", async () => {
    if (!connected) throw Error("未联网");
    return { code: 200, data: [room] };
  });
  await page.show();
  assert.equal(page.render().roomFailed, true);
  connected = true;
  await page.render().retry();
  const list = open("pages/index/components/HotList");
  const render = list.component.setup({ baseData: page.render().d["base-data"] });
  assert.equal(render().a[0].a, room.photo);
  render().a[0].failed();
  assert.equal(render().a[0].a, "");
  assert.equal(render().a[0].b, room.name);
  assert.equal(render().a[0].c, room.introduction);
});

test("一张服务图失效不影响同页其他图片，未定价不显示为免费", () => {
  const list = open("pages/service/components/List");
  const render = list.component.setup({ itemData: [{ ...rows[0], price: null }, rows[1]] });
  assert.equal(render().a[0].d, "");
  render().a[0].failed();
  assert.equal(render().a[0].a, "");
  assert.equal(render().a[0].b, rows[0].name);
  assert.equal(render().a[1].a, rows[1].image);
  assert.equal(render().a[1].d, "23.00");
});

test("院区场景图缺失只隐藏对应照片", () => {
  const page = open("subPages/introduce/index");
  const before = page.render();
  assert.equal(before.scenes.walking, "./photos/walking.jpg");
  before.hideScene({ currentTarget: { dataset: { scene: "walking" } } });
  assert.equal(page.render().scenes.walking, "");
  assert.equal(page.render().scenes.housekeeping, "./photos/housekeeping.jpg");
});
