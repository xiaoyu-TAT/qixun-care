"use strict";
const { request } = require("../../utils/request.js");
exports.getBillList = params => request({ url: "/bill/page", method: "get", params });
exports.getBillDetail = id => request({ url: "/bill/" + id, method: "get" });
exports.confirmBill = id => request({ url: "/bill/" + id + "/confirm", method: "put" });
