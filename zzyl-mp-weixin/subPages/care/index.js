"use strict";
const api = require("../../pages/api/care.js");

const shanghaiDay = () => new Date(Date.now() + 8 * 3600000).toISOString().slice(0, 10);
const earlierDay = day => new Date(Date.parse(day + "T00:00:00Z") - 86400000).toISOString().slice(0, 10);
const reading = value => value == null ? "—" : String(value);
const time = value => value.slice(0, 16).replace("T", " ");

function feedback(item) {
  return {
    name: item.projectName,
    scheduled: time(item.scheduledAt),
    executed: time(item.executedAt),
    abnormal: item.status === 2
  };
}

function report(data) {
  const days = data.days.map(item => ({
    day: item.day,
    label: item.day.slice(5),
    active: item.active,
    completed: item.completed,
    abnormal: item.abnormal,
    heart: reading(item.heartRate),
    temp: reading(item.temperature),
    oxygen: reading(item.oxygen)
  }));
  return {
    days,
    completed: data.completed,
    abnormal: data.abnormal,
    range: days[0].day + " 至 " + days[6].day,
    hasEarlier: data.hasEarlier
  };
}

const empty = () => ({ rows: [], report: null, page: 0, hasMore: false, busy: false, error: "" });

Page({
  data: { tab: "feedback", day: "", end: "", today: "", ...empty() },

  onLoad(options) {
    this.link = options.link;
    this.sequence = 0;
  },
  onShow() {
    this.setData({ today: shanghaiDay() });
    return this.load();
  },
  onHide() {
    this.sequence++;
    this.setData(empty());
  },
  onUnload() {
    this.sequence++;
  },
  async onPullDownRefresh() {
    try {
      await this.load();
    } finally {
      wx.stopPullDownRefresh();
    }
  },
  onReachBottom() {
    if (this.data.tab === "feedback" && this.data.hasMore && !this.data.busy) return this.load(true);
  },
  retry() {
    if (!this.data.busy) return this.load();
  },
  showWeek() {
    this.setData({ tab: "week", end: "" });
    return this.load();
  },
  previousWeek() {
    const { report, busy } = this.data;
    if (!busy && report && report.hasEarlier) {
      this.setData({ end: earlierDay(report.days[0].day) });
      return this.load();
    }
  },
  showFeedback() {
    this.setData({ tab: "feedback", day: "" });
    return this.load();
  },
  pickDay(event) {
    this.setData({ day: event.detail.value });
    return this.load();
  },
  showDay(event) {
    this.setData({ tab: "feedback", day: event.currentTarget.dataset.day });
    return this.load();
  },

  // 日期或标签切换后只接受最新请求，失去授权和隐藏页面时清空展示数据。
  async load(more = false) {
    const sequence = ++this.sequence;
    if (!/^[1-9][0-9]{0,18}$/.test(this.link)) {
      this.setData({ ...empty(), error: "未找到家人，请返回家人列表重新选择。" });
      return;
    }
    const { tab, day, end, rows, page } = this.data;
    const next = more ? page + 1 : 1;
    this.setData(more ? { busy: true, error: "" } : { ...empty(), busy: true });
    try {
      const res = tab === "week" ? await api.week(this.link, end) : await api.feedback(this.link, next, day);
      if (this.sequence !== sequence) return;
      if (res.code !== 200 || !res.data) {
        const error = res.code === 401 ? "请先登录后再查看。"
          : res.code === 403 ? "请返回家人列表核对绑定和入住状态。"
          : "暂时无法查看，请稍后重试。";
        this.setData({ ...empty(), error });
        return;
      }
      if (tab === "week") {
        this.setData({ report: report(res.data), busy: false });
      } else {
        const items = res.data.records.map((item, i) => ({ key: next + "-" + i, ...feedback(item) }));
        this.setData({ rows: more ? rows.concat(items) : items, page: next, hasMore: res.data.hasMore, busy: false });
      }
    } catch {
      if (this.sequence === sequence) this.setData({ ...empty(), error: "加载失败，请检查网络后重试。" });
    }
  }
});
