"use strict";
const utils_request = require("../../utils/request.js");
const getServiceList = (params) => utils_request.request({
  url: "/orders/project/page",
  method: "GET",
  params
});
const goodsDetail = (id) => utils_request.request({
  url: `/orders/project/${id}`,
  method: "GET"
});
const submitOrder = (params) => utils_request.request({
  url: `/orders`,
  method: "post",
  params
});
const checkOrder = (params) => utils_request.request({
  url: `/orders/check`,
  method: "post",
  params
});
exports.getServiceList = getServiceList;
exports.goodsDetail = goodsDetail;
exports.submitOrder = submitOrder;
exports.checkOrder = checkOrder;
