"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { readFileSync } = require("node:fs");
const { join } = require("node:path");
const { runInNewContext } = require("node:vm");
const { open } = require("./mini-booking.cjs");

const route = "subPages/contract/index";
const read = file => readFileSync(join(__dirname, "../../zzyl-mp-weixin", file), "utf8");
const contract = {
  contractNo: "****3102", elderName: "合成长者", signDate: "2035-02-01",
  startTime: "2035-02-03", endTime: "2036-02-02", status: "生效中"
};
const ok = (records, total = records.length) => ({
  code: 200, data: { records, total, pages: Math.ceil(total / 10) }
});
const first = ok(Array.from({ length: 10 }, (_, i) => ({ ...contract, elderName: "合成家人" + i })), 11);

// 执行实际页面、API 和请求封装，只替换微信环境、定时器和网络。
function createPage() {
  const storage = { token: "模拟甲" };
  const calls = [], timers = [], links = [];
  const wx = {
    getStorageSync: key => storage[key] || "",
    removeStorageSync(key) { delete storage[key]; },
    request(options) { calls.push(options); },
    navigateTo({ url }) { links.push(url); },
    stopPullDownRefresh() { page.stopped++; }
  };
  const modules = { "vendor.js": { index: wx }, "env.js": { baseUrl: "/member" } };
  let page;
  for (const file of ["utils/request.js", "pages/api/contract.js", route + ".js"]) {
    const exports = {};
    runInNewContext(read(file), {
      exports, wx, getCurrentPages: () => [{ route }], setTimeout: fn => timers.push(fn),
      require: name => modules[name.split("/").pop()],
      Page(options) {
        page = { ...options, calls, links, storage, stopped: 0,
          setData(patch) { Object.assign(this.data, patch); },
          reply(data, index = calls.length - 1) { calls[index].success({ statusCode: 200, data }); },
          flush() { timers.splice(0).forEach(fn => fn()); }
        };
      }
    });
    modules[file.split("/").pop()] = exports;
  }
  page.onLoad({ memberId: "999", elderId: "123", pageNum: "3" });
  return page;
}

test("我的合同保留登录入口，页面只提供合同摘要及核对路径", () => {
  const mine = open("pages/my/index").setup();
  mine.show();
  mine.render().f();
  assert.equal(mine.url, "/" + route);
  delete mine.storage.token;
  mine.show();
  mine.render().f();
  assert.equal(mine.url, "/pages/login/index");
  const wxml = read(route + ".wxml");
  assert.match(wxml, /合同摘要/);
  assert.match(wxml, /绑定家人/);
  assert.match(wxml, /联系.*机构/);
  for (const key of Object.keys(contract)) assert.ok(wxml.includes("item." + key), key);
  assert.doesNotMatch(wxml + read(route + ".json") + read(route + ".js"),
    /pdf|下载|复制链接|setClipboardData|openDocument|downloadFile|elderVo/i);
  assert.equal(JSON.parse(read(route + ".json")).enablePullDownRefresh, true);
});

test("按会员会话查询，分页只传 pageNum 和 pageSize，重复触底、末页不多发", async () => {
  const page = createPage();
  const show = page.onShow();
  const request = page.calls[0];
  assert.equal(request.url, "/member/contract/list");
  assert.equal(request.method, "GET");
  assert.equal(request.header.authorization, page.storage.token);
  assert.deepEqual({ ...request.data }, { pageNum: 1, pageSize: 10 });
  page.reply(first);
  await show;
  const more = page.onReachBottom();
  page.onReachBottom();
  assert.deepEqual({ ...page.calls[1].data }, { pageNum: 2, pageSize: 10 });
  page.reply(ok([{ ...contract, pdfUrl: "合成附件", thirdPartyPhone: "合成电话" }], 11));
  await more;
  assert.equal(page.data.rows.length, 11);
  for (const [key, value] of Object.entries(contract)) assert.equal(page.data.rows[10][key], value);
  assert.doesNotMatch(JSON.stringify(page.data), /合成附件|合成电话|模拟甲/);
  page.onReachBottom();
  assert.equal(page.calls.length, 2);
});

test("下拉刷新和重新进入都从首页重查，迟到的旧分页不能恢复已失效的合同", async () => {
  const page = createPage();
  const show = page.onShow();
  page.reply(first);
  await show;
  const stale = page.onReachBottom();
  const refresh = page.onPullDownRefresh();
  assert.equal(page.calls.at(-1).data.pageNum, 1);
  assert.equal(page.data.rows.length, 0);
  page.reply(ok([]));
  await refresh;
  page.reply(ok([contract], 11), 1);
  await stale;
  assert.equal(page.stopped, 1);
  assert.equal(page.data.rows.length, 0);
  assert.equal(page.data.error, "");
  const next = page.onShow();
  page.reply(ok([contract]));
  await next;
  assert.equal(page.data.rows.length, 1);
  page.onHide();
  assert.equal(page.data.rows.length, 0);
  const pending = page.onShow();
  page.onUnload();
  page.reply(first);
  await pending;
  assert.equal(page.data.rows.length, 0);
});

