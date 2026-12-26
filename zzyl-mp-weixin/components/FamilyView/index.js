"use strict";
const common_vendor = require("../../common/vendor.js");
if (!Array) {
  const _easycom_uni_popup2 = common_vendor.resolveComponent("uni-popup");
  _easycom_uni_popup2();
}
const _easycom_uni_popup = () => "../../uni_modules/uni-popup/components/uni-popup/uni-popup.js";
if (!Math) {
  _easycom_uni_popup();
}
const _sfc_main = {
  __name: "index",
  props: {
    allElderData: {
      type: Array,
      default: () => []
    },
    // 表单基本信息
    formData: {
      type: Object,
      default: () => ({})
    },
    serviceVal: {
      type: String,
      default: ""
    }
  },
  emits: ["bindFamily"],
  setup(__props, { expose, emit }) {
    const props = __props;
    const popup = common_vendor.ref(null);
    const value = common_vendor.ref([0]);
    const visible = true;
    const indicatorStyle = `height: 50px`;
    const reset = () => {
      const index = props.allElderData.findIndex(item => item.elderId === props.formData.elderId);
      value.value = [Math.max(index, 0)];
    };
    common_vendor.watch(props, reset);
    const bindChange = e => { value.value = e.detail.value; };
    const onSubmit = index => {
      const current = props.allElderData[index];
      if (!current) return;
      value.value = [index];
      emit("bindFamily", current);
      popup.value.close();
    };
    const handleClose = () => {
      reset();
      popup.value.close();
    };
    expose({
      popup
    });
    return (_ctx, _cache) => {
      return common_vendor.e({
        a: common_vendor.o(handleClose),
        b: visible
      }, {
        c: common_vendor.f(__props.allElderData, (item, index, i0) => {
          return {
            a: common_vendor.t(item.elderName),
            b: index,
            c: common_vendor.o(($event) => onSubmit(index), index)
          };
        }),
        d: indicatorStyle,
        e: value.value,
        f: common_vendor.o(bindChange)
      }, {
        g: _ctx.type === "left" || _ctx.type === "right" ? 1 : "",
        h: common_vendor.sr(popup, "4d29ac5a-0", {
          "k": "popup"
        }),
        i: common_vendor.o(_ctx.change)
      });
    };
  }
};
const Component = /* @__PURE__ */ common_vendor._export_sfc(_sfc_main, [["__file", "components/FamilyView/index.vue"]]);
wx.createComponent(Component);
