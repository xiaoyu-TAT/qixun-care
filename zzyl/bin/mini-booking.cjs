"use strict";
const { readFileSync } = require("node:fs");
const { join, dirname, normalize } = require("node:path");
const { runInNewContext } = require("node:vm");

// 执行仓库内实际页面、组件、工具及 API，单独替代微信运行时与网络。
function open(path, request, user = {}, Clock = Date) {
  const state = {
    refs: {}, requests: [], messages: [], events: [], storage: { token: "模拟会话" },
    store: { state: { user }, commit(key, val) {
      user[key] = val;
      if (key === "user/setGoodsData") user.goodsData = val;
    } }
  };
  const wx = {
    createPage(page) { state.definition = page; },
    createComponent(component) { state.definition = component; },
    getSystemInfo({ success }) { success({}); },
    getMenuButtonBoundingClientRect: () => ({ bottom: 80 }),
    getStorageSync: key => state.storage[key] || "",
    setStorageSync(key, val) { state.storage[key] = val; },
    removeStorageSync(key) { delete state.storage[key]; },
    redirectTo({ url }) { state.url = url; },
    navigateTo({ url }) { state.url = url; },
    navigateBack() { state.back = true; },
    showToast({ title }) { state.messages.push(title); },
    showModal({ success }) { success({ confirm: true }); },
    stopPullDownRefresh() {}
  };
  const vendor = {
    index: wx, _export_sfc: page => page,
    ref: value => ({ value }), reactive: value => value, unref: value => value,
    computed: getter => ({ get value() { return getter(); } }),
    p: value => value, t: value => value, n: value => value, o: fn => fn,
    e: (...args) => Object.assign({}, ...args), f: (items, fn) => (items || []).map(fn),
    sr(ref, id, { k }) { state.refs[k] = ref; },
    onMounted(fn) { state.mount = fn; }, onLoad(fn) { state.load = fn; },
    onUnload(fn) { state.unload = fn; },
    onShow(fn) { state.show = fn; }, onReachBottom(fn) { state.reach = fn; },
    onPullDownRefresh(fn) { state.refresh = fn; },
    nextTick$1(fn) { fn(); },
    watch(getter, cb) { state.change = () => cb(typeof getter === "function" ? getter() : getter); },
    useStore: () => state.store
  };
  function load(file) {
    const exports = {};
    const code = readFileSync(join(__dirname, "../../zzyl-mp-weixin", file), "utf8");
    runInNewContext(code, {
      exports, wx, Date: Clock, setTimeout, clearTimeout, getCurrentPages: () => [{ route: path }],
      require(name) {
        if (name.endsWith("/vendor.js")) return vendor;
        if (name.endsWith("/env.js")) return {};
        if (name.endsWith("/request.js")) return {
          request(options) { state.requests.push(options); return request(options); }
        };
        return load(normalize(join(dirname(file), name)));
      }
    });
    return exports;
  }
  load(path + ".js");
  state.setup = (props = {}) => {
    const render = state.definition.setup(props, {
      emit(...args) { state.events.push(args); },
      expose(items) { state.exposed = items; }
    });
    state.render = () => render({});
    state.render();
    return state;
  };
  return state;
}

module.exports = { open, tick: () => new Promise(resolve => setImmediate(resolve)) };
