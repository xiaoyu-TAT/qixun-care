# 中州养老管理端

本项目使用课程配套的 RuoYi-Vue3 3.8.9，保留上游 [MIT 许可证](LICENSE)。技术栈为 Vue 3、Vite、Pinia 和 Element Plus。

## 课程 4.2 前端代码结构

在 IDEA 或 VS Code 里打开本目录 `zzyl-vue3/`，即可对照课程截图中的 `ZZYL-VUE3`。后端在同级目录 [zzyl](../zzyl/)。本项目使用 npm 和 `package-lock.json` 管理依赖。

| 任务 | 从哪里开始 |
| --- | --- |
| 修改业务页面 | [src/views](src/views/) 存放页面，公共组件放在 [src/components](src/components/)。 |
| 调用后端接口 | [src/api](src/api/) 按模块封装请求，[src/utils/request.js](src/utils/request.js) 统一处理接口前缀、登录状态与响应。 |
| 配置开发代理 | [vite.config.js](vite.config.js) 配置本地端口和转发目标，`.env.development` 设置开发环境接口前缀。 |
| 查看页面如何加载 | [main.js](src/main.js) 初始化应用，[App.vue](src/App.vue) 是根组件，[src/layout](src/layout/) 负责页面布局。 |
| 排查菜单和权限 | [src/router](src/router/) 定义路由，[permission.js](src/permission.js) 检查登录状态，[src/store](src/store/) 管理用户和动态路由，[src/directive](src/directive/) 提供按钮权限等指令。 |
| 修改外观和全局配置 | [src/assets](src/assets/) 放样式、图标和图片，[settings.js](src/settings.js) 设置主题与布局，[public](public/) 放直接提供给浏览器的文件。 |

以岗位查询为例，[岗位页面](src/views/system/post/index.vue) 把筛选条件和页码传给 [listPost](src/api/system/post.js)。浏览器请求 `/dev-api/system/post/list`，Vite 去掉 `/dev-api` 后转给后端的 [SysPostController.list](../zzyl/zzyl-admin/src/main/java/com/zzyl/web/controller/system/SysPostController.java)。页面用响应中的 `rows` 显示当前页，用 `total` 计算分页。

## 本地开发

在本目录执行 `../zzyl/dev.sh start` 可以一键启动前后端。若已用此方式启动，无需再运行 `npm run dev`。

如果需要单独调试前端，先按[后端说明](../zzyl/README.md)启动后端，再在本目录执行以下命令。仅首次安装或锁文件变化时需要执行 `npm ci`。

```sh
npm ci
npm run dev
```

访问 [本机登录页](http://127.0.0.1:5173/login)。开发服务器仅监听本机，端口被占用时退出。`/dev-api` 请求将移除此前缀并转发至 `http://127.0.0.1:8081`。

如需更换端口或代理目标，可通过环境变量或本目录下的 `.env.development.local` 覆盖默认值。

```dotenv
VITE_PORT=5173
VITE_API_TARGET=http://127.0.0.1:8081
```

## 入住办理

[发起入住申请](src/views/nursing/checkIn/CheckInApply.vue) 和 [入住详情](src/views/nursing/checkIn/CheckInDetail.vue) 复用[四个子组件](src/views/nursing/checkIn/components/)。编辑时，父组件保存四步草稿，子组件通过 Vue 3 的 `defineModel` 回传新值。选择床位时，入住配置组件另发出 `select-bed` 事件，父组件查询房价。最后一步由父组件组装请求，后端再核对床位和费用。详情以只读模式展示同一组字段。

## 入住基本信息模板

在 [系统工具 → 表单构建](http://127.0.0.1:5173/tool/build) 选择“入住基本信息模板”。确认替换画布前请先导出需要保留的设计。五个行容器对应十个老人信息字段，可修改属性并选择“导出vue文件 → 页面”。画布上的图片控件只作预览，导出的页面使用本项目的 ImageUpload 组件，区分一寸照片和证件图片。

模板用于练习布局与生成代码。正式的入住表单还要计算年龄、核对床位和价格、汇总四步数据。请使用模拟资料，勿将填写过的表单或证件图片提交到仓库。

## 构建

登录背景、浏览器图标和侧栏标志支持本机素材。在仓库根目录的 `Picture/08_UI资料/` 放入 `background-login.jpg` 和 `favicon.ico` 后重启 Vite。只有这两个文件会被引用，缺少时分别使用项目自带的图片。`Picture/` 已被 Git 忽略。本机打包会包含实际使用的两张图，发布构建产物前请确认图片的使用范围。

- `npm run build` 和 `npm run build:prod` 生成生产包至 `dist/`，接口前缀为 `/prod-api`。
- `npm run build:stage` 生成测试包，接口前缀为 `/stage-api`。

部署时由 Web 服务器将对应接口前缀转发至后端，并对前端路由回退到 `index.html`。
