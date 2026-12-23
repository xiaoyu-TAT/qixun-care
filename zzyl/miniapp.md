# 第十一章小程序本地联调

在 `zzyl/` 下使用 Python 3.9 或更高版本操作。准备好课程提供的 `mp-weixin.zip`，只使用可信来源的压缩包。脚本仅依赖 Python 标准库。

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

## 准备导入目录

在终端中设置 `MINI_ZIP` 为压缩包的完整路径。macOS 可以把压缩包拖入终端填写路径。以下两种方式任选一种。

通过本机 18080 端口联调时运行

```sh
python3 bin/prepare-mini.py "$MINI_ZIP"
```

直接连接本机 8081 端口的 Spring 服务时运行

```sh
python3 bin/prepare-mini.py "$MINI_ZIP" --base-url http://127.0.0.1:8081/member
```

默认接口前缀为 `http://127.0.0.1:18080/member`。脚本校验压缩包后生成 `.local/mp-weixin/`，只替换 `utils/env.js` 的 `baseUrl` 和 `project.config.json` 的 `appid`。已有目录会保留，重复运行会退出。要重新准备，请先把旧目录改名并留在 `.local/` 中。

## 导入和验证

1. 在微信开发者工具中导入脚本输出的目录，选择小程序项目。macOS 的文件选择框可以按 `⌘⇧G` 粘贴完整路径。该目录可直接导入，无需执行 npm 构建。
2. 未导出 `ZZYL_WECHAT_APP_ID` 时脚本写入 `touristappid`，可检查页面和请求地址。需要真实微信授权时，请先在当前终端导出与后端一致的公开 AppID，再运行脚本。脚本不读取后端的 `.env`。密钥只在服务端配置。
3. 启动对应的本地服务，在开发者工具的模拟器中检查网络请求。回环地址只适用于本机模拟器。真机联调需另行配置合规的 HTTPS 服务地址和小程序合法域名，并确认图片地址同样使用 HTTPS。

## 验证登录

1. 首页调用 `GET /member/roomTypes?status=1`。无须登录即可查看启用房型，图片接口只提供关联的房型图片。
2. 在“我的”进行微信登录与手机号授权。小程序把 `wx.login` 返回的 `code`、手机号授权的 `phoneCode` 和 `nickName` 作为 JSON 发到 `POST /member/user/login`。服务端校验两个临时码，首次生成昵称，后续保留原昵称并同步手机号。成功响应的 `code` 为数字 200。未配置时查看调试器的响应消息，不要分享含临时码或令牌的截图。
3. 打开“参观预约”。`GET /member/reservation/cancelled-count` 按数据库当天统计当前会员的取消次数。请求头 `Authorization` 可直接携带登录返回的令牌，也可使用 Bearer 格式。令牌有效期沿用 `token.expireTime`，默认 30 分钟。到期后接口返回 HTTP 401 和业务码 401，小程序会清理登录缓存。此处只实现本章要求的取消次数查询。

会员身份保存在 Spring Security 的线程上下文中，请求结束后由安全链清理。管理端继续使用原有 Redis 会话。运行 `mvn -pl zzyl-admin -am package` 可验证微信模拟响应、两端权限、令牌和图片访问，无需微信凭证。若要单独验证 MySQL 持久化，请先启动本机开发库、执行增量脚本，再运行以下命令。测试仅在事务内插入模拟记录并回滚，自增序号可能出现间隔。

```sh
ZZYL_DB_PASSWORD="$(sed -n 's/^ZZYL_DB_PASSWORD=//p' .env)" \
  mvn -pl zzyl-admin -am -Dtest=MemberPersistenceIT -Dsurefire.failIfNoSpecifiedTests=false test
```

课程压缩包和生成目录都留在本机。请勿提交小程序代码、运行日志或授权数据。
