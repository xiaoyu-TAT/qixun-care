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
const ok = (records, total = records.length, pageSize = 10) => ({
  code: 200, data: { records, total, pages: Math.ceil(total / pageSize) }
});
const first = ok(Array.from({ length: 10 }, (_, i) => ({ ...contract, elderName: "合成家人" + i })), 11);
const contracts = total => Array.from({ length: total }, (_, i) => ({ ...contract, elderName: "家人" + i }));
const nextTurn = () => new Promise(resolve => setImmediate(resolve));

// 按页面实际发出的分页参数，从当前排序后的合同列表取数。
function replyList(page, rows, { index = page.calls.length - 1, revision = "版本甲" } = {}) {
  const { pageNum, pageSize } = page.calls[index].data;
  const offset = (pageNum - 1) * pageSize;
  const result = ok(rows.slice(offset, offset + pageSize), rows.length, pageSize);
  if (revision !== null) result.data.revision = revision;
  page.reply(result, index);
}

async function replyBatch(page, rows, revision) {
  replyList(page, rows, { revision });
  await nextTurn();
}

async function loadThrough(page, rows, limit = 100) {
  let expectedRequests = 0;
  for (let size = 10; size <= limit; size += 10) {
    const loading = size === 10 ? page.onShow() : page.onReachBottom();
    const pageSize = Math.min(size, 100);
    for (let pageNum = 1; pageNum <= Math.ceil(size / pageSize); pageNum++) {
      assert.deepEqual({ ...page.calls.at(-1).data }, { pageNum, pageSize });
      await replyBatch(page, rows);
      expectedRequests++;
    }
    await loading;
    assert.equal(page.calls.length, expectedRequests);
    assert.equal(page.data.rows.length, size);
  }
}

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
        page = { ...options, calls, links, storage, stopped: 0, rendered: [],
          setData(patch) {
            if (patch.rows && patch.rows.length) this.rendered.push(patch.rows);
            Object.assign(this.data, patch);
          },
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
  assert.deepEqual({ ...page.calls[1].data }, { pageNum: 1, pageSize: 20 });
  replyList(page, [...first.data.records, { ...contract, pdfUrl: "合成附件", thirdPartyPhone: "合成电话" }]);
  await more;
  assert.equal(page.data.rows.length, 11);
  for (const [key, value] of Object.entries(contract)) assert.equal(page.data.rows[10][key], value);
  assert.doesNotMatch(JSON.stringify(page.data), /合成附件|合成电话|模拟甲/);
  page.onReachBottom();
  assert.equal(page.calls.length, 2);
});

