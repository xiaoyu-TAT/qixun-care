"use strict";
const booking = require("./booking.js");

// 按年、月、日依次计算可选范围。先裁剪日期，再生成滚轮下标，避免月底切换后显示和提交不一致。
function build(minimum, requested) {
  const values = [];
  const columns = [];
  const indexes = [];
  let atMinimum = true;
  const add = (first, last) => {
    const i = values.length;
    const start = atMinimum ? minimum[i] : first;
    const value = Math.min(last, Math.max(start, requested[i]));
    values.push(value);
    columns.push(Array.from({ length: last - start + 1 }, (_, index) => start + index));
    indexes.push(value - start);
    atMinimum = atMinimum && value === minimum[i];
  };
  const timed = minimum.length === 5;
  add(minimum[0], minimum[0] + (timed ? 1 : 10));
  add(1, 12);
  add(1, new Date(Date.UTC(values[0], values[1], 0)).getUTCDate());
  if (timed) {
    add(0, 23);
    add(0, 59);
  }
  return { minimum, values, columns, indexes };
}

function initial(text) {
  const today = booking.today();
  const minimum = today.split(".").map(Number);
  const saved = booking.dayStart(text);
  return build(minimum, saved >= booking.dayStart(today) ? text.split(".").map(Number) : minimum);
}

function initialService(text) {
  // 保留原有的半小时预留时间，先按分钟进位，再按机构时区生成五列。
  const first = (Math.floor(Date.now() / 60000) + 30) * 60000;
  const parts = ms => (booking.day(ms) + " " + booking.clock(ms)).split(/[. :]/).map(Number);
  const saved = booking.serviceStart(text);
  const minimum = parts(first);
  return build(minimum, saved >= first ? parts(saved) : minimum);
}

function change(state, indexes) {
  const requested = state.columns.map((column, i) => column[indexes[i]] === undefined ? state.values[i] : column[indexes[i]]);
  return build(state.minimum, requested);
}

exports.initial = initial;
exports.initialService = initialService;
exports.change = change;
