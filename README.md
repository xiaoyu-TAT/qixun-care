# 中州养老

中州养老是一套面向养老机构的管理系统。工作人员在 Web 管理端安排护理、管理床位和办理入住，家属通过微信小程序了解房型。

## 主要功能

- **护理服务**　把助餐等护理项目编排成计划，设置执行时间和频次，按护理等级配置费用。
- **床位与入住**　按楼层查看空床，办理入住时核对床位与费用，签约后跟踪合同状态。
- **健康评估**　上传脱敏的 PDF 体检报告，由百度千帆生成摘要、风险分布和异常解读，供工作人员复核。
- **家属小程序**　无需登录即可浏览房型。微信登录后，家属可查询当天取消参观预约的次数。

## 快速启动

准备 JDK 17、Maven、Node.js（建议 20 或更高版本）、npm 和 Docker Compose。启动 Docker 后，在装有 Bash、curl 和 OpenSSL 的终端中，从仓库根目录运行以下命令。

```sh
cd zzyl
./dev.sh status
./dev.sh start
```

打开[管理端登录页](http://127.0.0.1:5173/login)，确认验证码已显示。访问[房型接口](http://127.0.0.1:8081/member/roomTypes?status=1)，新库应返回 `code` 为 `200` 的响应，`data` 中有两种示例房型。以上步骤无需微信或千帆凭证。

首次启动会生成 `zzyl/.env` 并初始化空数据库。已有数据库请先查看[升级说明](zzyl/README.md#数据库升级)。在 `zzyl/` 执行 `./dev.sh stop` 可停止服务并保留数据。

## 开发文档

| 模块 | 常用入口 |
| --- | --- |
| [Java 后端](zzyl/) | [本地运行与调试](zzyl/README.md) · [权限管理](zzyl/README.md#权限管理) · [千帆配置](zzyl/README.md#配置百度千帆) |
| [Vue 3 管理端](zzyl-vue3/) | [开发代理](zzyl-vue3/README.md#本地开发) · [代码结构](zzyl-vue3/README.md#代码结构) · [打包](zzyl-vue3/README.md#构建) |
| [微信小程序](zzyl-mp-weixin/) | [导入微信开发者工具](zzyl-mp-weixin/README.md#首次导入) · [微信登录联调](zzyl/miniapp.md) |
| 部署与运维 | [容器部署](zzyl/deploy/README.md) · [Jenkins 流水线](zzyl/deploy/README.md#jenkins-流水线) · [ELK 日志排查](zzyl/deploy/logging/README.md) |

若依上游代码的 MIT 许可见[后端许可证](zzyl/LICENSE)和[管理端许可证](zzyl-vue3/LICENSE)。
