# 中州养老

基于若依 3.8.9 的前后端分离学习项目。当前版本包含用户与角色管理、菜单权限、系统监控、定时任务和代码生成。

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

首次启动会生成本地配置 `zzyl/.env`，并在新的 MySQL 数据卷中初始化系统表和 Quartz 表。请保留本地配置，避免在已有数据的库上重新运行初始化脚本。此配置仅供本机开发，初始账号沿用若依示例数据。

## 许可

若依上游代码的版权和 MIT 许可见[后端许可证](zzyl/LICENSE)及[前端许可证](zzyl-vue3/LICENSE)。
