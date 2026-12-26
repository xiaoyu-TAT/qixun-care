"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { statSync } = require("node:fs");
const { join } = require("node:path");
const app = require("../../zzyl-mp-weixin/app.json");

test("家属端主包和分包注册的页面都有对应文件", () => {
  assert.ok(app.pages.length > 0, "app.json 缺少主包页面");
  const pages = [...app.pages];
  for (const group of app.subPackages ?? app.subpackages ?? []) {
    for (const page of group.pages) pages.push(join(group.root, page));
  }

  // 部分页面沿用公共样式，无需单独的 WXSS 文件。
  for (const page of pages) {
    for (const ext of ["js", "json", "wxml"]) {
      const file = join(__dirname, "../../zzyl-mp-weixin", `${page}.${ext}`);
      assert.ok(statSync(file, { throwIfNoEntry: false })?.isFile(), `缺少页面文件 ${page}.${ext}`);
    }
  }
});
