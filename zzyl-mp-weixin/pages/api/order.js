"use strict";
const { request } = require("../../utils/request.js");
exports.getOrderList = params => request({ url: "/orders/order/page", method: "get", params });
exports.getOrderDetail = id => request({ url: "/orders/" + id, method: "get" });
exports.cancelOrder = id => request({ url: "/orders/" + id + "/cancel", method: "post" });
exports.reviewOrder = (id, params) => request({ url: "/orders/" + id + "/review", method: "post", params });
