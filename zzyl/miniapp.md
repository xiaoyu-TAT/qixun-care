# 第十一章小程序后端联调

以下命令均在 `zzyl/` 下运行。小程序已经独立放在仓库根目录下的 [zzyl-mp-weixin](../zzyl-mp-weixin/)，首次导入请参阅[小程序说明](../zzyl-mp-weixin/README.md)。

## 选择后端

小程序目录中的 `utils/env.js` 决定请求地址。选择对应的环境，在服务端配置 `ZZYL_WECHAT_APP_ID` 和 `ZZYL_WECHAT_APP_SECRET`。AppID 要与微信开发者工具中的项目一致。AppSecret 只保存在后端配置中，不要写进小程序、命令行参数或版本库。

| 接口端口 | 后端配置文件 | 修改配置后执行 |
| --- | --- | --- |
| 18080 容器部署 | 优先使用 `ZZYL_ENV_FILE` 指定的文件，其次为 `.local/deploy.env`，最后为 `.env` | 首次按[部署说明](deploy/README.md)构建镜像。仅更新配置时运行 `./deploy/deploy.sh up` |
| 8081 本机开发 | `.env` | `./dev.sh restart` |

新库会自动建表。已有开发库在 MySQL 启动后执行下面的增量脚本。

```sh
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"' < sql/15-family-member.sql
```

已有容器部署库使用独立卷。确认当前运行的是本项目部署实例，再执行下面的命令。

```sh
docker exec -i zzyl-deploy-mysql-1 sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"' < sql/15-family-member.sql
```

## 验证登录

1. 首页调用 `GET /member/roomTypes?status=1`。无须登录即可查看启用房型，图片接口只提供关联的房型图片。
2. 在“我的”进行微信登录与手机号授权。小程序把 `wx.login` 返回的 `code`、手机号授权的 `phoneCode` 和 `nickName` 作为 JSON 发到 `POST /member/user/login`。服务端校验两个临时码，首次生成昵称，后续保留原昵称并同步手机号。成功响应的 `code` 为数字 200。未配置时查看调试器的响应消息，不要分享含临时码或令牌的截图。
3. 打开“参观预约”。`GET /member/reservation/cancelled-count` 按数据库当天统计当前会员的取消次数。请求头 `Authorization` 可直接携带登录返回的令牌，也可使用 Bearer 格式。令牌有效期沿用 `token.expireTime`，默认 30 分钟。到期后接口返回 HTTP 401 和业务码 401，小程序会清理登录缓存。此处只实现本章要求的取消次数查询。

会员身份保存在 Spring Security 的线程上下文中，请求结束后由安全链清理。管理端继续使用原有 Redis 会话。运行 `mvn -pl zzyl-admin -am package` 可验证微信模拟响应、两端权限、令牌和图片访问，无需微信凭证。若要单独验证 MySQL 持久化，请先启动本机开发库、执行增量脚本，再运行以下命令。测试仅在事务内插入模拟记录并回滚，自增序号可能出现间隔。

```sh
ZZYL_DB_PASSWORD="$(sed -n 's/^ZZYL_DB_PASSWORD=//p' .env)" \
  mvn -pl zzyl-admin -am -Dtest=MemberPersistenceIT -Dsurefire.failIfNoSpecifiedTests=false test
```
