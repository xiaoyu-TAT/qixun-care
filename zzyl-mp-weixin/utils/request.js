"use strict";
const { index } = require("../common/vendor.js");
const { baseUrl, notToLoginApiUrl = [] } = require("./env.js");
const session = () => index.getStorageSync("token") || "";
let redirecting = false;

function loginOnce(url) {
  if (redirecting || url === "/user/login" || notToLoginApiUrl.includes(url)) return;
  redirecting = true;
  setTimeout(() => {
    const pages = getCurrentPages();
    const page = pages[pages.length - 1];
    // 等待期间可能已手动登录，或已经打开了登录页。
    if (session() || (page && page.route === "pages/login/index")) {
      redirecting = false;
      return;
    }
    index.navigateTo({
      url: "/pages/login/index",
      complete() { redirecting = false; }
    });
  }, 1000);
}

function request({ url = "", params = {}, method = "GET" }) {
  const token = session();
  return new Promise((resolve, reject) => {
    index.request({
      url: baseUrl + url,
      data: params,
      header: { "Content-Type": "application/json;charset=UTF-8", authorization: token },
      method,
      success({ data, statusCode }) {
        // 迟到的响应不能清除新登录，也不能把前一位会员的数据交给当前页面。
        if (session() !== token) return resolve({ code: 401, msg: "登录状态已变化，请刷新页面。" });
        if (statusCode === 401 || (data && Number(data.code) === 401)) {
          index.removeStorageSync("token");
          index.removeStorageSync("nickName");
          loginOnce(url);
          return resolve({ code: 401, msg: "请重新登录。" });
        }
        if (statusCode === 403 && (!data || data.code !== 403)) {
          return resolve({ code: 403, msg: "权限不足，请核对家属关联或联系管理员。" });
        }
        if (!data || typeof data.code !== "number") {
          return resolve({ code: 500, msg: "服务暂时不可用，请稍后重试。" });
        }
        resolve(data);
      },
      fail() {
        reject({ data: { msg: "请求失败，请检查网络后重试。" } });
      }
    });
  });
}
exports.request = request;
