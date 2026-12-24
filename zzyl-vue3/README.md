# 栖巡照护管理平台

管理端基于 RuoYi-Vue3 3.8.9，使用 Vue 3、Vite、Pinia 和 Element Plus，保留上游 [MIT 许可证](LICENSE)。工作人员可以在这里配置护理服务、管理床位、办理入住和查看评估报告。

## 本地开发

第一次运行完整项目，请按[快速启动](../README.md#快速启动)启动前后端。脚本会启动 Vite，无需再执行 `npm run dev`。

单独调试管理端时，先在 [IDEA 中启动后端](../zzyl/README.md#在-idea-中调试)，再到 `zzyl-vue3/` 运行以下命令。只有首次安装或 `package-lock.json` 变化后才需执行 `npm ci`。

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

请勿把后端密钥写入 `VITE_*` 变量，这些值会暴露给浏览器。若登录页没有验证码，先确认后端已启动，再检查[代理请求](http://127.0.0.1:5173/dev-api/captchaImage)的 `code` 是否为 `200`。

## 代码结构

| 任务 | 从哪里开始 |
| --- | --- |
| 修改业务页面 | [src/views](src/views/) 存放页面，公共组件放在 [src/components](src/components/)。 |
| 调用后端接口 | [src/api](src/api/) 按模块封装请求，[src/utils/request.js](src/utils/request.js) 统一处理接口前缀、登录状态与响应。 |
| 配置开发代理 | [vite.config.js](vite.config.js) 配置本地端口和转发目标，`.env.development` 设置开发环境接口前缀。 |
| 查看页面如何加载 | [main.js](src/main.js) 初始化应用，[App.vue](src/App.vue) 是根组件，[src/layout](src/layout/) 负责页面布局。 |
| 排查菜单和权限 | [src/router](src/router/) 定义路由，[permission.js](src/permission.js) 检查登录状态，[src/store](src/store/) 管理用户和动态路由，[src/directive](src/directive/) 提供按钮权限等指令。 |
| 修改外观和全局配置 | [src/assets](src/assets/) 放样式、图标和图片，[settings.js](src/settings.js) 设置主题与布局，[public](public/) 放直接提供给浏览器的文件。 |

以护理项目查询为例，[护理项目页面](src/views/nursing/project/index.vue)通过 [useNursingCrud](src/views/nursing/useNursingCrud.js) 把筛选条件和页码交给 [listProject](src/api/nursing/project.js)。Vite 将 `/dev-api/nursing/project/list` 转发到后端的 `/nursing/project/list`。页面用 `rows` 显示本页记录，用 `total` 计算总页数。后端权限与查询逻辑见[请求处理流程](../zzyl/README.md#护理项目查询与代码生成)。

## 入住办理

[发起入住申请](src/views/nursing/checkIn/CheckInApply.vue) 和 [入住详情](src/views/nursing/checkIn/CheckInDetail.vue) 复用[四个子组件](src/views/nursing/checkIn/components/)。编辑时，父组件保存四步草稿，子组件通过 Vue 3 的 `defineModel` 回传新值。选择床位时，入住配置组件另发出 `select-bed` 事件，父组件查询房价。最后一步由父组件组装请求，后端再核对床位和费用。详情以只读模式展示同一组字段。

## 入住基本信息模板

在 [系统工具 → 表单构建](http://127.0.0.1:5173/tool/build) 选择“入住基本信息模板”。确认替换画布前请先导出需要保留的设计。五个行容器对应十个老人信息字段，可修改属性并选择“导出vue文件 → 页面”。画布上的图片控件只作预览，导出的页面使用本项目的 ImageUpload 组件，区分一寸照片和证件图片。

导出的模板仅包含基本信息布局。完整的入住表单还会计算年龄、核对床位和价格，并汇总四步数据。请使用模拟资料，勿将填写过的表单或证件图片提交到仓库。

## 构建

三套环境通过 `VITE_APP_TITLE` 统一设置站点标题。登录和注册共用[账号页面布局](src/components/AuthLayout/index.vue)与[院落插画](src/assets/images/qixun-garden.webp)。侧栏、表单构建和账号页面使用[栖巡标志](src/assets/logo/qixun.svg)，浏览器标签使用[同图形的图标](public/favicon.ico)。品牌素材随仓库分发，不依赖本机的 `Picture/` 目录。

- `npm run build` 和 `npm run build:prod` 生成生产包至 `dist/`，接口前缀为 `/prod-api`。
- `npm run build:stage` 生成预发布包，接口前缀为 `/stage-api`。

部署时由 Web 服务器将对应接口前缀转发至后端，并对前端路由回退到 `index.html`。
