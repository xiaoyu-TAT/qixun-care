"use strict";
const common_vendor = require("./common/vendor.js");
const utils_index = require("./utils/index.js");
const booking = require("./utils/booking.js");
const picker = require("./utils/bookingPicker.js");
if (!Array) {
  const _easycom_uni_popup2 = common_vendor.resolveComponent("uni-popup");
  _easycom_uni_popup2();
}
const _easycom_uni_popup = () => "./uni_modules/uni-popup/components/uni-popup/uni-popup.js";
if (!Math) {
  _easycom_uni_popup();
}
const _sfc_main = {
  __name: "PickerView",
  props: {
    // 选择的时间
    nowDate: {
      type: String,
      default: ""
    },
    ispicView: {
      type: Boolean,
      default: false
    }
  },
  emits: ["bindPicker", "clearTime"],
  setup(__props, { expose, emit }) {
    const popup = common_vendor.ref(null);
    const visible = common_vendor.ref(true);
    const indicatorStyle = "height: 50px";
    const state = common_vendor.ref(picker.initial(__props.nowDate));
    const open = type => {
      // 每次从已确认的日期恢复，关闭按钮和点击遮罩都不会提交上次的滚动。
      state.value = picker.initial(__props.nowDate);
      popup.value.open(type);
    };
    const bindChange = e => {
      state.value = picker.change(state.value, e.detail.value);
    };
    const onSubmit = () => {
      const [year, month, day] = state.value.values;
      const text = state.value.values.join(".");
      if (booking.dayStart(text) < booking.dayStart(booking.today())) {
        state.value = picker.initial();
        return utils_index.tostTip("日期已过，请重新选择。");
      }
      emit("bindPicker", text, { year, month, day });
      emit("clearTime");
      popup.value.close();
    };
    const handleClose = () => popup.value.close();
    expose({ popup, visible, open });
    return (_ctx, _cache) => {
      return common_vendor.e({
        a: common_vendor.o(handleClose),
        b: visible.value
      }, visible.value ? {
        c: common_vendor.f(state.value.columns[0], (item, index, i0) => {
          return {
            a: common_vendor.t(item),
            b: index
          };
        }),
        d: common_vendor.f(state.value.columns[1], (item, index, i0) => {
          return {
            a: common_vendor.t(item),
            b: index
          };
        }),
        e: common_vendor.f(state.value.columns[2], (item, index, i0) => {
          return {
            a: common_vendor.t(item),
            b: index
          };
        }),
        f: indicatorStyle,
        g: state.value.indexes,
        h: common_vendor.o(bindChange)
      } : {}, {
        i: common_vendor.o(onSubmit),
        j: _ctx.type === "left" || _ctx.type === "right" ? 1 : "",
        k: common_vendor.sr(popup, "43919e4c-0", {
          "k": "popup"
        })
      });
    };
  }
};
const Component = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__file", "subPages/appointment/components/PickerView.vue"]]);
exports.Component = Component;
