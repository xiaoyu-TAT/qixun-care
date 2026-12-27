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

const service = { id: 8, name: "合成护理", unit: "次", price: 12.5, canOrder: true };
const selection = { projectId: 8, linkId: 88, elderId: 42, serviceTime: "2035-06-01 09:05:00" };

test("详情和确认页只在内存传选项，按服务端价格核对，不把家人和费用放进链接", async () => {
  const user = { goodsData: {} };
  const page = open("pages/service/details", async () => ({ code: 200, data: service }), user).setup();
  page.load({ id: 8 });
  await tick();
  page.render().w({ id: 88, elderId: 42, elderName: "合成长者", elderVo: { name: "合成长者" } });
  page.render().r("2035.6.1 9:5", { year: 2035, month: 6, day: 1, hour: 9, mins: 5 });
  await page.render().p();
  assert.equal(page.url, "/pages/service/orderVerify");
  assert.deepEqual({ ...user.goodsData.selection }, selection);
  const verify = open("pages/service/orderVerify", async () => ({
    code: 200, data: { ...record, serviceTime: selection.serviceTime, amount: 15 }
  }), user).setup();
  await verify.load({ item: "旧参数" });
  assert.equal(verify.requests[0].url, "/orders/check");
  assert.deepEqual({ ...verify.requests[0].params }, selection);
  assert.equal(verify.render().price, "15.00");
  assert.equal(user.goodsData.selection, undefined);
});

test("重试使用同一请求号，确认前后价格变动要求重新核对，成功只跳本人订单", async () => {
  const user = { goodsData: { ...service, selection } };
  let outcome = 500;
  const page = open("pages/service/orderVerify", async ({ url }) =>
    url === "/orders/check" ? { code: 200, data: { ...record, serviceTime: selection.serviceTime } }
      : { code: outcome, msg: "内部错误", data: { id: 73 } }, user).setup();
  await page.load({});
  await Promise.all([page.render().submit(), page.render().submit()]);
  assert.equal(page.requests.length, 2);
  assert.equal(page.requests[1].params.expectedAmount, "12.50");
  assert.equal(page.requests[1].params.expectedName, "合成护理");
  assert.equal(page.requests[1].params.expectedUnit, "次");
  assert.equal(page.url, undefined);
  assert.equal(page.messages.includes("内部错误"), false);
  outcome = 409;
  await page.render().submit();
  assert.equal(page.requests[2].params.requestId, page.requests[1].params.requestId);
  assert.match(page.requests[2].params.requestId, /^[A-Za-z0-9_-]{16,64}$/);
  assert.equal(page.render().quote, null);
  await page.render().retry();
  outcome = 200;
  await page.render().submit();
  assert.equal(page.url, "/subPages/order/details?id=73");
  assert.equal(page.requests.at(-1).url, "/orders");
});

test("直接进入确认页不接受旧链接金额、身份或订单参数，不发起创建请求", async () => {
  const page = open("pages/service/orderVerify", async () => ({ code: 200 }), { goodsData: {} }).setup();
  await page.load({ item: encodeURIComponent(JSON.stringify({ ...selection, amount: 1 })) });
  await page.render().submit();
  assert.equal(page.requests.length, 0);
  assert.equal(page.render().quote, null);
  for (const file of ["pages/service/details.js", "pages/service/orderVerify.js", "pages/api/service.js"]) {
    assert.doesNotMatch(source(file), /console\.log|requestPayment|goodsPay|\/subPages\/pay/);
  }
});

test("切换会员后确认页不再展示上一会员的报价，也不能使用其草稿下单", async () => {
  const user = { goodsData: { ...service, selection } };
  const page = open("pages/service/orderVerify", async () => ({ code: 200, data: record }), user).setup();
  await page.load({});
  page.storage.token = "另一次模拟会话";
  page.show();
  await page.render().submit();
  assert.equal(page.render().quote, null);
  assert.equal(page.requests.length, 1);
});

test("订单状态筛选支持服务中和已中止，均不可取消或评价", async () => {
  for (const [status, label] of [[3, "服务中"], [4, "已中止"]]) {
    const row = { ...record, status, startedAt: "2035-06-01 10:31:00" };
    const page = open("subPages/order/index", async () => ({ code: 200, data: { rows: [row], total: 1 } })).setup();
    const list = open("subPages/order/components/list").setup({ ...page.render().f, items: [row] });
    const tab = list.render().tabs.find(item => item.label === label);
    tab.choose();
    await page.render().c(list.events[0][1]);
    assert.equal(page.requests[0].params.status, status);
    assert.equal(list.render().items[0].state, label);
    const detail = open("subPages/order/details", async () => ({ code: 200, data: row })).setup();
    detail.load({ id: "73" });
    await detail.show();
    assert.equal(detail.render().pending, false);
    await detail.render().submitReview();
    assert.equal(detail.requests.length, 1);
  }
});

test("本人仅能评价有效关联已完成订单一次，失败保留草稿，重试只上传评分与评价并重查", async () => {
  let saved = false;
  let attempts = 0;
  const page = open("subPages/order/details", async ({ method }) => {
    if (method === "get") return { code: 200, data: {
      ...record, status: 1, canReview: !saved, ...(saved ? { rating: 4, reviewNote: "合成评价" } : {})
    } };
    saved = ++attempts === 2;
    return { code: saved ? 200 : 500, msg: "内部信息" };
  }).setup();
  page.load({ id: "73" });
  await page.show();
  await page.render().submitReview();
  assert.equal(page.requests.length, 1);
  page.render().stars[3].choose();
  page.render().inputReview({ detail: { value: " 合成评价 " } });
  await page.render().submitReview();
  assert.equal(page.render().reviewNote.trim(), "合成评价");
  assert.equal(page.messages.includes("内部信息"), false);
  await Promise.all([page.render().submitReview(), page.render().submitReview()]);
  assert.equal(attempts, 2);
  assert.equal(page.requests[1].url, "/orders/73/review");
  assert.deepEqual({ ...page.requests[1].params }, { rating: 4, reviewNote: "合成评价" });
  assert.equal(page.render().order.rating, 4);
  assert.equal(page.render().order.canReview, false);
  await page.render().submitReview();
  assert.equal(attempts, 2);
});

test("评价遇到并发冲突重新读取原评价，切换登录后不沿用草稿", async () => {
  let saved = false;
  const page = open("subPages/order/details", async ({ method }) => {
    if (method === "get") return { code: 200, data: { ...record, status: 1, canReview: !saved, rating: saved ? 2 : null } };
    saved = true;
    return { code: 409 };
  }).setup();
  page.load({ id: "73" });
  await page.show();
  page.render().stars[2].choose();
  await page.render().submitReview();
  assert.equal(page.render().order.rating, 2);
  saved = false;
  await page.show();
  page.render().stars[2].choose();
  page.render().inputReview({ detail: { value: "旧会话草稿" } });
  page.storage.token = "另一次模拟会话";
  await page.show();
  assert.equal(page.render().reviewNote, "");
  await page.render().submitReview();
  assert.equal(page.requests.filter(r => r.method === "post").length, 1);
});