test("游客不请求，登录过期由请求层统一跳转，重新登录仅显示本次数据", async () => {
  const page = createPage();
  delete page.storage.token;
  await page.onShow();
  assert.equal(page.calls.length, 0);
  assert.equal(page.data.needsLogin, true);
  page.login();
  assert.deepEqual(page.links, ["/pages/login/index"]);
  page.storage.token = "模拟甲";
  const show = page.onShow();
  page.reply(first);
  await show;
  const more = page.onReachBottom();
  page.reply({ code: 401 });
  await more;
  assert.equal(page.data.rows.length, 0);
  assert.equal(page.storage.token, undefined);
  assert.equal(page.links.length, 1);
  page.flush();
  assert.equal(page.links.length, 2);
  page.storage.token = "模拟乙";
  const login = page.onShow();
  assert.equal(page.calls.at(-1).data.pageNum, 1);
  page.reply(ok([]));
  await login;
  assert.equal(page.data.needsLogin, false);
  assert.equal(page.data.rows.length, 0);
});

test("换账号不能拼接上一位的合同，旧响应不能覆盖新会话", async () => {
  const page = createPage();
  const show = page.onShow();
  page.reply(first);
  await show;
  page.storage.token = "模拟乙";
  const changed = page.onReachBottom();
  assert.equal(page.data.rows.length, 0);
  assert.equal(page.calls.at(-1).data.pageNum, 1);
  page.storage.token = "模拟丙";
  const latest = page.onShow();
  page.reply(ok([contract]));
  await latest;
  page.reply(first, 1);
  await changed;
  assert.equal(page.data.rows.length, 1);
  assert.equal(page.data.rows[0].elderName, contract.elderName);
  assert.equal(page.storage.token, "模拟丙");
});

test("刷新失败和异常响应不显示内部报错，重试可恢复，失去权限后清空已加载记录", async () => {
  const page = createPage();
  const refresh = page.onPullDownRefresh();
  page.calls[0].fail({ errMsg: "内部错误" });
  await refresh;
  assert.equal(page.stopped, 1);
  for (const result of [{ code: 500, msg: "内部错误" }, { code: 200, data: {} }]) {
    assert.match(page.data.error, /重试/);
    const retry = page.retry();
    page.reply(result);
    await retry;
    assert.doesNotMatch(page.data.error, /内部错误/);
    assert.equal(page.data.rows.length, 0);
  }
  const retry = page.retry();
  page.reply(first);
  await retry;
  assert.equal(page.data.rows.length, 10);
  const more = page.onReachBottom();
  page.reply({ code: 403, msg: "内部错误" });
  await more;
  assert.match(page.data.error, /绑定/);
  assert.equal(page.data.rows.length, 0);
  assert.equal(page.data.needsLogin, false);
});

test("翻页失败重试原页，合同总数变化时清空旧记录并重新核对首页", async () => {
  const page = createPage();
  const show = page.onShow();
  page.reply(first);
  await show;
  const more = page.onReachBottom();
  page.calls[1].fail();
  await more;
  assert.match(page.data.error, /网络/);
  page.onReachBottom();
  const retry = page.retry();
  assert.equal(page.calls.length, 3);
  assert.equal(page.calls[2].data.pageNum, 2);
  page.reply(ok([], 1));
  await new Promise(resolve => setImmediate(resolve));
  assert.equal(page.data.rows.length, 0);
  assert.equal(page.calls[3].data.pageNum, 1);
  page.reply(ok([contract]));
  await retry;
  assert.equal(page.data.rows.length, 1);
  assert.equal(page.data.rows[0].elderName, contract.elderName);
});

test("请求途中更换登录账号，旧会话的网络失败也不能保留上一位的合同", async () => {
  const page = createPage();
  const show = page.onShow();
  page.reply(first);
  await show;
  const more = page.onReachBottom();
  page.storage.token = "模拟乙";
  page.calls[1].fail();
  await more;
  assert.equal(page.data.rows.length, 0);
  assert.match(page.data.error, /账号/);
  assert.equal(page.data.needsLogin, false);
  const retry = page.retry();
  assert.equal(page.calls[2].data.pageNum, 1);
  page.reply(ok([]));
  await retry;
  assert.equal(page.data.error, "");
});
