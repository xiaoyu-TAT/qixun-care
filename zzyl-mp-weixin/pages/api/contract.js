"use strict";
const { request } = require("../../utils/request.js");
exports.getContractList = ({ pageNum, pageSize }) => request({
  url: "/contract/list",
  method: "GET",
  params: { pageNum, pageSize }
});
