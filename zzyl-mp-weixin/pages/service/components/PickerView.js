"use strict";
const common_vendor = require("../../../common/vendor.js");
const utils_index = require("../../../utils/index.js");
const booking = require("../../../utils/booking.js");
const picker = require("../../../utils/bookingPicker.js");
if (!Array) {
  const _easycom_uni_popup2 = common_vendor.resolveComponent("uni-popup");
  _easycom_uni_popup2();
}
const _easycom_uni_popup = () => "../../../uni_modules/uni-popup/components/uni-popup/uni-popup.js";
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
  emits: ["bindPicker", "clearTime", "closePicView"],
  setup(__props, { expose, emit }) {
    const popup = common_vendor.ref(null);
    const visible = common_vendor.ref(true);
    const indicatorStyle = "height: 50px";
    const state = common_vendor.ref(picker.initialService(__props.nowDate));
    const open = type => {
      state.value = picker.initialService(__props.nowDate);
      popup.value.open(type);
    };
    const bindChange = e => {
      state.value = picker.change(state.value, e.detail.value);
    };
    const handleClose = () => {
      popup.value.close();
      emit("closePicView");
    };
    const onSubmit = () => {
      const [year, month, day, h, mins] = state.value.values;
      const hour = utils_index.addZero(h);
      const text = [year, month, day].join(".") + " " + hour + ":" + utils_index.addZero(mins);
      if (booking.serviceStart(text) <= Date.now()) {
        state.value = picker.initialService();
        return utils_index.tostTip("服务时间已过，请重新选择。");
      }
      emit("bindPicker", text, { year, month, day, hour, mins });
      emit("clearTime");
      handleClose();
    };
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
        f: common_vendor.f(state.value.columns[3], (item, index, i0) => {
          return {
            a: common_vendor.t(utils_index.addZero(item)),
            b: index
          };
        }),
        g: common_vendor.f(state.value.columns[4], (item, index, i0) => {
          return {
            a: common_vendor.t(utils_index.addZero(item)),
            b: index
          };
        }),
        h: indicatorStyle,
        i: state.value.indexes,
        j: common_vendor.o(bindChange)
      } : {}, {
        k: common_vendor.o(onSubmit),
        l: _ctx.type === "left" || _ctx.type === "right" ? 1 : "",
        m: common_vendor.sr(popup, "1c0f811c-0", {
          "k": "popup"
        })
      });
    };
  }
};
const Component = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__file", "pages/service/components/PickerView.vue"]]);
wx.createComponent(Component);
