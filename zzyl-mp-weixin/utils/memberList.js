"use strict";
const common_vendor = require("../common/vendor.js");

// 预约、订单及账单使用会员接口的 data.rows / data.total 分页。
function useMemberList(fetch) {
  const state = common_vendor.reactive({ rows: [], more: "noMore", loaded: false, failed: false });
  let filters = {};
  let revision = 0;
  let page = 0;
  const load = async () => {
    if (state.more !== "more" || state.failed) return;
    const current = revision;
    state.more = "loading";
    try {
      const result = await fetch({ ...filters, pageNum: page + 1, pageSize: 10 });
      if (current !== revision) return;
      if (result.code !== 200 || !result.data || !Array.isArray(result.data.rows)) throw new Error();
      const { rows, total } = result.data;
      page++;
      state.rows = state.rows.concat(rows);
      state.more = state.rows.length < total && rows.length ? "more" : "noMore";
      state.loaded = true;
    } catch {
      if (current === revision) {
        state.failed = true;
        state.more = "more";
      }
    } finally {
      if (current === revision) common_vendor.index.stopPullDownRefresh();
    }
  };
  const refresh = params => {
    revision++;
    if (params) filters = params;
    page = 0;
    state.rows = [];
    state.failed = false;
    state.loaded = false;
    state.more = "more";
    return load();
  };
  const retry = () => {
    if (state.failed) {
      state.failed = false;
      return load();
    }
  };
  common_vendor.onReachBottom(load);
  common_vendor.onPullDownRefresh(() => refresh());
  return { state, refresh, retry, load };
}

exports.useMemberList = useMemberList;
