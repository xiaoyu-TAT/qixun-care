"use strict";
const common_vendor = require("../../common/vendor.js");
const pages_api_family = require("../../pages/api/family.js");
const { watchTarget, findWatch } = require("../familyWatch.js");
require("../../utils/request.js");
require("../../utils/env.js");
if (!Array) {
  const _component_NavBar = common_vendor.resolveComponent("NavBar");
  const _easycom_qiun_data_charts2 = common_vendor.resolveComponent("qiun-data-charts");
  (_component_NavBar + _easycom_qiun_data_charts2)();
}
const _easycom_qiun_data_charts = () => "../../uni_modules/qiun-data-charts/components/qiun-data-charts/qiun-data-charts.js";
if (!Math) {
  (_easycom_qiun_data_charts + EmptyPage)();
}
const EmptyPage = () => "../../components/EmptyPage/index.js";
const _sfc_main = {
  __name: "index",
  setup(__props) {
    const type = common_vendor.ref("day");
    const metrics = {
      HeartRate: { name: "心率", unit: "次/分钟" },
      BodyTemp: { name: "体温", unit: "℃" },
      xueyang: { name: "血氧", unit: "%" }
    };
    const dayMillis = 86400000;
    const zone = 8 * 3600000;
    const metric = common_vendor.ref(metrics.HeartRate);
    const chartData = common_vendor.ref(null);
    const pending = common_vendor.ref(false);
    const unusualData = common_vendor.ref([]);
    const currentData = common_vendor.ref("--");
    const currentDay = common_vendor.ref(new Date(Date.now() + zone).toISOString().slice(0, 10));
    const selected = common_vendor.ref("--");
    const range = common_vendor.ref("");
    const notice = common_vendor.ref("");
    const params = { functionId: "HeartRate" };
    let requestId = 0;
    let target;
    let token;
    const session = () => common_vendor.index.getStorageSync("token");
    const alertsLoaded = common_vendor.ref(false);
    let next = 0;
    let loading = false;
    const toast = (title) => common_vendor.index.showToast({ title, icon: "none" });
    const unavailable = "请返回家人列表，核对当前家人和手表绑定。";
    const clear = message => {
      chartData.value = null;
      selected.value = currentData.value = "--";
      unusualData.value = [];
      alertsLoaded.value = false;
      next = 0;
      notice.value = message;
    };
    const current = id => {
      if (id !== requestId) return false;
      if (token === session()) return true;
      clear("会员已变更，请返回家人列表重新选择。");
      return false;
    };
    common_vendor.onLoad((options) => {
      if (/^\d{4}-\d{2}-\d{2}$/.test(options.date)) currentDay.value = options.date;
      target = watchTarget(options);
      if (Object.prototype.hasOwnProperty.call(metrics, options.functionId)) params.functionId = options.functionId;
      metric.value = metrics[params.functionId];
    });
    common_vendor.onUnload(() => { requestId++; });
    common_vendor.onShow(() => {
      token = session();
      chartData.value = null;
      return handleType(type.value);
    });
    const opts = common_vendor.ref({
      color: ["#FE6A3D", "#6F8FFF"],
      padding: [15, 10, 10, 0],
      duration: 1e3,
      update: true,
      dataLabel: false,
      legend: {
        show: false
      },
      xAxis: {
        disableGrid: true,
        // uCharts 取整后，24 个小时每三小时标一次，7 天则逐日标注。
        labelCount: 9,
        axisLineColor: "#F4F4F4",
        rotateAngle: 45,
        rotateLabel: true,
        marginTop: 10
      },
      yAxis: {
        gridColor: "#F4F4F4",
        gridType: "solid",
        dashLength: 2,
        showTitle: false,
        splitNumber: 5,
        data: [{
          axisLine: false,
          fontColor: "#878787",
          fontSize: 11
        }]
      },
      extra: {
        area: {
          type: "curve",
          addLine: true,
          width: 2,
          gradient: true,
          activeType: "hollow"
        },
        tooltip: {
          showBox: false
        }
      }
    });
    const dayLabel = (date) => date.slice(5, 7) + "月" + date.slice(8, 10) + "日";
    const selectPoint = (index) => {
      const chart = chartData.value;
      if (!chart || !Number.isInteger(index) || index < 0 || index >= chart.categories.length) return;
      const value = chart.series[0].data[index];
      currentData.value = value == null ? "--" : value;
      selected.value = chart.categories[index];
    };
    const handleClick = (e) => {
      if (!pending.value && e.currentIndex) selectPoint(e.currentIndex.index);
    };
    const handleChangeDay = (e) => {
      currentDay.value = e.detail.value;
      handleType(type.value);
    };
    const handleType = async (val) => {
      const id = ++requestId;
      type.value = val;
      next = 0;
      alertsLoaded.value = false;
      loading = false;
      unusualData.value = [];
      // 组件异步测量画布，切换时保留布局，避免销毁仍有测量回调的旧节点。
      pending.value = true;
      selected.value = currentData.value = "--";
      notice.value = "正在加载…";
      const daily = val === "day";
      // 统计日按机构所在的上海时区划分，家属手机在其他时区也使用同一时间范围。
      const last = Date.parse(currentDay.value + "T00:00:00Z");
      const first = last - (daily ? 0 : 6) * dayMillis;
      params.startTime = first - zone;
      params.endTime = last + dayMillis - zone - 1;
      const categories = Array.from({ length: daily ? 24 : 7 }, (_, i) =>
        daily ? String(i).padStart(2, "0") + ":00" : dayLabel(new Date(first + i * dayMillis).toISOString())
      );
      range.value = daily ? dayLabel(currentDay.value) : categories[0] + "至" + categories[6];
      const query = daily ? pages_api_family.elderBloodPresh : pages_api_family.elderBloodPreshPing;
      try {
        const person = await findWatch(target, () => current(id));
        if (!current(id)) return;
        if (person === undefined) return clear("请先登录后查看健康数据。");
        if (!person) return clear(unavailable);
        params.iotId = person.iotId;
        const res = await query({ ...params });
        if (!current(id)) return;
        if (res.code !== 200) {
          return clear(res.code === 403 ? unavailable : "健康数据加载失败，请重新选择日期。");
        }
        const values = categories.map(() => null);
        for (const item of res.data || []) {
          if (item.slot >= 0 && item.slot < values.length && item.dataValue != null) values[item.slot] = item.dataValue;
        }
        let latest = values.length - 1;
        while (latest >= 0 && values[latest] == null) latest--;
        if (latest >= 0) {
          chartData.value = { categories, series: [{ name: metric.value.name, data: values }] };
          selectPoint(latest);
        } else {
          chartData.value = null;
        }
        notice.value = latest < 0 ? "暂无上报数据，可切换日期查看。" : "";
        next = 1;
        nextPage();
      } catch {
        if (current(id)) clear("健康数据加载失败，请检查网络后重试。");
      } finally {
        if (id === requestId) pending.value = false;
      }
    };
    const nextPage = async () => {
      if (loading || !next || !current(requestId)) return;
      const id = requestId;
      loading = true;
      try {
        if (next > 1) {
          const person = await findWatch(target, () => current(id));
          if (!current(id)) return;
          if (!person || person.iotId !== params.iotId) return clear(unavailable);
        }
        const res = await pages_api_family.getUnusualDataApi({ ...params, pageNum: next, pageSize: 10 });
        if (!current(id)) return;
        if (res.code !== 200) {
          if (res.code === 401 || res.code === 403) return clear(unavailable);
          toast("异常记录加载失败，请重新选择日期。");
          return;
        }
        const rows = res.data.records;
        alertsLoaded.value = true;
        unusualData.value = unusualData.value.concat(rows);
        next = rows.length && unusualData.value.length < res.data.total ? next + 1 : 0;
      } catch {
        if (current(id)) toast("异常记录加载失败，请检查网络后重试。");
      } finally {
        if (id === requestId) loading = false;
      }
    };
    return (_ctx, _cache) => {
      return common_vendor.e({
        a: common_vendor.p({
          title: metric.value.name,
          isShowBack: true,
          src: "../../static/back@2x.png"
        }),
        b: common_vendor.n(type.value === "day" ? "active" : ""),
        c: common_vendor.o(($event) => handleType("day")),
        d: common_vendor.n(type.value === "week" ? "active" : ""),
        e: common_vendor.o(($event) => handleType("week")),
        f: common_vendor.t(dayLabel(currentDay.value)),
        g: currentDay.value,
        h: common_vendor.o(handleChangeDay),
        i: common_vendor.t(selected.value),
        j: common_vendor.t(range.value),
        k: common_vendor.t(currentData.value),
        unit: common_vendor.t(metric.value.unit),
        pending: pending.value,
        summary: common_vendor.t(notice.value || (type.value === "day" ? "按小时" : "按天") + "显示平均值，缺测时段留空。"),
        l: common_vendor.o(handleClick),
        m: chartData.value && common_vendor.p({
          type: "area",
          opts: opts.value,
          chartData: chartData.value,
          ontap: true
        }),
        n: unusualData.value.length
      }, unusualData.value.length ? {
        o: common_vendor.f(unusualData.value, (item, index, i0) => {
          return {
            a: common_vendor.t(item.dataValue),
            b: common_vendor.t(item.alertReason),
            c: common_vendor.t((item.createTime || "").replace("T", " ")),
            d: index
          };
        })
      } : {
        p: alertsLoaded.value && common_vendor.p({
          emptyInfo: "暂无异常数据哦~"
        })
      }, {
        q: common_vendor.o(nextPage)
      });
    };
  }
};
const MiniProgramPage = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__scopeId", "data-v-ee2bfac7"], ["__file", "subPages/wuDataDetail/index.vue"]]);
wx.createPage(MiniProgramPage);
