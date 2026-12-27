# 栖巡家属端接入指南

以下命令均在 `zzyl/` 下运行。首次接入请先选定后端，按[小程序导入说明](../zzyl-mp-weixin/README.md#首次导入)准备本机配置。浏览房型、护理服务和配图无需微信凭证。参观预约需要会员登录，探访预约和护理下单还需绑定在住家人。

## 选择后端

小程序目录中的 `utils/env.js` 决定请求地址。保留末尾的 `/member`，不要加管理端的 `/dev-api` 或 `/prod-api`。先打开对应的房型接口，确认响应中 `code` 为数字 `200`，`data` 为房型列表。开发和部署使用独立的数据库与配置。

| 环境与房型接口 | 小程序 `baseUrl` | 后端配置与重启 |
| --- | --- | --- |
| [本机开发](http://127.0.0.1:8081/member/roomTypes?status=1) | `http://127.0.0.1:8081/member` | 修改 `.env`。先用 `./dev.sh status` 检查状态。脚本启动的服务用 `./dev.sh restart`，IDEA 调试则在 IDE 中重启后端。 |
| [容器部署](http://127.0.0.1:18080/member/roomTypes?status=1) | `http://127.0.0.1:18080/member` | 使用 `ZZYL_ENV_FILE` 指定的独立绝对路径，默认 `.local/deploy.env`。初次可用 `./bin/init-env.sh --deploy` 创建，按照[部署说明](deploy/README.md)核对并审批切换。 |

验证微信登录时，在所选服务端配置 `ZZYL_WECHAT_APP_ID` 和 `ZZYL_WECHAT_APP_SECRET`。AppID 要与微信开发者工具中的项目一致。AppSecret 只保存在后端配置中，不要写进小程序、命令行参数或版本库。

如果后端日志出现微信登录错误编号 `40125`，请核对当前小程序的 AppSecret。管理员可登录[微信公众平台](https://mp.weixin.qq.com/)，在“开发管理 → 开发设置 → 开发者 ID”中核对 AppID 并获取对应的小程序密钥。若只能重置，先确认使用原密钥的服务并安排同步更新。替换当前后端配置中的 `ZZYL_WECHAT_APP_SECRET` 后重启服务，再点击“微信快速登录”获取新的临时码。

## 数据库准备

Compose 在空卷首次启动时自动建表。已有库请先备份，按[数据库升级说明](README.md#数据库升级)逐项核对增量和依赖。以下命令仅用于缺少 15 号家属和预约表的旧库。开发库在 MySQL 启动后执行以下命令。

```sh
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"' < sql/15-family-member.sql
```

已有部署库请先确认目标容器和数据卷。以下示例仅适用于默认部署项目 `zzyl-deploy`，与上面的开发库命令二选一。

```sh
docker exec -i zzyl-deploy-mysql-1 sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"' < sql/15-family-member.sql
```

**旧版家属表升级**。在目标库执行 `SHOW COLUMNS FROM family_member LIKE 'phone';`。若字段为 `varchar(20)` 且 `Null` 为 `NO`，先备份，再执行 [21-member-phone-optional.sql](sql/21-member-phone-optional.sql)。在本机开发库可运行以下命令。部署库请使用上面的部署容器命令并将输入文件换成 21 号脚本。复查 `Null` 为 `YES` 后再启动新版后端。已有手机号和会员关系会保留。

```sh
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"' < sql/21-member-phone-optional.sql
```

登录成功只说明会员身份可用。联调家人和手表时核对[家属关联](sql/20-member-watch.sql)与[当前入住](../docs/入住生命周期.md#有效期与排期)，预约需核对[时段配置](../docs/预约服务.md#启用与权限)，护理反馈依赖[已执行的护理任务](../docs/护理执行.md#家属护理反馈)。已有订单库需在 33 号之后按[订单升级顺序](../docs/护理订单.md#数据与上线顺序)暂停写入并执行 [40 号增量](sql/40-order-service.sql)，再核对服务中、已中止和评价字段。

## 访客浏览护理服务

在小程序打开“护理服务”，无需登录即可浏览和搜索已启用的护理项目。详情按登录状态、项目名称与价格返回 `canOrder`。提交订单时服务端重新核对项目、价格、期望时间和家人绑定。可按[本机图片导入](README.md#本机图片导入)准备目录，运行 `node --test bin/test-mini-catalog.cjs` 验证分页、搜索、缺图和错误处理。

| 请求 | 核对内容 |
| --- | --- |
| `GET /member/orders/project/page?name=进餐&pageNum=1&pageSize=10` | 名称支持模糊搜索，省略名称可查全部启用项目。页码从 1 开始，每页 1 至 100 条，默认 10 条。响应含 `rows`、`total`、`pages`。 |
| `GET /member/orders/project/{id}` | 使用列表里的编号查看 `data`。停用或不存在的项目返回业务码 404。 |
| `GET /member/orders/project/{id}/image` | 使用 `image` 中的完整地址查看配图。未配置有效的护理项目图片时 `image` 为空字符串。停用项目或图片路径不符合项目目录规则时返回 HTTP 404。 |
| `GET /member/orders/project/{id}/image?detail=true` | 详情页的 `image` 自带该参数。本地 `nursing-project` 目录下有与列表图同名的 `.jpg` 时展示这张大图，否则沿用列表原图。云端图片始终使用原图。 |

## 验证登录

1. 从“我的 → 立即登录”进入，点击**微信快速登录**。小程序将 `wx.login` 返回的 `code` 发到 `POST /member/user/login`。[会员服务](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/service/FamilyMemberService.java)通过微信获取 OpenID 并注册或查找家属。首次登录生成昵称，手机号为空。再次登录保留昵称和已绑定的手机号。成功时 `code` 为数字 `200`，`data.token` 和 `data.nickName` 分别为会员令牌与昵称。不要分享含临时码或令牌的截图。
2. 从首页打开**参观预约**。`GET /member/reservation/cancelled-count` 的 `data` 是当前会员当天取消的预约总数。[统计查询](zzyl-nursing-platform/src/main/resources/mapper/nursing/FamilyMemberMapper.xml)按数据库当天计算，参观和探访共用次数。当天累计取消 3 次，次日方可再约。
3. 打开**家人 → 绑定家人**。`GET /member/user/phone` 只返回绑定状态，`data` 为布尔值。未绑定时，点击“微信授权绑定手机号”，将微信授权码作为 `phoneCode` 发到 `POST /member/user/phone`。服务端向微信核验后保存手机号，成功返回 `data: true`。取消授权或小程序缺少手机号权限时，其他无需手机号的功能仍可使用。
4. 填写家人信息后点击**立即绑定**。`POST /member/user/add` 核对当前入住、合同登记的家属手机号和长者信息。更换手机号后按新号码重新核对。退住后原关联失效，再次入住需重新绑定。关联编号与长者编号的区别见[家人关联核验](../zzyl-mp-weixin/家人关联核验.md)。

[会员安全链](zzyl-admin/src/main/java/com/zzyl/web/core/config/MemberSecurityConfig.java)单独处理 `/member/**`。请求头 `Authorization` 可直接携带会员令牌，也可使用 Bearer 格式。[令牌有效期](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/service/MemberTokenService.java)沿用 `token.expireTime`，默认 30 分钟。管理端使用独立的员工会话。

受保护的接口在令牌过期后返回 HTTP 401 和业务码 401。[请求封装](../zzyl-mp-weixin/utils/request.js)只清理发出该请求的当前会话，忽略上一会话的迟到响应。并发过期只安排一次跳转，跳转前复查是否已登录或已在登录页。登录接口和免跳接口不触发登录跳转。403 保留会话，请核对家属关联和入住状态。

## 核对业务响应

请求完成后先检查数字 `code`，只有 `200` 才读取成功数据。会员接口的分页字段因业务而异。

| 功能 | 成功响应 | 联调说明 |
| --- | --- | --- |
| 护理服务目录 | 顶层 `rows`、`total`、`pages` | [访客浏览护理服务](#访客浏览护理服务) |
| 家人列表 | `/member/user/list-by-page` 返回 `data` 数组与顶层 `total`，`/member/user/my` 直接返回 `data` 数组 | [家人及手表数据](iot.md#家属端验证) |
| 我的合同 | `data.records`、`data.total`、`data.pages`、`data.revision` | [合同摘要与跨批次核对](#我的合同) |
| 预约、订单、账单列表 | `data.rows`、`data.total` | [参观和探访](../docs/预约服务.md#规则与接口) · [订单履约、评价和账单核对](../docs/护理订单.md#接口) |
| 护理反馈、健康周报 | 反馈返回 `data.records`、`data.hasMore`，周报返回 `data.days` 及汇总数 | [家属反馈与周报](../docs/护理执行.md#家属护理反馈) |

## 我的合同

在「我的 → 我的合同」打开[合同列表](../zzyl-mp-weixin/subPages/contract/index.js)。[客户端](../zzyl-mp-weixin/pages/api/contract.js)调用 `GET /member/contract/list?pageNum=1&pageSize=10`。页码从 1 开始，最大 1000000，每页 1 至 100 条，默认第 1 页、每页 10 条。分页参数无效返回业务码 `400`。

[会员接口](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/member/MemberContractController.java)从登录态取得本人编号。每次查询都[复核本次入住](zzyl-nursing-platform/src/main/resources/mapper/nursing/MemberHealthMapper.xml)、家人绑定、合同丙方手机号、在住长者和占用床位。入住和合同均须在有效期内，退住后再次入住需重新绑定。查询无需手表。有登录态但无符合条件的合同，返回成功和空列表。

按签约时间、合同 ID 倒序分页。每条记录只包含长者姓名 `elderName`、脱敏编号 `contractNo`、签约日期 `signDate`、有效期 `startTime` 与 `endTime`、状态 `status`。日期按北京时间显示为 `yyyy-MM-dd`，状态为「生效中」。合同编号最多保留末四位，原编号不超过四位时全部遮盖。接口不返回证件、电话、合同原件或下载地址。

### 多批次加载

小程序首次显示 10 份，每次加载更多时重新读取要展示的范围。单次请求最多 100 份。例如查询前 110 份时，若原第 111 份在读取第二批前续签并排到首位，总数仍是 111。直接拼接会重复原第 100 份，漏掉刚续签的合同。编号尾号可能相同，也不能拿来去重。

后端按会员当前有权查看的完整列表生成 `data.revision`。[分页处理器](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/iot/ContractPageCollector.java)在同一次有序查询中逐条计算版本和总数，只保留请求页的摘要。每次取页仍要遍历该会员的全部授权摘要。[合同查询](zzyl-nursing-platform/src/main/resources/mapper/nursing/MemberHealthMapper.xml)单独启用 Connector/J 流式读取，避免驱动在内存里缓存全部结果。

页码和每页条数不影响版本。顺序、合同身份或摘要发生变化时，版本随之变化。客户端只比较这个字符串是否相等，不展示、不持久化，也不用它代替会员鉴权。

1. 同一次加载需要多批时，暂存各批结果，核对版本、总数和分页完整性。全部一致后才整体替换列表。
2. 中途发现版本或总数变化时，丢弃本轮结果，自动从第一批重读一次。若重读期间继续变化，清空列表并提示重新加载。
3. 后端回退到未提供版本的旧版时，单批仍可显示。跨批缺少版本时停止合并，请先核对后端版本。旧版小程序不会校验批次，完整修复需要同时更新小程序。

升级时先部署后端，再更新小程序。更早的客户端会额外发送 `page` 参数并依赖旧版家人详情结构。服务端对这种请求返回业务码 `400` 和升级提示，不返回合同记录。旧版页面可能无法展示提示，请更新后再进入「我的合同」。复用现有入住合同及家人关联表，无需新增 SQL。

### 合同回归

在 `zzyl/` 下运行以下命令，核对[页面重读与重试](bin/test-mini-contract.cjs)、[会员接口与旧参数](zzyl-admin/src/test/java/com/zzyl/security/MemberSecurityTest.java)、[版本与日期边界](zzyl-admin/src/test/java/com/zzyl/nursing/stay/MemberContractTest.java)。[MySQL 集成用例](zzyl-admin/src/test/java/com/zzyl/security/MemberWatchIT.java)由 CI 的独立数据库任务执行。

```sh
node --test bin/test-mini-contract.cjs
mvn -B -ntp -pl zzyl-admin -am -Dtest=MemberContractTest,MemberSecurityTest -Dsurefire.failIfNoSpecifiedTests=false test
```

## 微信工程维护与 uni-app 回迁

当前仓库维护已编译的微信工程。直接同步修改页面 JavaScript、WXML、WXSS 和必要的 JSON，沿用 `common/vendor.js` 的组件及事件约定。预约、护理时间转换和失败提示在 [booking.js](../zzyl-mp-weixin/utils/booking.js)，会话隔离在 [request.js](../zzyl-mp-weixin/utils/request.js)。本地环境文件及微信配置不进入版本库。

满足以下条件后再将维护入口切回原始 uni-app 工程。

1. 找回与当前微信工程对应、来源和使用权限明确的完整 Vue 源码、路由、资源、依赖锁文件及构建工具版本，确认可以独立构建微信目标。
2. 在独立目录构建并比对路由、分包、组件别名、登录与会员接口。先将现有手工修复、纯逻辑和测试迁入源码，保留本地配置隔离。不要直接覆盖当前微信工程。
3. 用合成会员重跑请求、预约、服务订单、评价、账单及跨时区用例。在微信开发者工具和真机复核登录过期、切换账号、日期滚轮、提交失败、解绑、列表与详情刷新，确认无功能遗漏。
4. 确认构建产物可复现、部署流程和回退版本已核对，再统一切换维护入口并记录构建命令。避免同时改源码和生成文件。

## 自动化测试

在 `zzyl/` 下执行 `node --test bin/test-mini-*.cjs`。其中 `test-mini-request.cjs` 直接执行请求封装，替换微信存储、网络、计时器与导航。页面模拟另行替代请求，不能证明真实登录或网络可用。`test-mini-picker.cjs` 覆盖上海、洛杉矶、基里蒂马蒂和 UTC 下的时间换算，可另用 `TZ=America/Los_Angeles node --test bin/test-mini-picker.cjs bin/test-mini-reservation.cjs bin/test-mini-order.cjs` 复查页面提交值。

运行 `node --test bin/test-mini-login.cjs` 可验证小程序登录和手机号授权的交互。运行 `mvn -pl zzyl-admin -am package` 可验证[微信模拟响应](zzyl-nursing-platform/src/test/java/com/zzyl/nursing/wechat/WechatServiceTest.java)、[会员权限与图片访问](zzyl-admin/src/test/java/com/zzyl/security/MemberSecurityTest.java)，无需微信凭证。

若要单独验证[会员数据持久化](zzyl-admin/src/test/java/com/zzyl/security/MemberPersistenceIT.java)，请先启动本机开发库并确认已建表，再运行以下命令。测试仅在事务内插入模拟记录并回滚，自增序号可能出现间隔。

```sh
ZZYL_DB_PASSWORD="$(sed -n 's/^ZZYL_DB_PASSWORD=//p' .env)" \
  mvn -pl zzyl-admin -am -Dtest=MemberPersistenceIT -Dsurefire.failIfNoSpecifiedTests=false test
```
