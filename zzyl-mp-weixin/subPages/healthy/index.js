"use strict";
const common_vendor = require("../../common/vendor.js");
const pages_api_family = require("../../pages/api/family.js");
require("../../utils/request.js");
require("../../utils/env.js");
if (!Array) {
  const _component_NavBar = common_vendor.resolveComponent("NavBar");
  _component_NavBar();
}
const _sfc_main = {
  __name: "index",
  setup(__props) {
    const bedNumber = common_vendor.ref("");
    const elderImg = common_vendor.ref("");
    const elderName = common_vendor.ref("");
    const remark = common_vendor.ref("");
    const readings = common_vendor.ref({});
    const iotId = common_vendor.ref("");
    const toast = (title) => common_vendor.index.showToast({ title, icon: "none" });
    common_vendor.onLoad((options) => {
      if (!options.item) return;
      const obj = JSON.parse(decodeURIComponent(options.item));
      iotId.value = obj.iotId;
      elderImg.value = obj.image || "/static/head.png";
      elderName.value = obj.name;
      remark.value = obj.mremark;
      bedNumber.value = obj.bedNumber || "";
    });
    common_vendor.onShow(async () => {
      readings.value = {};
      if (!iotId.value) return toast("请返回家人列表，确认已绑定手表。");
      try {
        const res = await pages_api_family.deviceDetail(iotId.value);
        if (res.code !== 200) {
          if (res.code !== 401) toast(res.msg || "手表数据加载失败，请稍后重试。");
          return;
        }
        for (const item of res.data || []) {
          const time = item.eventTime || "";
          readings.value[item.functionId] = {
            value: item.value,
            date: time.slice(0, 10),
            day: time.slice(5, 7) + "月" + time.slice(8, 10) + "日",
            time: time.slice(11, 16)
          };
        }
      } catch {
        toast("手表数据加载失败，请检查网络后重试。");
      }
    });
    const handleToDetail = (functionId) => {
      if (!iotId.value) return;
      const reading = readings.value[functionId];
      const date = reading && reading.date || "";
      common_vendor.index.navigateTo({
        url: `/subPages/wuDataDetail/index?date=${date}&iotId=${encodeURIComponent(iotId.value)}&functionId=${functionId}`
      });
    };
    return (_ctx, _cache) => {
      const heart = readings.value.HeartRate || {};
      const oxygen = readings.value.xueyang || {};
      const temperature = readings.value.BodyTemp || {};
      return common_vendor.e({
        a: common_vendor.p({
          title: "健康数据",
          isShowBack: true,
          src: "../../static/back@2x.png"
        }),
        b: elderImg.value,
        c: common_vendor.t(elderName.value),
        d: common_vendor.t(remark.value),
        e: common_vendor.t(bedNumber.value !== "" ? bedNumber.value + "床" : "--"),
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
