"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { readFileSync } = require("node:fs");
const { join } = require("node:path");
const { open, tick } = require("./mini-booking.cjs");
const path = "subPages/bill/index";
const bill = {
  id: 85, orderId: 73, projectName: "合成护理", unit: "次", amount: 12.5, elderName: "合成长者",
  createTime: "2035-06-01 10:30:00", completedAt: "2035-06-01 10:30:00"
};

test("家属账单按成账月份、已绑定家人及核对状态联动筛选", async () => {
  const page = open(path, async () => ({ code: 200, data: { rows: [bill], total: 1 } })).setup();
  page.load({});
  await page.show();
  assert.equal(page.requests[0].url, "/bill/page");
  await page.render().monthChange({ detail: { value: "2035-06" } });
  await page.render().l({ elderId: 42, elderName: "合成长者" });
  await page.render().e(1);
  assert.deepEqual({ ...page.requests.at(-1).params }, {
    pageNum: 1, pageSize: 10, confirmed: 0, elderId: 42, month: "2035-06"
  });
  const list = open("subPages/bill/components/list").setup(page.render().i);
  const row = list.render().items[0];
  assert.equal(row.price, "12.50");
  assert.equal(row.state, "待核对");
  row.open();
  assert.deepEqual(list.events[0], ["openBill", 85]);
});

test("详情请求乱序不串账，重复核对只登记一次，失败不误报", async () => {
  const pending = [];
  const page = open(path, ({ url }) => url === "/bill/page"
    ? Promise.resolve({ code: 200, data: { rows: [bill], total: 1 } })
    : new Promise(resolve => pending.push(resolve))).setup();
  page.load({ billId: "84" });
  page.show();
  await tick();
  page.render().openBill(85);
  pending[1]({ code: 200, data: bill });
  pending[0]({ code: 200, data: { ...bill, id: 84 } });
  await tick();
  assert.equal(page.render().detail.bill.id, 85);
  const first = page.render().confirm();
  await page.render().confirm();
  assert.equal(page.requests.filter(r => r.method === "put").length, 1);
  assert.equal(page.requests.at(-1).url, "/bill/85/confirm");
  pending[2]({ code: 500, msg: "内部返回" });
  await first;
  assert.equal(page.render().detail.bill.id, 85);
  assert.equal(page.messages.includes("内部返回"), false);
  const second = page.render().confirm();
  pending[3]({ code: 200 });
  await second;
  assert.equal(page.render().detail, null);
  assert.equal(page.requests.at(-1).url, "/bill/page");
});

test("核对账单不调用支付，不能通过旧账单链接直接改状态", async () => {
  for (const file of ["pages/api/bill.js", "subPages/bill/components/list.js", "subPages/bill/components/detail.js"]) {
    const source = readFileSync(join(__dirname, "../../zzyl-mp-weixin", file), "utf8");
    assert.doesNotMatch(source, /requestPayment|placeOrderJson|billPay/);
  }
  const page = open(path, async () => ({ code: 200, data: { rows: [], total: 0 } })).setup();
  page.load({ billId: "85?x=2", amount: 2 });
  await page.show();
  await page.render().confirm();
  assert.equal(page.requests.length, 1);
});

const family = [
  { id: 21, elderId: 12, elderName: "合成甲" },
  { id: 12, elderId: 42, elderName: "合成乙" }
];

test("家人卡片只传绑定编号，按我的家人核对后再查询对应账单", async () => {
  const card = open("pages/family/components/List").setup({
    itemData: [{ mid: 12, elderId: 42, name: "合成乙", bedNumber: "A01", iotId: "watch-a" }]
  });
  card.render().b[0].e();
  assert.equal(card.url, "/subPages/bill/index?link=12");
  for (const entry of [{ link: "12" }, { id: "42", name: "旧称" }]) {
    const page = open(path, async ({ url }) => url === "/user/my"
      ? { code: 200, data: family }
      : { code: 200, data: { rows: [bill], total: 1 } }).setup();
    page.load(entry);
    await page.show();
    assert.deepEqual(page.requests.map(r => r.url), ["/user/my", "/bill/page"]);
    assert.equal(page.requests[1].params.elderId, 42);
    assert.equal(page.render().familyName, "合成乙");
    await page.render().e(1);
    assert.equal(page.requests.at(-1).params.elderId, 42);
    await page.render().l({ elderId: -1, elderName: "全部家人" });
    assert.equal("elderId" in page.requests.at(-1).params, false);
  }
});

test("家属关联失效、入口冲突或列表加载失败时不回退到全部账单", async () => {
  for (const entry of [{ link: "0" }, { link: "21", id: "42" }, { id: "21" },
                       { link: "7", billId: "85" }, { link: "12" }]) {
    const page = open(path, async ({ url }) => url === "/user/my"
      ? entry.link === "12" ? { code: 500, msg: "内部报错" } : { code: 200, data: family }
      : { code: 200, data: { rows: [bill], total: 1 } }).setup();
    page.load(entry);
    await page.show();
    assert.equal(page.requests.some(r => r.url.startsWith("/bill/")), false);
    assert.match(page.render().familyError, /家人/);
    assert.equal(page.render().i.items.length, 0);
    assert.equal(page.render().detail, null);
  }
});

test("再次进入家属账单重新验证原关联，迟到响应与同老人新关联不得替换旧绑定", async () => {
  let release;
  const deferred = new Promise(resolve => { release = resolve; });
  let links = family;
  const page = open(path, async ({ url }) => url === "/user/my"
    ? { code: 200, data: links } : deferred).setup();
  page.load({ id: "42" });
  const first = page.show();
  await tick();
  links = [{ id: 32, elderId: 42, elderName: "新关联" }];
  const second = page.show();
  release({ code: 200, data: { rows: [bill], total: 1 } });
  await Promise.all([first, second]);
  assert.equal(page.requests.filter(r => r.url === "/bill/page").length, 1);
  assert.match(page.render().familyError, /家人/);
  assert.equal(page.render().i.items.length, 0);
  assert.notEqual(page.render().familyName, "合成乙");
});

test("更换会员后不显示旧账单弹层，也不沿用尚在确认的结果", async () => {
  let finish;
  const page = open(path, async ({ url, method }) => {
    if (method === "put") return new Promise(resolve => { finish = resolve; });
    if (url === "/bill/page") return { code: 200, data: { rows: [], total: 0 } };
    return { code: 200, data: bill };
  }).setup();
  page.load({ billId: "85" });
  await page.show();
  const saving = page.render().confirm();
  page.storage.token = "另一合成会员";
  await page.show();
  assert.equal(page.render().detail, null);
  finish({ code: 200 });
  await saving;
  assert.equal(page.messages.includes("已登记核对"), false);
});
