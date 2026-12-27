"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { readFileSync } = require("node:fs");
const { join } = require("node:path");
const { runInNewContext } = require("node:vm");

function client() {
  const storage = { token: "会话甲", nickName: "模拟家属甲" };
  const pending = [], navigations = [], timers = [];
  const pages = [{ route: "subPages/order/index" }];
  const index = {
    request(options) { pending.push(options); },
    getStorageSync: key => storage[key] || "",
    removeStorageSync(key) { delete storage[key]; },
    navigateTo(options) { navigations.push(options); }
  };
  const exports = {};
  runInNewContext(readFileSync(join(__dirname, "../../zzyl-mp-weixin/utils/request.js"), "utf8"), {
    exports, getCurrentPages: () => pages, setTimeout: fn => timers.push(fn),
    require: name => name.endsWith("vendor.js") ? { index }
      : { baseUrl: "/member", notToLoginApiUrl: ["/guest"] }
  });
  return {
    pending, navigations, storage, pages, flush() { timers.splice(0).forEach(fn => fn()); },
    get: (url = "/orders/order/page") => exports.request({ url })
  };
}

test("旧会话过期或成功响应都不能影响新登录及其页面", async () => {
  const c = client();
  const old = [c.get(), c.get()];
  assert.equal(c.pending[0].url, "/member/orders/order/page");
  assert.equal(c.pending[0].header.authorization, "会话甲");
  Object.assign(c.storage, { token: "会话乙", nickName: "模拟家属乙" });
  c.pending[0].success({ data: { code: 401 } });
  c.pending[1].success({ data: { code: 200, data: ["旧页面"] } });
  c.flush();
  assert.deepEqual(c.storage, { token: "会话乙", nickName: "模拟家属乙" });
  assert.equal(c.navigations.length, 0);
  for (const response of await Promise.all(old)) {
    assert.equal(response.code, 401);
    assert.equal(response.data, undefined);
  }
});

test("多个过期响应清除本次会话并合并登录跳转，停留在登录页时不叠加", async () => {
  const c = client();
  const results = [c.get(), c.get(), c.get()];
  for (const req of c.pending) req.success({ data: { code: 401 } });
  assert.deepEqual((await Promise.all(results)).map(r => r.code), [401, 401, 401]);
  assert.deepEqual(c.storage, {});
  c.flush();
  assert.equal(c.navigations.length, 1);
  assert.equal(c.navigations[0].url, "/pages/login/index");
  c.pages.push({ route: "pages/login/index" });
  c.navigations[0].complete?.();
  const another = c.get();
  c.pending.at(-1).success({ data: { code: 401 } });
  await another;
  c.flush();
  assert.equal(c.navigations.length, 1);
});

test("跳转之前已重新登录、免跳接口均不打开登录页，HTTP 401 也可识别", async () => {
  const c = client();
  const result = c.get();
  c.pending[0].success({ statusCode: 401, data: "" });
  assert.equal((await result).code, 401);
  assert.deepEqual(c.storage, {});
  c.storage.token = "会话乙";
  c.flush();
  assert.equal(c.navigations.length, 0);
  const guest = c.get("/guest");
  c.pending[1].success({ data: { code: 401 } });
  await guest;
  c.flush();
  assert.equal(c.navigations.length, 0);
  assert.deepEqual(c.storage, {});
});

test("403 和业务冲突原样返回，网络异常不携带底层错误信息，不清登录", async () => {
  const c = client();
  for (const data of [{ code: 403 }, { code: 500, reason: "FULL" }, { code: 200, data: true }]) {
    const result = c.get();
    c.pending.at(-1).success({ data });
    assert.deepEqual(await result, data);
  }
  const result = c.get();
  c.pending.at(-1).fail({ data: "内部错误详情" });
  await assert.rejects(result, err => !JSON.stringify(err).includes("内部错误详情"));
  c.flush();
  assert.equal(c.navigations.length, 0);
  assert.equal(c.storage.token, "会话甲");
});

test("游客并发过期也只跳一次，跳转失败后允许重试，登录接口自身不再跳登录", async () => {
  const c = client();
  delete c.storage.token;
  const results = [c.get(), c.get()];
  c.pending.forEach(item => item.success({ data: { code: 401 } }));
  await Promise.all(results);
  c.flush();
  assert.equal(c.navigations.length, 1);
  c.navigations[0].complete();
  const retry = c.get();
  c.pending.at(-1).success({ data: { code: 401 } });
  await retry;
  c.flush();
  assert.equal(c.navigations.length, 2);
  c.navigations[1].complete();
  const login = c.get("/user/login");
  c.pending.at(-1).success({ data: { code: 401 } });
  await login;
  c.flush();
  assert.equal(c.navigations.length, 2);
});

test("HTTP 403 不触发清理会话或登录跳转", async () => {
  const c = client();
  const forbidden = c.get();
  c.pending[0].success({ statusCode: 403, data: "" });
  assert.equal((await forbidden).code, 403);
  c.flush();
  assert.equal(c.navigations.length, 0);
  assert.equal(c.storage.token, "会话甲");
});
