"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { readFileSync } = require("node:fs");
const { join } = require("node:path");
const { runInNewContext } = require("node:vm");

const root = join(__dirname, "../../zzyl-mp-weixin");
const code = file => readFileSync(join(root, file + ".js"), "utf8");
const ok = data => ({ code: 200, data });
const row = { projectName: "合成护理", executedAt: "2027-01-12T10:15:00", scheduledAt: "2027-01-12T10:00:00", status: 1 };
const pageOne = ok({ records: [row], hasMore: true });
const pageTwo = ok({ records: [{ ...row, status: 2 }], hasMore: false });
const week = ok({
  days: Array.from({ length: 7 }, (_, i) => ({
    day: "2027-01-" + String(6 + i).padStart(2, "0"), active: i > 1,
    heartRate: i === 6 ? 0 : null, oxygen: 95, temperature: null, completed: 1, abnormal: 0
  })),
  hasEarlier: true, completed: 5, abnormal: 0
});

function open(request, link = "51") {
  const calls = [];
  const api = {};
  runInNewContext(code("pages/api/care"), {
    exports: api,
    require: () => ({ request(options) { calls.push(options); return request(options); } })
  });
  let page;
  runInNewContext(code("subPages/care/index"), {
    require: () => api,
    wx: { stopPullDownRefresh() {} },
    Page(options) {
      page = { ...options, calls, setData(patch) { Object.assign(this.data, patch); } };
    }
  });
  page.onLoad({ link });
  return page;
}

test("无手表也有护理入口，跳转只传绑定编号", () => {
  const app = require(join(root, "app.json"));
  assert.ok(app.subPackages[0].pages.includes("care/index"));
  let target;
  const vendor = {
    index: { navigateTo({ url }) { target = url; } }, useStore: () => ({}),
    ref: value => ({ value }), t: v => v, o: fn => fn, f: (items, fn) => items.map(fn),
    e: (...args) => Object.assign({}, ...args), onReachBottom() {}, _export_sfc: value => value
  };
  runInNewContext(code("pages/family/components/List"), {
    require: () => vendor,
    wx: {
      createComponent(component) {
        const render = component.setup({ itemData: [{ mid: 51, name: "合成长者", elderId: 72 }] }, {});
        render({}).b[0].care();
      }
    }
  });
  assert.equal(target, "/subPages/care/index?link=51");
});

test("仅按绑定加载，重复触底只请求下一页一次，空结果不沿用上次反馈", async () => {
  const page = open(async ({ params }) => params.day ? ok({ records: [], hasMore: false }) :
    params.pageNum === 1 ? pageOne : pageTwo);
  await page.onShow();
  assert.equal(page.calls[0].url, "/care/51/feedback");
  assert.deepEqual({ ...page.calls[0].params }, { pageNum: 1 });
  assert.equal(page.data.rows[0].executed, "2027-01-12 10:15");
  await Promise.all([page.onReachBottom(), page.onReachBottom()]);
  assert.equal(page.data.rows[1].abnormal, true);
  await page.onReachBottom();
  assert.equal(page.calls.length, 2);
  await page.pickDay({ detail: { value: "2027-01-10" } });
  assert.deepEqual({ ...page.calls[2].params }, { day: "2027-01-10", pageNum: 1 });
  assert.equal(page.data.rows.length, 0);
});

test("周报区分零值、缺失和入住前，前一周按七天回看，按日查看反馈", async () => {
  const page = open(async ({ url }) => url.endsWith("week") ? week : pageOne);
  await page.onShow();
  await page.showWeek();
  assert.equal(page.calls[1].url, "/care/51/week");
  assert.equal(page.data.report.days[0].active, false);
  assert.equal(page.data.report.days[6].heart, "0");
  assert.equal(page.data.report.days[6].temp, "—");
  await page.previousWeek();
  assert.equal(page.calls[2].params.end, "2027-01-05");
  await page.showDay({ currentTarget: { dataset: { day: "2027-01-12" } } });
  assert.equal(page.data.tab, "feedback");
  assert.equal(page.calls[3].params.day, "2027-01-12");
});

test("跳转、隐藏及解绑后延迟响应不能恢复旧记录", async () => {
  const pending = [];
  const page = open(() => new Promise(resolve => pending.push(resolve)));
  const first = page.onShow();
  const second = page.showWeek();
  pending[1](week);
  pending[0](pageOne);
  await Promise.all([first, second]);
  assert.equal(page.data.rows.length, 0);
  assert.ok(page.data.report);
  const late = page.onPullDownRefresh();
  page.onHide();
  pending[2](week);
  await late;
  assert.equal(page.data.report, null);
  const denied = page.onShow();
  pending[3]({ code: 403, msg: "错误详情" });
  await denied;
  assert.match(page.data.error, /绑定/);
  assert.equal(page.data.report, null);
});

test("登录过期交给请求层处理，网络失败可重试，无效绑定不请求", async () => {
  const invalid = open(() => { throw Error("无效的请求"); }, "../");
  await invalid.onShow();
  assert.equal(invalid.calls.length, 0);
  assert.match(invalid.data.error, /家人列表/);
  let next = () => Promise.reject(Error("内部详情"));
  const page = open(() => next());
  await page.onShow();
  assert.match(page.data.error, /重试/);
  next = () => pageOne;
  await page.retry();
  assert.equal(page.data.rows.length, 1);
  next = () => ({ code: 401 });
  await page.onReachBottom();
  assert.equal(page.data.rows.length, 0);
  assert.match(page.data.error, /登录/);
});
