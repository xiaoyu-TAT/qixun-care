"use strict";
const vendor = require("../common/vendor.js");
const { decimalsReplenish } = require("../utils/index.js");

function back() {
  if (getCurrentPages().length > 1) vendor.index.navigateBack({ delta: 1 });
  else vendor.index.reLaunch({ url: "/pages/my/index" });
}

function heading(title) {
  return {
    a: vendor.p({ title, isShowBack: true, handleToLink: back }),
    top: vendor.index.getMenuButtonBoundingClientRect().bottom + 12 + "px"
  };
}

function item(row) {
  return { ...row, price: decimalsReplenish(row.amount), state: ["待服务", "已完成", "已取消"][row.status] };
}

exports.heading = heading;
exports.item = item;
exports.validId = id => /^[1-9]\d*$/.test(String(id)) && Number.isSafeInteger(Number(id));
