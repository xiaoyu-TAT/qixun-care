"use strict";
const common_vendor = require("../../common/vendor.js");
const pages_api_family = require("../../pages/api/family.js");
const { watchTarget, findWatch } = require("../familyWatch.js");
require("../../utils/request.js");
require("../../utils/env.js");
if (!Array) {
  const _component_NavBar = common_vendor.resolveComponent("NavBar");
  _component_NavBar();
}
const _sfc_main = {
  __name: "index",
  setup(__props) {
    const family = common_vendor.ref(null);
    const readings = common_vendor.ref({});
    const toast = title => common_vendor.index.showToast({ title, icon: "none" });
    const session = () => common_vendor.index.getStorageSync("token");
    let target;
    let serial = 0;
    let token;
    common_vendor.onLoad(options => { target = watchTarget(options); });
    common_vendor.onUnload(() => { serial++; });
    common_vendor.onShow(async () => {
      const request = ++serial;
      token = session();
      const current = () => request === serial && token === session();
      family.value = null;
      readings.value = {};
      try {
        const person = await findWatch(target, current);
        if (!current() || person === undefined) return;
        if (!person) return toast("请返回家人列表，核对当前家人和手表绑定。");
        const res = await pages_api_family.deviceDetail(person.iotId);
        if (!current() || res.code === 401) return;
        if (res.code === 403) return toast("请返回家人列表，核对当前家人和手表绑定。");
        if (res.code !== 200 || !Array.isArray(res.data)) throw new Error();
        const values = {};
        for (const item of res.data) {
          const time = item.eventTime || "";
          values[item.functionId] = {
            value: item.value,
            date: time.slice(0, 10),
            day: time ? time.slice(5, 7) + "月" + time.slice(8, 10) + "日" : "",
            time: time.slice(11, 16)
          };
        }
        family.value = person;
        readings.value = values;
      } catch {
        if (current()) toast("手表数据加载失败，请检查网络后重试。");
      }
    });
    const handleToDetail = functionId => {
      if (!family.value || token !== session()) return;
      const reading = readings.value[functionId];
      const date = reading && reading.date || "";
      common_vendor.index.navigateTo({
        url: `/subPages/wuDataDetail/index?link=${family.value.mid}&date=${date}&functionId=${functionId}`
      });
    };
    return (_ctx, _cache) => {
      const person = family.value || {};
      const heart = readings.value.HeartRate || {};
      const oxygen = readings.value.xueyang || {};
      const temperature = readings.value.BodyTemp || {};
      return common_vendor.e({
        a: common_vendor.p({
          title: "健康数据",
          isShowBack: true,
          src: "../../static/back@2x.png"
        }),
        b: person.image || "/static/head.png",
        c: common_vendor.t(person.name || ""),
        d: common_vendor.t(person.mremark || ""),
        e: common_vendor.t(person.bedNumber ? person.bedNumber + "床" : "--"),
        f: !!heart.date,
        g: common_vendor.t(heart.day),
        h: common_vendor.t(heart.time),
        i: common_vendor.t(heart.value == null ? "--" : heart.value),
        j: common_vendor.o(() => handleToDetail("HeartRate")),
        n: common_vendor.o(() => toast("当前手表未提供血压数据。")),
        o: !!oxygen.date,
        p: common_vendor.t(oxygen.day),
        q: common_vendor.t(oxygen.time),
        oxygen: common_vendor.t(oxygen.value == null ? "--" : oxygen.value),
        r: common_vendor.o(() => handleToDetail("xueyang")),
        s: !!temperature.date,
        t: common_vendor.t(temperature.day),
        v: common_vendor.t(temperature.time),
        temperature: common_vendor.t(temperature.value == null ? "--" : temperature.value),
        w: common_vendor.o(() => handleToDetail("BodyTemp"))
      });
    };
  }
};
const MiniProgramPage = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__scopeId", "data-v-44de5b56"], ["__file", "subPages/healthy/index.vue"]]);
wx.createPage(MiniProgramPage);
