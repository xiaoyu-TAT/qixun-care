"use strict";

// 到访、护理服务按照机构所在的东八区处理，不依赖手机所在时区。
const localTime = (ms = Date.now()) => new Date(ms + 8 * 3600000).toISOString();
const dayStart = day => Date.parse(day.replace(/\./g, "-") + "T00:00:00+08:00");
const today = () => localTime().slice(0, 10).replace(/-/g, ".");
const clock = ms => localTime(ms).slice(11, 16);

exports.dayStart = dayStart;
exports.today = today;
exports.clock = clock;
