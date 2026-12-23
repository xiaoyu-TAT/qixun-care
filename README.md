# 中州养老

基于若依 3.8.9 的养老服务学习项目。管理端和家属微信小程序共用 Java 后端，分别使用后台权限和会员登录。

| 目录 | 技术栈 | 开发说明 |
| --- | --- | --- |
| [zzyl](zzyl/) | Java、Spring Boot、MyBatis、MySQL、Redis | [后端与本地环境](zzyl/README.md) |
| [zzyl-vue3](zzyl-vue3/) | Vue 3、Vite、Element Plus、Pinia | [前端开发](zzyl-vue3/README.md) |
| [zzyl-mp-weixin](zzyl-mp-weixin/) | 微信小程序、JavaScript、WXML、WXSS | [导入微信开发者工具](zzyl-mp-weixin/README.md) |

## 本地启动

准备 JDK 17、Maven、Node.js、npm、OpenSSL 和 Docker Compose，先启动 Docker。克隆项目后，从仓库根目录运行以下命令。

```sh
cd zzyl
./dev.sh start
```

启动后访问 [管理端](http://127.0.0.1:5173/login)。在同一目录运行 `./dev.sh status` 查看状态，运行 `./dev.sh stop` 停止服务并保留数据。

首次启动会生成本地配置 `zzyl/.env`，并在新的 MySQL 数据卷中初始化系统表、Quartz 表和护理业务表。已有数据库请按[护理业务数据库说明](zzyl/README.md#护理业务数据库)执行增量脚本，避免重复导入初始化脚本。此配置仅供本机开发，初始账号沿用若依示例数据。

在“服务管理”里先添加护理项目，例如助餐。再创建护理计划，选择项目并填写执行时间、周期和频次。最后创建护理等级，绑定计划并设置护理费用。

### 微信小程序

首次克隆后，在仓库根目录运行以下命令，为上面启动的 8081 开发服务生成小程序配置。

```sh
python3 zzyl/bin/prepare-mini.py --base-url http://127.0.0.1:8081/member
```

使用 [18080 容器部署](zzyl/deploy/README.md)时，首次运行可省略 `--base-url` 参数。脚本只补齐缺少的文件，已有配置会保留。切换服务时修改本机 `zzyl-mp-weixin/utils/env.js`。

在微信开发者工具中导入仓库根目录下的 [zzyl-mp-weixin](zzyl-mp-weixin/) 文件夹。该目录已包含小程序页面和组件，无需课程压缩包或 npm 构建。AppID 和开发者工具设置留在本机，AppSecret 只保存在后端。详见[配置与验证步骤](zzyl-mp-weixin/README.md)。

## 健康评估

在“入退管理 → 健康评估”中选择“发起评估”。仅使用虚构身份和已脱敏的教学报告。上传带文字的 PDF，确认后由百度千帆生成报告总结、五档风险占比、八大系统评分和异常解读。分数、护理等级和入住建议仅作教学演示，需要人工复核，不会自动办理入住。

首次启动的空库会自动创建评估表和菜单。已有库先确认已执行 12 号入住菜单脚本。在 `zzyl/` 目录启动数据库并执行[增量脚本](zzyl/sql/14-health-assessment.sql)，重新登录后应能看到“健康评估”。管理员可通过角色管理分配列表、详情和发起权限。

```sh
./dev.sh infra
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"' < sql/14-health-assessment.sql
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE" -e "SHOW TABLES LIKE \"health_assessment\"; SELECT perms FROM sys_menu WHERE perms LIKE \"nursing:healthAssessment:%\";"'
```

健康评估默认使用百度千帆 `ernie-5.5-flash-preview`。使用默认模型时，只需在本机 `zzyl/.env` 或后端进程环境中设置 `ZZYL_QIANFAN_API_KEY`。请勿向前端提供密钥或将密钥提交到仓库。

如果已有配置指定了旧模型，请删除该配置项或将值改为 `ernie-5.5-flash-preview`。修改后在 `zzyl/` 目录执行 `./dev.sh restart` 使配置生效。

| 变量 | 用途 |
| --- | --- |
| `ZZYL_QIANFAN_API_KEY` | 千帆 V2 API Key。未配置时可以启动系统、查询历史评估，发起模型调用会提示缺少配置。 |
| `ZZYL_QIANFAN_MODEL` | 可选。切换模型时填写账号已开通且支持 JSON 输出的模型 ID。若同时设置了 `baidu.qianfan.model`，后者优先。 |
| `ZZYL_QIANFAN_BASE_URL` | 默认 `https://qianfan.baidubce.com/v2/`。客户端调用该地址下的 `chat/completions`。 |

PDF 限 10 MB、50 页、32,000 个字符，需未加密且可提取文字。原件沿用项目附件配置，存入本地目录或私有 OSS。Redis 中的临时正文绑定上传人、证件号和附件，15 分钟内有效，评估成功后删除。上传前请人工去除身份信息，模型会收到报告正文。若模型超时或结果格式有误，可在有效期内重新评估。原件不会随缓存过期而删除。

## 第十章 · 自动化部署和日志排查

在 `zzyl/` 运行 `./bin/check-java.sh`，用阿里 P3C 检查各模块的 Java 源码，报告保存在 `target/p3c.xml`。首次运行从 Maven Central 下载工具并校验摘要。报告中的规约问题供人工复核，现有项目的告警不会阻止打包。若 PMD 输出数据流迭代超限，相关方法还需人工复查。也可在 IDEA 中安装 Alibaba Java Coding Guidelines，在项目上执行编码规约扫描。

按[部署说明](zzyl/deploy/README.md)运行 `./deploy/deploy.sh`，或使用 [Jenkins 流水线](Jenkinsfile)选择 `dev`、`main` 分支。部署环境使用独立的 MySQL、Redis 和附件卷，通过 [Nginx](http://127.0.0.1:18080/login) 访问。需要集中检索日志时，可启动[本机 ELK](zzyl/deploy/logging/README.md)。

## 第十一章 · 后台权限与微信小程序登录

管理端沿用若依的 RBAC。以房型删除为例，`sys_user_role` 关联用户和角色，`sys_role_menu` 关联角色和菜单，`sys_menu.perms` 提供 `elder:roomType:remove`。登录时根据启用角色计算权限，访问接口时由 `@PreAuthorize` 校验。可在[后台权限测试](zzyl/zzyl-admin/src/test/java/com/zzyl/security/AdminPermissionTest.java)查看不同角色的结果。

小程序使用独立的[安全配置](zzyl/zzyl-admin/src/main/java/com/zzyl/web/core/config/MemberSecurityConfig.java)。首页可匿名查看启用房型。点击“我的”登录后，服务端用微信登录码和手机号授权码确认身份，按 OpenID 新建家属或更新手机号，返回 `data.token` 和 `data.nickName`。参观预约页查询当天取消次数时，后端从登录身份取得会员 ID。管理账号与家属不能互用令牌。

首次部署会创建 `family_member` 和 `reservation`。已有数据库需执行[第 15 号增量脚本](zzyl/sql/15-family-member.sql)。按[后端联调说明](zzyl/miniapp.md)配置服务端微信凭证。没有微信凭证时仍能运行管理端、查看房型及执行模拟测试。

## 许可

若依上游代码的版权和 MIT 许可见[后端许可证](zzyl/LICENSE)及[前端许可证](zzyl-vue3/LICENSE)。
