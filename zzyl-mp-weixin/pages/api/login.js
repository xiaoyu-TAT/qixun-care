"use strict";
const utils_request = require("../../utils/request.js");
const login = (code) => utils_request.request({
  url: "/user/login",
  method: "POST",
  params: { code }
});
const getPhoneStatus = () => utils_request.request({ url: "/user/phone" });
const bindPhone = (phoneCode) => utils_request.request({
  url: "/user/phone",
  method: "POST",
  params: { phoneCode }
});
exports.login = login;
exports.getPhoneStatus = getPhoneStatus;
exports.bindPhone = bindPhone;
