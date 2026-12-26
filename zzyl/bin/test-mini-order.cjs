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
