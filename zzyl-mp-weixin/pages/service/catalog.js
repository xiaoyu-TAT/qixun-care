"use strict";
const common_vendor = require("../../common/vendor.js");
const { getServiceList } = require("../api/service.js");

// 服务目录与搜索共用同一套分页，输入新关键词后忽略旧请求。
function useCatalog() {
  const state = common_vendor.reactive({
    items: [],
    status: "noMore",
    failed: false,
    loaded: false
  });
  let name = "";
  let pageNum = 0;
  let revision = 0;

  const load = async () => {
    if (state.status !== "more") return;
    const current = revision;
    state.status = "loading";
    try {
      const result = await getServiceList({ name, pageNum: pageNum + 1, pageSize: 10 });
      if (current !== revision) return;
      if (result.code !== 200 || !Array.isArray(result.rows)) {
        state.failed = true;
        return;
      }
      pageNum++;
      state.items = state.items.concat(result.rows);
      state.status = state.items.length < result.total && result.rows.length ? "more" : "noMore";
      state.loaded = true;
    } catch {
      if (current === revision) state.failed = true;
    }
  };

  const reset = (keyword) => {
    revision++;
    name = keyword;
    pageNum = 0;
    state.items = [];
    state.status = "noMore";
    state.failed = false;
    state.loaded = false;
  };

  const search = (keyword = "") => {
    reset(keyword);
    state.status = "more";
    return load();
  };

  const retry = () => {
    if (!state.failed) return;
    state.failed = false;
    state.status = "more";
    return load();
  };

  common_vendor.onReachBottom(load);
  return { state, search, loadMore: load, clear: () => reset(""), retry };
}

exports.useCatalog = useCatalog;
