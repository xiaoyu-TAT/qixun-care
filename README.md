# 中州养老

基于若依 3.8.9 的前后端分离学习项目。服务管理提供护理项目、护理计划和护理等级，沿用系统的角色权限、操作日志和代码生成器。

| 目录 | 技术栈 | 开发说明 |
| --- | --- | --- |
| [zzyl](zzyl/) | Java、Spring Boot、MyBatis、MySQL、Redis | [后端与本地环境](zzyl/README.md) |
| [zzyl-vue3](zzyl-vue3/) | Vue 3、Vite、Element Plus、Pinia | [前端开发](zzyl-vue3/README.md) |

## 本地启动

准备 JDK 17、Maven、Node.js、npm、OpenSSL 和 Docker Compose，先启动 Docker。克隆项目后，从仓库根目录运行以下命令。

```sh
cd zzyl
./dev.sh start
```

启动后访问 [管理端](http://127.0.0.1:5173/login)。在同一目录运行 `./dev.sh status` 查看状态，运行 `./dev.sh stop` 停止服务并保留数据。

首次启动会生成本地配置 `zzyl/.env`，并在新的 MySQL 数据卷中初始化系统表、Quartz 表和护理业务表。已有数据库请按[护理业务数据库说明](zzyl/README.md#护理业务数据库)执行增量脚本，避免重复导入初始化脚本。此配置仅供本机开发，初始账号沿用若依示例数据。

在“服务管理”里先添加护理项目，例如助餐。再创建护理计划，选择项目并填写执行时间、周期和频次。最后创建护理等级，绑定计划并设置护理费用。

## 许可

若依上游代码的版权和 MIT 许可见[后端许可证](zzyl/LICENSE)及[前端许可证](zzyl-vue3/LICENSE)。
