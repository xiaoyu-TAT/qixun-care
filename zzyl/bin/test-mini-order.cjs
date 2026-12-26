"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { readFileSync } = require("node:fs");
const { join } = require("node:path");
const { open, tick } = require("./mini-booking.cjs");
const source = file => readFileSync(join(__dirname, "../../zzyl-mp-weixin", file), "utf8");

test("历史支付页与结果页忽略旧链接参数，直接回本人订单，不调用支付也不伪报成功", () => {
  for (const route of ["subPages/pay/index", "subPages/success/index"]) {
    const page = open(route).setup();
    page.load({ item: "%无法解析" });
    assert.equal(page.url, "/subPages/order/index");
    assert.equal(page.requests.length, 0);
    assert.doesNotMatch(source(route + ".js"), /requestPayment|placeOrderJson/);
    assert.doesNotMatch(source(route + ".wxml"), /确认支付|下单成功|支付成功/);
  }
});

const record = {
  id: 73, status: 0, projectName: "合成护理", amount: 12.5, unit: "次", elderName: "合成长者",
  serviceTime: "2035-06-01 10:30:00", createTime: "2035-05-15 12:30:00"
};

test("订单列表按状态读取，详情只传编号，已完成订单不可取消", async () => {
  const page = open("subPages/order/index", async () => ({ code: 200, data: { rows: [record], total: 1 } })).setup();
  await page.show();
  assert.equal(page.requests[0].url, "/orders/order/page");
  await page.render().c(1);
  assert.equal(page.requests[1].params.status, 0);
  const list = open("subPages/order/components/list").setup(page.render().f);
  const item = list.render().items[0];
  assert.equal(item.price, "12.50");
  assert.equal(item.state, "待服务");
  item.open();
  assert.equal(list.url, "/subPages/order/details?id=73");
  const done = open("subPages/order/details", async () => ({ code: 200, data: { ...record, status: 1, billId: 18 } })).setup();
  done.load({ id: "73" });
  await done.show();
  assert.equal(done.render().pending, false);
  done.render().viewBill();
  assert.equal(done.url, "/subPages/bill/index?billId=18");
});

test("取消页以服务端状态为准，重复确认仅提交一次，旧链接不发退款或删除请求", async () => {
  let succeed = false;
  const page = open("subPages/order/cancel", async ({ method }) =>
    method === "get" ? { code: 200, data: record } : { code: succeed ? 200 : 409 }).setup();
  page.load({ id: "73", type: "refund" });
  await page.show();
  await Promise.all([page.render().submit(), page.render().submit()]);
  const writes = () => page.requests.filter(r => r.method === "post");
  assert.equal(writes().length, 1);
  assert.equal(writes()[0].url, "/orders/73/cancel");
  assert.equal(page.back, undefined);
  succeed = true;
  await page.render().submit();
  assert.equal(page.back, true);
  const stale = open("subPages/order/cancel", async () => ({ code: 200, data: { ...record, status: 2 } })).setup();
  stale.load({ id: "73" });
  await stale.show();
  await stale.render().submit();
  assert.equal(stale.requests.length, 1);
  assert.doesNotMatch(source("pages/api/order.js"), /refund|delete|reason=/);
});

test("订单详情遇到无效编号、业务失败或关联已失效均不泄露上一次页面数据", async () => {
  let valid = true;
  const page = open("subPages/order/details", async () => valid
    ? { code: 200, data: record } : { code: 403, msg: "内部信息" }).setup();
  page.load({ id: "73" });
  await page.show();
  assert.equal(page.render().order.elderName, "合成长者");
  valid = false;
  await page.show();
  assert.equal(page.render().order, null);
  assert.equal(page.messages.includes("内部信息"), false);
  page.load({ id: "73?other=8" });
  await page.show();
  assert.equal(page.requests.length, 2);
});
