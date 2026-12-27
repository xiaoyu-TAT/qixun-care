# 栖巡家属端 · 微信小程序

游客可浏览院区、房型和护理服务。微信登录后可以预约参观，绑定在住家人后还可预约探访、查看护理反馈和健康趋势、下单并核对账单。**平台不收款。**

仓库提供 uni-app 编译后的微信小程序工程，不含原始 Vue 工程。请直接维护 JavaScript、WXML、WXSS 和 JSON 文件。

## 首次导入

1. 在本机开发时，先按[快速启动](../README.md#快速启动)启动服务。若使用已部署的容器，请按[后端说明](../zzyl/miniapp.md#选择后端)确认地址。两套环境使用不同的数据卷。
2. 在**仓库根目录**任选一条命令，用 Python 3.9 或更高版本生成两份本机配置。

   | 后端 | 准备命令 |
   | --- | --- |
   | 本机 Spring Boot，8081 | `python3 zzyl/bin/prepare-mini.py --base-url http://127.0.0.1:8081/member` |
   | Nginx 容器，18080 | `python3 zzyl/bin/prepare-mini.py` |

3. 在微信开发者工具中选择“导入项目”，选中包含 [app.json](app.json) 和 `project.config.json` 的 **zzyl-mp-weixin** 文件夹。无需安装 npm 依赖或执行 Vue 构建。
4. 先用游客身份编译并打开首页，检查 `GET /member/roomTypes?status=1` 返回的 `code` 为数字 `200`。再到“服务”搜索“进餐”，默认开发库可查到“协助进餐”。这两步无需微信密钥。回环地址仅适用于本机模拟器，真机需配置可访问的 HTTPS 服务和小程序合法域名。

准备脚本也会从工作区的 `Picture/09_素材` 复制谈心、整理床铺和陪伴活动三张场景图到分包 `subPages/introduce/photos/`。目录仅在本机使用。已有配置或图片会保留。没有这些素材时，介绍页保留文字和院内生活照片。

也可以手动复制 [project.config.example.json](project.config.example.json) 为 `project.config.json`，复制 [utils/env.example.js](utils/env.example.js) 为 `utils/env.js`。**脚本只补缺失文件。** 切换后端时请直接修改 `utils/env.js` 中的 `baseUrl`，再重新编译。手动复制的模板默认指向 18080。

## 本机配置

| 文件 | 用途 |
| --- | --- |
| `project.config.json` | 默认使用 `touristappid`。真实登录前，将 `appid` 设置为后端对应的微信小程序 AppID。首次生成也可通过环境变量 `ZZYL_WECHAT_APP_ID` 指定。 |
| `project.private.config.json` | 微信开发者工具在本机保存的个人设置。 |
| `utils/env.js` | 修改 `baseUrl` 切换环境，保留末尾的 `/member`，不加尾斜杠。 |

这三个文件都由 [.gitignore](.gitignore) 排除。共享配置只修改示例文件。真实登录前按[微信登录配置](../zzyl/miniapp.md#选择后端)核对两端的 AppID。微信 AppSecret 只在服务端设置，请勿放入小程序、示例文件或截图。

## 功能入口

| 操作 | 页面 | 使用条件与结果 |
| --- | --- | --- |
| 游客浏览 | [首页](pages/index/index.js) · [服务](pages/service/index.js) | 浏览已启用的房型，搜索护理项目、查看说明和费用。 |
| 我的 → 立即登录 | [微信快速登录](pages/login/index.js) | 取得会员令牌和昵称，无须授权手机号。管理端员工账号不能替代微信登录。 |
| 家人 → 绑定家人 | [绑定页](pages/family/binding.js) | 先授权入住合同登记的家属手机号，再填写家人信息。已绑定手机号时可直接填写或更换号码。 |
| 我的 → 我的合同 | [合同摘要](subPages/contract/index.js) | 查看已绑定家人当前生效的入住合同，按签约时间从新到旧排列。显示长者姓名、编号尾号、签约日期、有效期和状态。查阅原件请联系养老机构。 |
| 首页 → 参观预约或探访预约 | [预约时段](subPages/appointment/index.js) · [我的预约](subPages/appointment/list/index.js) | 参观须登录，探访还需选择已绑定的在住家人。没有可选时段时，先确认机构已为对应类型[开放名额](../docs/预约服务.md)。 |
| 家人 → 护理反馈与健康周报 | [护理反馈](subPages/care/index.js) | 可查看本次入住的[护理执行结果与周报](../docs/护理执行.md#家属护理反馈)。无需绑定手表，缺少的手表读数显示为“—”。 |
| 家人 → 健康数据 | [健康概览](subPages/healthy/index.js) · [指标趋势](subPages/wuDataDetail/index.js) | 有当前绑定的手表时显示入口，支持心率、血氧、体温的日周趋势和异常明细。见[家属端验证](../zzyl/iot.md#家属端验证)。 |
| 服务 → 核对订单 | [项目详情](pages/service/details.js) · [确认订单](pages/service/orderVerify.js) | 登录后按项目详情的 `canOrder` 展示下单入口。选择家人和期望时间，核对项目和价格后提交。 |
| 我的 → 我的订单或我的账单 | [订单详情](subPages/order/details.js) · [账单](subPages/bill/index.js) | 可取消待服务订单。原关联有效时可查看服务反馈或中止原因，已完成订单可评价一次。只有完成服务才生成[账单](../docs/护理订单.md)，评价和核对互不依赖。 |

提交预约或订单后若未收到明确结果，请先到“我的”核对记录，避免重复提交。从家人卡片进入账单、护理反馈或健康概览时，页面只传绑定编号。旧链接、切换账号和手表换绑的处理见[家人关联核验](家人关联核验.md)。

「我的合同」无需绑定手表。若没有记录，先核对当前登录账号的家人绑定、合同登记手机号和入住期限，再下拉刷新。退住、解绑或授权失效后，重新查询不再显示该份合同。详见[合同查询范围](../zzyl/miniapp.md#我的合同)。

超过 100 份合同时，页面会[核对各批次的列表版本](../zzyl/miniapp.md#多批次加载)。如果加载过程中发生续签或绑定变化，页面会从头重读一次。若仍提示列表变化，请稍后点「重新加载」。

[旧支付页](subPages/pay/index.js)和[结果页](subPages/success/index.js)都会跳转到本人订单列表。

## 开发与验证

[接口模块](pages/api/)向[请求封装](utils/request.js)传相对路径，例如 `/roomTypes`。配置中已有 `/member` 前缀。请求返回后先检查数字 `code`，再读取业务数据。登录过期由请求封装处理，分页字段见[业务响应说明](../zzyl/miniapp.md#核对业务响应)。

预约日期、时段余量和护理服务时间统一按北京时间显示和提交。切换月份时，若原来的日期超过当月天数，选择器会改为当月最后一天。确认日期后重新查询余量。护理服务默认从当前分钟往后 30 分钟开始选择，跨过午夜会自动进入次日。关闭选择器不会修改已确认的值。

在仓库根目录运行 `node --test zzyl/bin/test-mini-*.cjs`，用模拟微信环境和接口响应检查页面注册、登录、合同查询、预约、护理反馈、订单和账单等流程。跨时区与后端检查见[自动化测试](../zzyl/miniapp.md#自动化测试)。真实授权和页面布局仍需使用微信开发者工具或测试设备核对。
