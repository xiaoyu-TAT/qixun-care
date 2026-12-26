# 栖巡家属端 · 微信小程序

游客可在首页浏览房型和院区介绍，或进入“服务”搜索护理项目、查看服务说明和费用。微信登录后可绑定家人，查看授权范围内的手表数据，也可查询当天取消参观预约的次数。仓库提供 uni-app 编译后的微信小程序工程，不含原始 Vue 工程。请直接维护 JavaScript、WXML、WXSS 和 JSON 文件。

## 首次导入

1. 按[后端说明](../zzyl/miniapp.md)准备数据库和服务。开发服务与容器部署使用不同的数据卷，请确认要连接的环境。
2. 在**仓库根目录**任选一条命令，用 Python 3.9 或更高版本生成两份本机配置。

   | 后端 | 准备命令 |
   | --- | --- |
   | 本机 Spring Boot，8081 | `python3 zzyl/bin/prepare-mini.py --base-url http://127.0.0.1:8081/member` |
   | Nginx 容器，18080 | `python3 zzyl/bin/prepare-mini.py` |

3. 在微信开发者工具中选择“导入项目”，选中包含 `app.json` 和 `project.config.json` 的 **zzyl-mp-weixin** 文件夹。无需安装 npm 依赖或执行 Vue 构建。
4. 编译后检查首页的房型请求。开发工具访问回环地址仅适用于本机模拟器，真机需配置可访问的 HTTPS 服务和小程序合法域名。

准备脚本也会从工作区的 `Picture/09_素材` 复制谈心、整理床铺和陪伴活动三张场景图到分包 `subPages/introduce/photos/`。目录仅在本机使用。已有配置或图片会保留。没有这些素材时，介绍页保留文字和院内生活照片。

也可以手动复制 [project.config.example.json](project.config.example.json) 为 `project.config.json`，复制 [utils/env.example.js](utils/env.example.js) 为 `utils/env.js`。生成脚本会保留已有文件。切换后端时请直接修改 `utils/env.js` 中的 `baseUrl`。

## 本机配置

| 文件 | 用途 |
| --- | --- |
| `project.config.json` | 默认使用 `touristappid`。真实登录前，将 `appid` 设置为后端对应的微信小程序 AppID。首次生成也可通过环境变量 `ZZYL_WECHAT_APP_ID` 指定。 |
| `project.private.config.json` | 微信开发者工具在本机保存的个人设置。 |
| `utils/env.js` | 修改 `baseUrl` 切换环境，保留末尾的 `/member`，不加尾斜杠。 |

这三个文件都由 [.gitignore](.gitignore) 排除。共享配置只修改示例文件。微信 AppSecret 只在服务端设置，请勿放入小程序、示例文件或截图。

## 功能入口

| 操作 | 代码 | 验证结果 |
| --- | --- | --- |
| 打开首页 | [pages/index](pages/index/index.js) | 游客可查询已启用的房型。 |
| 打开“服务” | [服务目录](pages/service/index.js) | 游客可搜索、翻页、查看已启用项目。登录后按项目详情的 `canOrder` 显示下单入口，提交时还需校验家人绑定、服务时间和价格。 |
| 点击“我的”并登录 | [pages/login](pages/login/index.js) | 通过微信登录码取得会员令牌与昵称，无须授权手机号。 |
| 打开“绑定家人” | [绑定页](pages/family/binding.js) | 首次使用时，授权入住合同登记的家属手机号。已绑定可直接填写家人信息或更换手机号。 |
| 查看家人健康数据 | [健康概览](subPages/healthy/index.js) · [指标趋势](subPages/wuDataDetail/index.js) | 需要有效的入住关系与当前绑定的手表，详见[家属端验证](../zzyl/iot.md#家属端验证)。 |
| 预约参观或探访 | [预约接口](pages/api/appointment.js) | 查看时段余量，提交、查看和取消本人预约。探访要求有效家人绑定，详见[预约服务](../docs/预约服务.md)。 |
| 查看护理反馈和周报 | [护理接口](pages/api/care.js) | 只返回本人已绑定家人的可见记录，详见[家属反馈](../docs/护理执行.md)。 |
| 下单与核对账单 | [订单](pages/api/order.js) · [账单](pages/api/bill.js) | 查询本人订单、取消待服务订单、查看服务反馈并核对账单，详见[订单规则](../docs/护理订单.md)。 |

[页面清单](app.json)保留旧版入口的兼容跳转。当前版本不收款，核对账单不会发起支付。

预约日期、时段余量和护理服务时间统一按北京时间显示和提交。切换月份时，若原来的日期超过当月天数，选择器会改为当月最后一天。确认日期后重新查询余量。护理服务默认从当前分钟往后 30 分钟开始选择，跨过午夜会自动进入次日。关闭选择器不会修改已确认的值。

从家人卡片进入账单或健康概览时，页面会按当前会员的关联重新取数。旧链接、切换账号和手表换绑的处理见[家人关联核验](家人关联核验.md)。

在仓库根目录运行 `node --test zzyl/bin/test-mini-*.cjs`，可用模拟微信环境和接口响应验证页面与组件注册、目录、房型、登录、手机号授权、预约、护理反馈和账单等流程。用 `TZ=America/Los_Angeles node --test zzyl/bin/test-mini-picker.cjs` 可复核手机处于其他时区时的跨年、闰日、取消和过期重选。真机授权和页面布局仍需使用微信开发者工具或测试设备核对。
