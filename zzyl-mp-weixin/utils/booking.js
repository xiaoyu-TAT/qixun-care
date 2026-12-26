"use strict";

// 到访、护理服务按照机构所在的东八区处理，不依赖手机所在时区。
const offset = 8 * 3600000;
const localTime = (ms = Date.now()) => new Date(ms + offset).toISOString();
const day = ms => localTime(ms).slice(0, 10).replace(/-/g, ".");
const today = () => day(Date.now());
const clock = ms => localTime(ms).slice(11, 16);
const dayStart = text => {
  const match = /^(\d{4})\.(\d{1,2})\.(\d{1,2})$/.exec(text);
  if (!match) return NaN;
  const [year, month, date] = match.slice(1).map(Number);
  const ms = Date.UTC(year, month - 1, date) - offset;
  // 排除被日期对象顺延至下个月的无效日期，避免查询了另一天的余量。
  return day(ms) === match.slice(1).map(n => n.padStart(2, "0")).join(".") ? ms : NaN;
};

const serviceStart = text => {
  const match = /^(\d{4}\.\d{1,2}\.\d{1,2}) (\d{1,2}):(\d{1,2})$/.exec(text);
  if (!match || Number(match[2]) > 23 || Number(match[3]) > 59) return NaN;
  return dayStart(match[1]) + (Number(match[2]) * 60 + Number(match[3])) * 60000;
};

exports.serviceStart = serviceStart;
exports.day = day;
exports.dayStart = dayStart;
exports.today = today;
exports.clock = clock;
