# 栖巡家属端

家属可以在首页浏览房型，微信登录后可查询当天取消参观预约的次数。本分支可直接导入微信开发者工具，保留手机号授权登录和独立接口配置。使用新版微信登录、护理服务目录与手表健康趋势，请查看[完整项目中的家属端](https://github.com/xiaoyu-TAT/qixun-care/tree/main/zzyl-mp-weixin)。

## 快速导入

建议在完整项目目录之外单独克隆，避免两套工程的本机配置相互影响。

```sh
git clone --depth 1 --single-branch --branch feature/mp-weixin https://github.com/xiaoyu-TAT/qixun-care.git zzyl-mp-weixin
```

1. 打开微信开发者工具，选择“导入项目”，选中刚克隆的 `zzyl-mp-weixin` 目录。[app.json](app.json) 就在该目录下。
2. 按工具提示选择小程序 AppID。需要手动创建项目配置时，将 [project.config.example.json](project.config.example.json) 复制为 `project.config.json`，再填写自己的 AppID。
3. 编译后打开首页。房型数据来自单独运行的[会员服务](https://github.com/xiaoyu-TAT/qixun-care/blob/main/zzyl/miniapp.md)，无需微信登录即可查看。

## 接口配置

[utils/config.js](utils/config.js) 中的 `baseUrl` 默认为 `http://127.0.0.1:18080/member`。使用本机开发服务时改为 `http://127.0.0.1:8081/member`。真机调试使用小程序已配置的 HTTPS 合法域名，保留 `/member` 后缀。

真实登录时，项目 AppID 需与服务端一致。AppSecret 只保存在服务端。`project.config.json` 和 `project.private.config.json` 仅供本机使用，已由 [.gitignore](.gitignore) 排除。

## 功能入口

| 页面 | 验证方式 |
| --- | --- |
| [首页](pages/index/index.js) | 查看已启用的房型。若列表为空，先确认服务地址和房型状态。 |
| [微信登录](pages/login/index.js) | 在“我的”完成微信登录与手机号授权，确认显示昵称。 |
| [参观预约](subPages/appointment/index.js) | 登录后查询当前会员当天的取消次数。 |

## 维护说明

此分支只维护微信小程序，直接编辑 JavaScript、WXML、WXSS 和 JSON 文件。同步到[完整项目](https://github.com/xiaoyu-TAT/qixun-care/tree/dev/zzyl-mp-weixin)时，只将对应改动应用到 `zzyl-mp-weixin/`，保留完整项目的本机配置方式。请勿将此分支整支合并到 `dev` 或 `main`，以免移除其他模块。
