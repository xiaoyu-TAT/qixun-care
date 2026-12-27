# 栖巡家属端接入指南

以下命令均在 `zzyl/` 下运行。首次导入 [zzyl-mp-weixin](../zzyl-mp-weixin/README.md) 时，可先验证房型接口，再配置微信登录。浏览房型无需微信凭证。

## 选择后端

小程序目录中的 `utils/env.js` 决定请求地址。选择对应的环境，在服务端配置 `ZZYL_WECHAT_APP_ID` 和 `ZZYL_WECHAT_APP_SECRET`。AppID 要与微信开发者工具中的项目一致。AppSecret 只保存在后端配置中，不要写进小程序、命令行参数或版本库。

| 接口端口 | 后端配置文件 | 修改配置后执行 |
| --- | --- | --- |
| 18080 容器部署 | 使用 `ZZYL_ENV_FILE` 指定的独立绝对路径，默认 `.local/deploy.env`，禁止复用开发配置 | 初次可用 `./bin/init-env.sh --deploy` 创建独立配置。按照[部署说明](deploy/README.md)核对环境、镜像和数据库后审批切换。 |
| 8081 本机开发 | `.env` | `./dev.sh restart` |

如果后端日志出现微信登录错误编号 `40125`，请核对当前小程序的 AppSecret。管理员可登录[微信公众平台](https://mp.weixin.qq.com/)，在“开发管理 → 开发设置 → 开发者 ID”中核对 AppID 并获取对应的小程序密钥。若只能重置，先确认使用原密钥的服务并安排同步更新。替换当前后端配置中的 `ZZYL_WECHAT_APP_SECRET` 后重启服务，再点击“微信快速登录”获取新的临时码。

## 数据库准备

新库自动创建 `family_member` 和 `reservation`，允许家属先用微信登录，稍后再绑定手机号。已有库按[数据库升级说明](README.md#数据库升级)核对缺少的脚本。开发库缺少家属和预约表时，在 MySQL 启动后执行以下命令。

```sh
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"' < sql/15-family-member.sql
```

已有容器部署库使用独立卷。确认当前运行的是本项目部署实例，再执行下面的命令。

```sh
docker exec -i zzyl-deploy-mysql-1 sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"' < sql/15-family-member.sql
```

**旧版家属表升级**。在目标库执行 `SHOW COLUMNS FROM family_member LIKE 'phone';`。若字段为 `varchar(20)` 且 `Null` 为 `NO`，先备份，再执行 [21-member-phone-optional.sql](sql/21-member-phone-optional.sql)。在本机开发库可运行以下命令。部署库请使用上面的部署容器命令并将输入文件换成 21 号脚本。复查 `Null` 为 `YES` 后再启动新版后端。已有手机号和会员关系会保留。

```sh
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"' < sql/21-member-phone-optional.sql
```

## 访客浏览护理服务

在小程序打开“护理服务”，无需登录即可浏览和搜索已启用的护理项目。详情按登录状态、项目名称与价格返回 `canOrder`。提交订单时服务端重新核对项目、价格、期望时间和家人绑定。可按[本机图片导入](README.md#本机图片导入)准备目录，运行 `node --test bin/test-mini-catalog.cjs` 验证分页、搜索、缺图和错误处理。

已有库还需核对 30 至 33 号增量及其依赖，并在 33 号之后执行 [40-order-service.sql](sql/40-order-service.sql)。订单新增 3 服务中、4 已中止。家属可查看中止或完成反馈，对仍有关联的本人已完成订单评价一次。登录后可分别验证[参观与探访](../docs/预约服务.md)、[护理反馈和周报](../docs/护理执行.md)、[服务订单与账单核对](../docs/护理订单.md)。仅做费用核对，不接入支付。

| 请求 | 核对内容 |
| --- | --- |
| `GET /member/orders/project/page?name=进餐&pageNum=1&pageSize=10` | 名称支持模糊搜索，省略名称可查全部启用项目。页码从 1 开始，每页 1 至 100 条，默认 10 条。响应含 `rows`、`total`、`pages`。 |
| `GET /member/orders/project/{id}` | 使用列表里的编号查看 `data`。停用或不存在的项目返回业务码 404。 |
| `GET /member/orders/project/{id}/image` | 使用 `image` 中的完整地址查看配图。未配置有效的护理项目图片时 `image` 为空字符串。停用项目或图片路径不符合项目目录规则时返回 HTTP 404。 |
| `GET /member/orders/project/{id}/image?detail=true` | 详情页的 `image` 自带该参数。本地 `nursing-project` 目录下有与列表图同名的 `.jpg` 时展示这张大图，否则沿用列表原图。云端图片始终使用原图。 |

## 验证登录

1. 首页调用 `GET /member/roomTypes?status=1`。无须登录即可查看启用房型，图片接口只提供关联的房型图片。
2. 在“我的”点击“微信快速登录”。小程序只将 `wx.login` 返回的 `code` 作为 JSON 字段发到 `POST /member/user/login`。服务端通过 `code2Session` 获取 OpenID 并按该标识注册或查找家属。首次登录生成昵称，手机号为空。再次登录保留原昵称和已绑定的手机号。成功响应中 `code` 为数字 `200`，`data.token` 和 `data.nickName` 分别为会员令牌与昵称。不要分享含临时码或令牌的截图。
3. 打开“参观预约”。`GET /member/reservation/cancelled-count` 按数据库当天统计当前会员的取消次数。请求头 `Authorization` 可直接携带登录返回的令牌，也可使用 Bearer 格式。令牌有效期沿用 `token.expireTime`，默认 30 分钟。到期后接口返回 HTTP 401 和业务码 401，小程序仅清理发出该请求的当前会话。旧会话成功或过期响应不回填新会话。并发过期只安排一次登录跳转，跳转前复查是否已登录或已在登录页。免跳接口和登录接口不触发登录跳转。403 保留会话。
4. 打开“绑定家人”。`GET /member/user/phone` 只返回当前会员的绑定状态，`data` 为布尔值。未绑定时，点击“微信授权绑定手机号”，将微信授权码作为 `phoneCode` 发到 `POST /member/user/phone`。服务端根据会员身份读取 OpenID，向微信验证后保存手机号，成功返回 `data: true`。取消授权或小程序缺少手机号权限时，其他无需手机号的功能仍可使用。
5. 已绑定手机号后填写家人信息。服务端会核对当前有效入住合同的家属手机号。更换手机号后，查看家人及健康数据时会按新号码重新核对。

会员身份保存在 Spring Security 的线程上下文中，请求结束后由安全链清理。管理端继续使用原有 Redis 会话。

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
