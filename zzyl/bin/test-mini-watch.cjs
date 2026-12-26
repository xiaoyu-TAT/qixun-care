"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { open, tick } = require("./mini-booking.cjs");

const health = "subPages/healthy/index";
const trend = "subPages/wuDataDetail/index";
const family = "/user/list-by-page";
const mine = { mid: 12, elderId: 42, name: "合成乙", mremark: "家人", bedNumber: "A02", iotId: "qx.demo.v1.band2" };
const other = { mid: 21, elderId: 12, name: "合成甲", bedNumber: "A01", iotId: "band-a" };
const pulse = { serviceId: "watch_services", functionId: "HeartRate", value: "71", eventTime: "2035-03-02T10:30:00" };
function list(items) {
  return { code: 200, data: items, total: items.length };
}

test("健康概览链接只含关联号，跨页查找本人家人后再请求当前手表", async () => {
  const card = open("pages/family/components/List").setup({ itemData: [mine] });
  card.render().b[0].g();
  assert.equal(card.url, "/subPages/healthy/index?link=12");
  const page = open(health, async ({ url, params }) => {
    if (url === family) return { code: 200, data: [params.pageNum === 1 ? other : mine], total: 2 };
    return { code: 200, data: [pulse] };
  }).setup();
  page.load({ link: "12" });
  await page.show();
  assert.deepEqual(page.requests.map(r => r.url), [family, family, "/user/queryServiceProperties/" + mine.iotId]);
  assert.equal(page.render().c, mine.name);
  assert.equal(page.render().e, "A02床");
  assert.equal(page.render().i, "71");
  assert.equal(page.render().h, "10:30");
  page.render().j();
  assert.equal(page.url, "/subPages/wuDataDetail/index?link=12&date=2035-03-02&functionId=HeartRate");
});

test("兼容旧卡片时仅用关联编号和老人编号定位，不显示链接中的个人资料或使用旧设备", async () => {
  for (const encode of [value => value, encodeURIComponent]) {
    const page = open(health, async ({ url }) => url === family ? list([other, mine]) : { code: 200, data: [pulse] }).setup();
    page.load({ item: encode(JSON.stringify({ ...mine, name: "不可信姓名", bedNumber: "错误床号", iotId: other.iotId })) });
    await page.show();
    assert.equal(page.render().c, mine.name);
    assert.equal(page.render().e, "A02床");
    assert.equal(page.requests.at(-1).url, "/user/queryServiceProperties/" + mine.iotId);
  }
});

test("旧卡片冲突、关联失效、无手表和错误入参均不加载其他家人的健康数据", async () => {
  for (const options of [{ link: "9" }, { item: "%E0%A4%A" }, { link: "bad" },
    { item: JSON.stringify({ mid: mine.mid, elderId: other.elderId }) }, { link: "21" }]) {
    const page = open(health, async () => list([mine, { ...other, iotId: null }])).setup();
    page.load(options);
    await page.show();
    assert.equal(page.requests.some(r => r.url !== family), false);
    assert.equal(page.render().c, "");
    page.render().j();
    assert.equal(page.url, undefined);
    assert.match(page.messages.at(-1), /家人/);
  }
});

test("会员切换与乱序上报不保留前一位家人的资料、读数或设备入口", async () => {
  let release;
  let active = true;
  const page = open(health, async ({ url }) => {
    if (url === family) return list(active ? [mine] : [other]);
    return new Promise(resolve => { release = resolve; });
  }).setup();
  page.load({ link: "12" });
  const earlier = page.show();
  await tick();
  active = false;
  page.storage.token = "另一合成会员";
  await page.show();
  release({ code: 200, data: [pulse] });
  await earlier;
  assert.equal(page.render().c, "");
  assert.equal(page.render().i, "--");
  page.render().j();
  assert.equal(page.url, undefined);
});