test("第 11 份合同续签到首位且总数不变，加载更多不漏续签、不重复原第 10 份", async () => {
  const page = createPage();
  const original = [...first.data.records, contract];
  const show = page.onShow();
  replyList(page, original);
  await show;
  const latest = [{ ...contract, signDate: "2035-02-02" }, ...first.data.records];
  const more = page.onReachBottom();
  replyList(page, latest);
  await more;
  // 所有合同的脱敏编号均相同，必须保留每一位家人。
  assert.deepEqual(Array.from(page.data.rows, row => row.elderName), latest.map(row => row.elderName));
  assert.equal(page.data.rows[0].signDate, latest[0].signDate);
  assert.equal(page.data.hasMore, false);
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
  replyList(page, [...first.data.records, contract], { index: 1 });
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

test("翻页失败重试相同范围，合同总数变化时用最新结果替换旧记录", async () => {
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
  assert.deepEqual({ ...page.calls[2].data }, { pageNum: 1, pageSize: 20 });
  replyList(page, [contract]);
  await retry;
  assert.equal(page.data.rows.length, 1);
  assert.equal(page.data.rows[0].elderName, contract.elderName);
});

test("第 111 份在加载更多前移到首位，按每批一百份重读并整批替换", async () => {
  const rows = contracts(111);
  const page = createPage();
  await loadThrough(page, rows);
  const latest = [rows.at(-1), ...rows.slice(0, -1)];
  const more = page.onReachBottom();
  assert.deepEqual({ ...page.calls.at(-1).data }, { pageNum: 1, pageSize: 100 });
  await replyBatch(page, latest, "版本乙");
  assert.equal(page.data.rows[0].elderName, "家人0");
  assert.deepEqual({ ...page.calls.at(-1).data }, { pageNum: 2, pageSize: 100 });
  replyList(page, latest, { revision: "版本乙" });
  await more;
  assert.deepEqual(Array.from(page.data.rows, row => row.elderName), latest.slice(0, 110).map(row => row.elderName));
  assert.equal(page.data.hasMore, true);

  const last = page.onReachBottom();
  await replyBatch(page, latest, "版本乙");
  page.storage.token = "模拟乙";
  replyList(page, latest, { revision: "版本乙" });
  await last;
  assert.equal(page.data.rows.length, 0);
  assert.match(page.data.error, /账号/);
});

for (const total of [101, 111, 201, 211]) {
  test(`${total} 份合同的最后一份在分批读取期间续签到首位，整次重读原范围`, async () => {
    const page = createPage();
    const rows = contracts(total);
    const latest = [{ ...rows.at(-1), signDate: "2035-02-02" }, ...rows.slice(0, -1)];
    const previous = total > 200 ? 200 : 100;
    await loadThrough(page, rows, previous);
    const start = page.calls.length;
    const rendered = page.rendered.length;
    const more = page.onReachBottom();
    const batches = Math.ceil(total / 100);
    for (let batch = 1; batch < batches; batch++) {
      await replyBatch(page, rows);
      assert.equal(page.data.rows.length, previous);
    }
    await replyBatch(page, latest, "版本乙");
    const displayed = Array.from(page.data.rows, row => row.elderName);
    assert.equal(new Set(displayed).size, displayed.length, "分批读取时重复显示家人");
    assert.equal(displayed.length, 0);
    assert.equal(page.data.busy, true);
    page.onReachBottom();
    page.retry();
    for (let pageNum = 1; pageNum <= batches; pageNum++) {
      assert.deepEqual({ ...page.calls.at(-1).data }, { pageNum, pageSize: 100 });
      assert.equal(page.data.rows.length, 0);
      await replyBatch(page, latest, "版本乙");
    }
    await more;
    assert.equal(page.calls.length - start, batches * 2);
    assert.equal(page.rendered.length - rendered, 1, "仅在所有批次一致后一次性显示");
    const expected = latest.slice(0, previous + 10);
    assert.deepEqual(Array.from(page.data.rows, row => row.elderName), expected.map(row => row.elderName));
    assert.equal(page.data.rows[0].signDate, latest[0].signDate);
    assert.equal(page.data.hasMore, total > expected.length);
    assert.equal(page.data.busy, false);
    assert.doesNotMatch(JSON.stringify([page.data, page.storage]), /revision|版本甲|版本乙/);
  });
}

test("分批读取期间合同总数变化，丢弃未完成列表并从首页重新核对", async () => {
  const page = createPage();
  const rows = contracts(101);
  const show = page.onShow();
  replyList(page, rows);
  await show;
  const more = page.load(110);
  await replyBatch(page, rows);
  await replyBatch(page, []);
  assert.equal(page.data.rows.length, 0);
  assert.deepEqual({ ...page.calls.at(-1).data }, { pageNum: 1, pageSize: 100 });
  replyList(page, []);
  await more;
  assert.equal(page.data.hasMore, false);
  assert.equal(page.data.error, "");
});

test("同总数的授权变化只影响第一批，即使第二批摘要完全相同也要重读", async () => {
  const page = createPage();
  const before = contracts(101);
  const after = before.slice();
  after[0] = after[1]; // 两份合同允许所有展示字段相同。
  await loadThrough(page, before);
  const more = page.onReachBottom();
  await replyBatch(page, before, "授权甲");
  await replyBatch(page, after, "授权乙");
  assert.equal(page.data.rows.length, 0);
  await replyBatch(page, after, "授权乙");
  await replyBatch(page, after, "授权乙");
  await more;
  assert.deepEqual(Array.from(page.data.rows, row => row.elderName), after.map(row => row.elderName));
  assert.notEqual(page.data.rows[0].key, page.data.rows[1].key);
});

test("合同连续变动只自动重读一次，手动重试仍从头读取原范围", async () => {
  const page = createPage();
  const rows = contracts(111);
  await loadThrough(page, rows);
  const start = page.calls.length;
  const more = page.onReachBottom();
  for (const revision of ["甲", "乙", "乙", "丙"]) await replyBatch(page, rows, revision);
  await more;
  page.onReachBottom();
  assert.deepEqual(page.calls.slice(start).map(call => call.data.pageNum), [1, 2, 1, 2]);
  assert.equal(page.data.rows.length, 0);
  assert.equal(page.data.hasMore, false);
  assert.equal(page.data.busy, false);
  assert.match(page.data.error, /刷新|重试/);
  const retry = page.retry();
  await replyBatch(page, rows, "丁");
  await replyBatch(page, rows, "丁");
  await retry;
  assert.equal(page.data.rows.length, 110);
  assert.equal(page.data.hasMore, true);
  assert.equal(page.data.error, "");
});

test("旧服务可单批展示，跨批时任一批缺少有效版本都不能拼接", async () => {
  const rows = contracts(101);
  const page = createPage();
  const show = page.onShow();
  await replyBatch(page, rows, null);
  await show;
  assert.equal(page.data.rows.length, 10);
  const hundred = page.load(100);
  await replyBatch(page, rows, null);
  await hundred;
  assert.equal(page.data.rows.length, 100);
  assert.equal(page.calls.length, 2);
  for (const revisions of [[null], ["甲", null], ["甲", "  "], [123]]) {
    const start = page.calls.length;
    const more = page.load(110);
    for (const revision of revisions) await replyBatch(page, rows, revision);
    await more;
    assert.equal(page.calls.length - start, revisions.length);
    assert.equal(page.data.rows.length, 0);
    assert.equal(page.data.hasMore, false);
    assert.equal(page.data.busy, false);
    assert.match(page.data.error, /刷新|重试/);
  }
  const retry = page.retry();
  await replyBatch(page, rows.slice(0, 99), null);
  await retry;
  assert.equal(page.data.rows.length, 99);
  assert.equal(page.data.hasMore, false);
});

test("校验整批记录数、总数和页数，不提交截断、超量或状态异常的合同", async () => {
  const rows = contracts(111);
  const page = createPage();
  const show = page.onShow();
  replyList(page, rows);
  await show;
  for (const patch of [
    { records: rows.slice(100, 110) }, // 虽然只需再显示 10 份，第二批仍应返回 11 份。
    { records: rows.slice(99) }, { records: [] }, { pages: 1 }, { total: -1 },
    { records: [...rows.slice(100, 110), { ...contract, status: "已失效" }] }
  ]) {
    const more = page.load(110);
    await replyBatch(page, rows, "甲");
    page.reply({ code: 200, data: { ...ok(rows.slice(100), 111, 100).data, revision: "甲", ...patch } });
    await more;
    assert.equal(page.data.rows.length, 0);
    assert.equal(page.data.busy, false);
    assert.match(page.data.error, /重试/);
  }
});

test("自动重读时登录过期、权限撤销、换号或断网均停止并清空合同", async () => {
  const rows = contracts(101);
  for (const cause of [401, 403, "换号", "断网"]) {
    const page = createPage();
    await loadThrough(page, rows);
    const start = page.calls.length;
    const more = page.onReachBottom();
    for (const revision of ["甲", "乙", "乙"]) await replyBatch(page, rows, revision);
    if (cause === "换号") {
      page.storage.token = "模拟乙";
      replyList(page, rows, { revision: "乙" });
    } else if (cause === "断网") {
      page.calls.at(-1).fail();
    } else {
      page.reply({ code: cause, msg: "内部错误" });
    }
    await more;
    page.flush();
    assert.equal(page.calls.length - start, 4);
    assert.equal(page.data.rows.length, 0);
    assert.equal(page.data.busy, false);
    assert.equal(page.data.needsLogin, cause === 401);
    assert.equal(page.links.length, cause === 401 ? 1 : 0);
    assert.doesNotMatch(page.data.error, /内部错误/);
    if (cause === 403) assert.match(page.data.error, /权限/);
    if (cause === "换号") assert.match(page.data.error, /账号/);
    if (cause === "断网") assert.match(page.data.error, /网络/);
  }
});

test("下拉刷新、隐藏和退出打断自动重读，迟到结果不能回填或继续请求", async () => {
  const rows = contracts(101);
  for (const interrupt of ["onPullDownRefresh", "onHide", "onUnload"]) {
    const page = createPage();
    await loadThrough(page, rows);
    const more = page.onReachBottom();
    await replyBatch(page, rows, "甲");
    await replyBatch(page, rows, "乙");
    const index = page.calls.length - 1;
    const refresh = page[interrupt]();
    if (interrupt === "onPullDownRefresh") {
      assert.deepEqual({ ...page.calls.at(-1).data }, { pageNum: 1, pageSize: 10 });
      replyList(page, [contract]);
      await refresh;
      assert.equal(page.stopped, 1);
    }
    const count = page.calls.length;
    replyList(page, rows, { index, revision: "乙" });
    await more;
    assert.equal(page.calls.length, count);
    assert.deepEqual(Array.from(page.data.rows, row => row.elderName),
      interrupt === "onPullDownRefresh" ? [contract.elderName] : []);
    assert.equal(page.data.error, "");
  }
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
