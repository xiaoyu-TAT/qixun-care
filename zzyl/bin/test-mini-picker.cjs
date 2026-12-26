"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { readFileSync } = require("node:fs");
const { dirname, join } = require("node:path");
const source = file => readFileSync(join(__dirname, "../../zzyl-mp-weixin", file), "utf8");
const visit = "subPages/appointment/index";
const service = "pages/service/details";

test("预约与护理下单按组件加载日期弹窗，别名不覆盖原生滚轮，也不误注册成页面", () => {
  const app = JSON.parse(source("app.json"));
  const pages = [...app.pages, ...app.subPackages.flatMap(group => group.pages.map(path => join(group.root, path)))];
  const aliases = new Set();
  for (const page of [visit, service]) {
    const { usingComponents } = JSON.parse(source(page + ".json"));
    const [alias, component] = Object.entries(usingComponents).find(([, path]) => path.endsWith("/PickerView"));
    assert.notEqual(alias, "picker-view");
    aliases.add(alias);
    const path = join(dirname(page), component);
    assert.ok(pages.includes(page));
    assert.ok(!pages.includes(path));
    assert.ok(!source("app.js").includes(path));
    assert.ok(!source("common/vendor.js").includes(path.replace(/^subPages\//, "")));
    assert.ok(source(page + ".js").includes('"' + component + '.js"'));
    const template = source(page + ".wxml");
    assert.ok(template.includes("<" + alias + " ") && template.includes("</" + alias + ">"));
    assert.ok(template.includes('u-r="pickerPopup"') && template.includes("bindbindPicker="));
    assert.equal(JSON.parse(source(path + ".json")).component, true);
    assert.match(source(path + ".js"), /wx\.createComponent\(/);
    assert.match(source(path + ".wxml"), /<picker-view\s/);
  }
  assert.equal(aliases.size, 2);
});
