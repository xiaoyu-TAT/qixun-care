"use strict";
const { getElderList } = require("../pages/api/family.js");
const { validId } = require("./records.js");

// 旧版卡片携带完整对象。只取关联和老人编号，姓名、床位与设备均以当前会员接口为准。
function watchTarget(options) {
  if (options.link != null) return validId(options.link) ? { link: Number(options.link) } : null;
  if (!options.item) return null;
  try {
    const item = JSON.parse(options.item.startsWith("{") ? options.item : decodeURIComponent(options.item));
    if (!validId(item.mid) || !validId(item.elderId)) return null;
    return { link: Number(item.mid), elder: Number(item.elderId) };
  } catch {
    return null;
  }
}

// /user/my 不含设备信息。按当前会员的分页结果定位关联，不以设备号反查家人。
async function findWatch(target, current) {
  if (!target) return null;
  let loaded = 0;
  for (let pageNum = 1; current(); pageNum++) {
    const res = await getElderList({ pageNum, pageSize: 50 });
    // 过期请求或登录跳转不再触发页面提示。null 表示当前没有可用绑定。
    if (!current() || res.code === 401) return;
    if (res.code === 403) return null;
    if (res.code !== 200 || !Array.isArray(res.data)) throw new Error();
    const row = res.data.find(item => item.mid === target.link);
    if (row) {
      if (!row.iotId || !validId(row.elderId) || (target.elder && row.elderId !== target.elder)) return null;
      return row;
    }
    loaded += res.data.length;
    if (!res.data.length || loaded >= res.total || !Number.isSafeInteger(res.total)) return null;
  }
  return null;
}

exports.watchTarget = watchTarget;
exports.findWatch = findWatch;
