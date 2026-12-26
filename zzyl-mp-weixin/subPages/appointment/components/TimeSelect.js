"use strict";
const common_vendor = require("../../../common/vendor.js");
const booking = require("../../../utils/booking.js");
const _sfc_main = {
  __name: "TimeSelect",
  props: {
    allTimeAll: { type: Array, default: () => [] },
    selected: { type: String, default: "" },
    loading: Boolean,
    failed: Boolean
  },
  emits: ["getTime", "retry"],
  setup(props, { emit }) {
    const activeIndex = common_vendor.ref(null);
    common_vendor.watch(() => props.allTimeAll, () => { activeIndex.value = null; });
    return () => {
      const halfDay = item => booking.clock(item.time) < "12:00" ? 0 : 1;
      const first = props.allTimeAll.find(slot => slot.count > 0) || props.allTimeAll[0];
      const active = activeIndex.value == null && first ? halfDay(first) : activeIndex.value;
      const slots = props.allTimeAll.filter(slot => halfDay(slot) === active);
      return {
        loading: props.loading,
        failed: props.failed,
        retry: common_vendor.o(() => emit("retry")),
        a: common_vendor.f(["上午", "下午"], (label, index) => ({
          a: label,
          b: index,
          c: active === index ? "active" : "",
          d: common_vendor.o(() => {
            if (active !== index) emit("getTime", "");
            activeIndex.value = index;
          }, index)
        })),
        d: common_vendor.f(slots, item => {
          const label = booking.clock(item.time);
          return {
            a: label, b: item.time,
            c: props.selected === label ? "active" : "",
            d: item.count > 0 ? "" : "disabledActive",
            remaining: item.count > 0 ? "剩 " + item.count : "已约满",
            e: common_vendor.o(() => { if (item.count > 0) emit("getTime", label); }, item.time)
          };
        })
      };
    };
  }
};
const Component = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__scopeId", "data-v-83a8e59d"], ["__file", "subPages/appointment/components/TimeSelect.vue"]]);
wx.createComponent(Component);
