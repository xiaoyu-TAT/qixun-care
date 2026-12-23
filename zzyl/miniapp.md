# 微信小程序后端联调

以下命令均在 `zzyl/` 下运行。首次导入 [zzyl-mp-weixin](../zzyl-mp-weixin/README.md) 时，可先验证房型接口，再配置微信登录。查看房型和运行模拟测试无需微信凭证。

## 选择后端

小程序目录中的 `utils/env.js` 决定请求地址。选择对应的环境，在服务端配置 `ZZYL_WECHAT_APP_ID` 和 `ZZYL_WECHAT_APP_SECRET`。AppID 要与微信开发者工具中的项目一致。AppSecret 只保存在后端配置中，不要写进小程序、命令行参数或版本库。

| 接口端口 | 后端配置文件 | 修改配置后执行 |
| --- | --- | --- |
| 18080 容器部署 | 优先使用 `ZZYL_ENV_FILE` 指定的文件，其次为 `.local/deploy.env`，最后为 `.env` | 首次按[部署说明](deploy/README.md)构建镜像。仅更新配置时运行 `./deploy/deploy.sh up` |
| 8081 本机开发 | `.env` | `./dev.sh restart` |

## 数据库准备

新库自动创建 `family_member` 和 `reservation`。已有库按[数据库升级说明](README.md#数据库升级)核对缺少的脚本。开发库缺少家属和预约表时，在 MySQL 启动后执行以下命令。

```sh
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"' < sql/15-family-member.sql
```

已有容器部署库使用独立卷。确认当前运行的是本项目部署实例，再执行下面的命令。

```sh
docker exec -i zzyl-deploy-mysql-1 sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"' < sql/15-family-member.sql
```

## 验证登录

1. 首页调用 `GET /member/roomTypes?status=1`。无须登录即可查看启用房型，图片接口只提供关联的房型图片。
2. 在“我的”进行微信登录与手机号授权。小程序把 `wx.login` 返回的 `code`、手机号授权的 `phoneCode` 和 `nickName` 作为 JSON 发到 `POST /member/user/login`。服务端校验两个临时码后，按 OpenID 创建家属或同步授权手机号。首次登录生成昵称，后续登录保留原昵称。成功响应中 `code` 为数字 `200`，`data.token` 和 `data.nickName` 分别为会员令牌与昵称。未配置时查看调试器的响应消息，不要分享含临时码或令牌的截图。
3. 打开“参观预约”。`GET /member/reservation/cancelled-count` 按数据库当天统计当前会员的取消次数。请求头 `Authorization` 可直接携带登录返回的令牌，也可使用 Bearer 格式。令牌有效期沿用 `token.expireTime`，默认 30 分钟。到期后接口返回 HTTP 401 和业务码 401，小程序会清理登录缓存。

会员身份保存在 Spring Security 的线程上下文中，请求结束后由安全链清理。管理端继续使用原有 Redis 会话。

## 自动化测试

运行 `mvn -pl zzyl-admin -am package` 可验证[微信模拟响应](zzyl-nursing-platform/src/test/java/com/zzyl/nursing/wechat/WechatServiceTest.java)、[会员权限与图片访问](zzyl-admin/src/test/java/com/zzyl/security/MemberSecurityTest.java)，无需微信凭证。

若要单独验证[会员数据持久化](zzyl-admin/src/test/java/com/zzyl/security/MemberPersistenceIT.java)，请先启动本机开发库并确认已建表，再运行以下命令。测试仅在事务内插入模拟记录并回滚，自增序号可能出现间隔。

```sh
ZZYL_DB_PASSWORD="$(sed -n 's/^ZZYL_DB_PASSWORD=//p' .env)" \
  mvn -pl zzyl-admin -am -Dtest=MemberPersistenceIT -Dsurefire.failIfNoSpecifiedTests=false test
```
