"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { readFileSync, statSync } = require("node:fs");
const { dirname, join, resolve } = require("node:path");
const app = require("../../zzyl-mp-weixin/app.json");
const root = join(__dirname, "../../zzyl-mp-weixin");
const pages = [...app.pages];
for (const group of app.subPackages ?? app.subpackages ?? []) {
  for (const page of group.pages) pages.push(join(group.root, page));
}

test("家属端主包和分包注册的页面都有对应文件", () => {
  assert.ok(app.pages.length > 0, "app.json 缺少主包页面");

  // 部分页面沿用公共样式，无需单独的 WXSS 文件。
  for (const page of pages) {
    for (const ext of ["js", "json", "wxml"]) {
      const file = join(root, `${page}.${ext}`);
      assert.ok(statSync(file, { throwIfNoEntry: false })?.isFile(), `缺少页面文件 ${page}.${ext}`);
    }
  }
});

test("全局和页面的自定义组件均按组件注册，且不占用页面路由", () => {
  const routes = new Set(pages.map(page => join(root, page)));
  const checked = new Set();
  function checkComponents(owner) {
    const config = JSON.parse(readFileSync(owner + ".json", "utf8"));
    for (const [tag, path] of Object.entries(config.usingComponents || {})) {
      const file = path.startsWith("/") ? join(root, path) : resolve(dirname(owner), path);
      if (checked.has(file)) continue;
      checked.add(file);
      assert.ok(!routes.has(file), `${tag} 被同时注册成页面和组件`);
      assert.equal(JSON.parse(readFileSync(file + ".json", "utf8")).component, true, `${tag} 未声明组件`);
      const code = readFileSync(file + ".js", "utf8");
      assert.match(code, /\b(?:wx\.createComponent|Component)\s*\(/, `${tag} 缺少组件注册`);
      assert.doesNotMatch(code, /\b(?:wx\.createPage|Page)\s*\(/, `${tag} 错用页面注册`);
      assert.ok(statSync(file + ".wxml").isFile(), `${tag} 缺少模板`);
      checkComponents(file);
    }
  }
  checkComponents(join(root, "app"));
  routes.forEach(checkComponents);
});