test("趋势页按当前关联重新找手表，日周数据和异常明细共用该设备", async () => {
  let device = mine;
  const page = open(trend, async ({ url }) => {
    if (url === family) return list([other, device]);
    if (url.includes("pageQueryAlertData")) return { code: 200, data: { records: [{ dataValue: 97 }], total: 1 } };
    return { code: 200, data: [{ slot: 2, dataValue: 97 }] };
  }).setup();
  page.load({ link: "12", date: "2035-03-02", functionId: "xueyang" });
  await page.show();
  await tick();
  assert.equal(page.render().k, 97);
  assert.equal(page.render().n, 1);
  assert.equal(page.render().unit, "%");
  assert.equal(page.requests[1].url, "/user/queryDeviceDataListByDay");
  assert.equal(page.requests[1].params.iotId, mine.iotId);
  assert.equal(page.requests[2].params.iotId, mine.iotId);

  device = { ...mine, iotId: "watch-new" };
  await page.render().e();
  await tick();
  assert.equal(page.requests.at(-2).url, "/user/queryDeviceDataListByWeek");
  assert.equal(page.requests.at(-2).params.iotId, "watch-new");
  assert.equal(page.requests.at(-1).params.iotId, "watch-new");

  device = { ...mine, mid: 13 };
  await page.show();
  assert.equal(page.render().m, null);
  assert.equal(page.render().k, "--");
  assert.equal(page.render().n, 0);
  assert.match(page.render().summary, /家人/);
});

test("只带旧设备号的趋势入口无法核对家人，不以设备号直接查数", async () => {
  const page = open(trend, async () => list([mine, other])).setup();
  page.load({ iotId: mine.iotId, date: "2035-03-02", functionId: "HeartRate" });
  await page.show();
  assert.match(page.render().summary, /家人/);
  assert.equal(page.requests.length, 0);
});

test("会员切换后丢弃迟到的健康趋势，不继续读取上一会员的异常明细", async () => {
  let release;
  const page = open(trend, async ({ url }) => {
    if (url === family) return list([mine]);
    return new Promise(resolve => { release = resolve; });
  }).setup();
  page.load({ link: "12" });
  const pending = page.show();
  await tick();
  page.storage.token = "新会员";
  release({ code: 200, data: [{ slot: 2, dataValue: 75 }] });
  await pending;
  assert.equal(page.render().m, null);
  assert.equal(page.requests.some(r => r.url.includes("pageQueryAlertData")), false);
});

test("异常明细分页重新核对家人，解绑后不继续取旧设备的第二页", async () => {
  let bound = true;
  const page = open(trend, async ({ url }) => {
    if (url === family) return list(bound ? [mine] : []);
    if (url.includes("pageQueryAlertData")) return { code: 200, data: { records: [{ dataValue: 101 }], total: 2 } };
    return { code: 200, data: [{ slot: 8, dataValue: 101 }] };
  }).setup();
  page.load({ link: "12" });
  await page.show();
  await tick();
  bound = false;
  await page.render().q();
  assert.equal(page.requests.filter(r => r.url.includes("pageQueryAlertData")).length, 1);
  assert.equal(page.render().m, null);
  assert.equal(page.render().n, 0);
  assert.match(page.render().summary, /家人/);
});

test("明细返回时会员已更换，不能继续显示之前家人的图表", async () => {
  let release;
  const page = open(trend, async ({ url }) => {
    if (url === family) return list([mine]);
    if (url.includes("pageQueryAlertData")) return new Promise(resolve => { release = resolve; });
    return { code: 200, data: [{ slot: 2, dataValue: 98 }] };
  }).setup();
  page.load({ link: "12" });
  await page.show();
  await tick();
  assert.equal(page.render().k, 98);
  page.storage.token = "另一合成会员";
  release({ code: 200, data: { records: [{ dataValue: 80 }], total: 1 } });
  await tick();
  assert.equal(page.render().m, null);
  assert.equal(page.render().n, 0);
  assert.equal(page.render().k, "--");
});

test("家人列表返回前退出健康页，取消后续手表读取", async () => {
  for (const path of [health, trend]) {
    let release;
    const page = open(path, () => new Promise(resolve => { release = resolve; })).setup();
    page.load({ link: "12" });
    const first = page.show();
    page.unload();
    release(list([mine]));
    await first;
    assert.deepEqual(page.requests.map(r => r.url), [family]);
  }
});

test("家人接口登录失效交给请求封装，权限变更后只提示核对绑定", async () => {
  for (const code of [401, 403]) {
    const page = open(health, async () => ({ code, msg: "内部异常" })).setup();
    page.load({ link: "12" });
    await page.show();
    assert.deepEqual(page.requests.map(r => r.url), [family]);
    if (code === 401) assert.equal(page.messages.length, 0);
    else assert.match(page.messages[0], /家人/);
    assert.equal(page.render().c, "");
  }
});
