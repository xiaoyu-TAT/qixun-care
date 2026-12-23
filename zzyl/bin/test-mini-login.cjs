"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { readFileSync } = require("node:fs");
const { join } = require("node:path");
const { runInNewContext } = require("node:vm");

const read = file => readFileSync(join(__dirname, "../../zzyl-mp-weixin/pages", file), "utf8");
const tick = () => new Promise(resolve => setImmediate(resolve));

// 运行真实页面和会员 API，隔离微信、网络和本地存储。
function openPage(path, { login, request } = {}) {
  const state = { messages: [], storage: {}, attempts: 0, requests: [] };
  const wx = {
    createPage(page) {
      const render = page.setup();
      state.render = () => render({});
    },
    login(options) {
      state.attempts++;
      if (login) return login(options);
      options.success({ code: "模拟登录码" });
    },
    showModal({ content }) { state.messages.push(content); },
    showToast({ title }) { state.messages.push(title); },
    setStorageSync(key, value) { state.storage[key] = value; },
    navigateBack() { state.back = true; },
    redirectTo({ url }) { state.redirect = url; }
  };
  const vendor = {
    wx$1: wx, index: wx, useStore: () => ({ state: { router: "pages/my/index" }, commit() {} }),
    ref: value => ({ value }), onLoad() {}, onShow(fn) { state.show = fn; },
    _export_sfc: page => page, p: value => value, o: fn => fn, sr() {}
  };
  const client = {
    async request({ url, method = "GET", params }) {
      state.requests.push({ url, method, params });
      if (request) return request(method);
      return { code: 200, data: { token: "模拟令牌", nickName: "模拟家属" } };
    }
  };
  const api = {};
  runInNewContext(read("api/login.js"), { exports: api, require: () => client });
  runInNewContext(read(path + ".js"), {
    wx, getCurrentPages: () => [{ route: "pages/my/index" }, { route: "pages/" + path }],
    require(name) {
      if (name.endsWith("vendor.js")) return vendor;
      if (name.endsWith("api/login.js")) return api;
      if (name.endsWith("utils/index.js")) return { tostTip: text => state.messages.push(text) };
    }
  });
  return state;
}

test("快速登录只提交微信登录码，保存会员身份并返回来源页", async () => {
  assert.doesNotMatch(read("login/index.wxml"), /getPhoneNumber|bindgetphonenumber/);
  const r = openPage("login/index");
  r.render().b();
  await tick();
  assert.equal(r.attempts, 1);
  assert.equal(r.requests.length, 1);
  assert.equal(r.requests[0].url, "/user/login");
  assert.deepEqual({ ...r.requests[0].params }, { code: "模拟登录码" });
  assert.deepEqual(r.storage, { token: "模拟令牌", nickName: "模拟家属" });
  assert.equal(r.back, true);
});

test("登录进行中连点只请求一次，失败后允许重试", async () => {
  const r = openPage("login/index", { request: () => ({ code: 400 }) });
  r.render().b();
  r.render().b();
  assert.equal(r.attempts, 1);
  await tick();
  r.render().b();
  await tick();
  assert.equal(r.attempts, 2);
  assert.doesNotMatch(r.messages.join(""), /手机号/);
});

test("微信登录失败、业务失败和断网均提示重试，且不泄露错误详情", async () => {
  for (const options of [
    { login: ({ fail }) => fail({ errMsg: "内部详情" }) },
    { login: ({ success }) => success({}) },
    { request: () => ({ code: 500, msg: "内部详情" }) },
    { request: () => { throw Error("内部详情"); } }
  ]) {
    const r = openPage("login/index", options);
    r.render().b();
    await tick();
    assert.equal(r.messages.length, 1);
    assert.doesNotMatch(r.messages[0], /内部详情|手机号/);
    assert.deepEqual(r.storage, {});
  }
});

test("微信登录配置有误时提示联系管理员，不要求重复授权", async () => {
  const msg = "微信登录配置有误，请联系管理员检查小程序配置。";
  const r = openPage("login/index", { request: () => ({ code: 500, msg }) });
  r.render().b();
  await tick();
  assert.deepEqual(r.messages, [msg]);
  assert.deepEqual(r.storage, {});
});

test("进入绑定家人页才查询手机号状态，未授权时不进入家人表单", async () => {
  const r = openPage("family/binding", { request: () => ({ code: 200, data: false }) });
  await r.show();
  assert.equal(r.render().phoneState, "unbound");
  for (const errMsg of ["getPhoneNumber:fail no permission", "getPhoneNumber:fail user deny", "getPhoneNumber:ok"]) {
    await r.render().authorizePhone({ detail: { errMsg } });
    assert.equal(r.render().phoneState, "unbound");
  }
  assert.match(r.messages[0], /权限.*管理员/);
  assert.match(r.messages[1], /授权/);
  assert.equal(r.requests.length, 1);
  assert.equal(r.requests[0].url, "/user/phone");
  assert.equal(r.requests[0].method, "GET");
  assert.equal(r.attempts, 0);
});

test("仅在微信授权成功后发送手机号凭证，服务端确认后才允许绑定家人", async () => {
  for (const success of [true, false]) {
    const r = openPage("family/binding", {
      request: method => method === "GET" ? { code: 200, data: false } :
        success ? { code: 200, data: true } : { code: 500, msg: "内部详情" }
    });
    await r.show();
    await r.render().authorizePhone({ detail: { errMsg: "getPhoneNumber:ok", code: "模拟手机号授权码" } });
    assert.equal(r.requests.length, 2);
    assert.equal(r.requests[1].url, "/user/phone");
    assert.equal(r.requests[1].method, "POST");
    assert.deepEqual({ ...r.requests[1].params }, { phoneCode: "模拟手机号授权码" });
    assert.equal(r.render().phoneState, success ? "bound" : "unbound");
    assert.doesNotMatch(r.messages.join(""), /内部详情/);
    assert.deepEqual(r.storage, {});
  }
});

test("已绑定手机号的会员直接进入表单，状态查询失败时允许重试", async () => {
  let ready = false;
  const r = openPage("family/binding", { request: () => ready ? { code: 200, data: true } : { code: 500 } });
  await r.show();
  assert.equal(r.render().phoneState, "failed");
  ready = true;
  await r.render().retryPhone();
  assert.equal(r.render().phoneState, "bound");
  assert.equal(r.requests.every(item => item.method === "GET"), true);
});
