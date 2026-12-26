# 容器部署与 Jenkins 流水线

在受信任的单机环境中使用 Docker Compose 部署后端和管理端，由 Nginx 提供统一入口。准备 JDK 17、Maven、Node.js、npm、Python 3.9+、Bash、tar、curl、OpenSSL 和 Docker Compose 2.24.4 或更新版本。启动 Docker，进入仓库的 `zzyl/` 目录。以下命令均从这里运行。

## 本机独立演示环境

```bash
./bin/init-env.sh --deploy
./deploy/deploy.sh
```

[初始化脚本](../bin/init-env.sh)带 `--deploy` 时只为新环境生成缺失的 `.local/deploy.env`。已有独立部署配置时，跳过初始化，先执行 `export ZZYL_ENV_FILE=/绝对路径/部署配置文件`。配置文件应仅允许部署用户读取，放在仓库外。需要提供 `ZZYL_DB_ROOT_PASSWORD`、`ZZYL_DB_PASSWORD`、`ZZYL_REDIS_PASSWORD`、`ZZYL_DRUID_PASSWORD` 和 `ZZYL_TOKEN_SECRET`。MySQL 首次建库后应保留对应密码。可按需配置千帆、OSS、`ZZYL_WECHAT_APP_ID` 和 `ZZYL_WECHAT_APP_SECRET`。避免在日志中输出环境变量或展开后的 Compose 配置。

部署只读取 `ZZYL_ENV_FILE` 指定的独立绝对路径或 `.local/deploy.env`。脚本拒绝开发 `.env` 及其文件别名，也不继承终端导出的开发数据库配置。开发服务仍使用原来的 `.env`。

**已有部署卷**请先确认原来使用的部署配置与数据库匹配。曾复用开发配置的环境应先由维护者核对原有口令和目标卷，把必要值单独保存为部署配置，再安排凭据轮换。不要直接用随机新密码启动旧卷。

默认访问 [管理端](http://127.0.0.1:18080/login)。端口冲突时，先执行 `export ZZYL_WEB_PORT=18081`。只有 Nginx 发布本机回环端口。[代理配置](zzyl-vue.conf)将 `/prod-api/captchaImage` 转发给 `api:8081/captchaImage`，原样转发小程序的 `/member/` 路径。真机访问需要单独的 HTTPS 入口。

[部署脚本](deploy.sh)支持按阶段执行，任一阶段失败都会返回非零状态。

| 命令参数 | 行为 |
| --- | --- |
| `config` | 合并[基础服务](../compose.yaml)和[部署配置](compose.yaml)，静默检查配置 |
| `build` | Maven 清理、编译、运行测试并打包，前端执行 `npm ci` 和 `npm run build`，检查启动类和页面入口 |
| `images` | 仅用 JAR、dist 和部署文件构建 `zzyl-api`、`zzyl-web` 两个镜像 |
| `infra` | 首次准备独立的 MySQL 与 Redis，已有容器不重建 |
| `preflight` | 只读核对已启动的部署库表、关键字段、索引、调度入口、菜单及 Redis |
| `activate` | 再次核对后只切换 API 与 Web，等待健康并检查业务入口 |
| `up` | 本机依次执行 `infra` 和 `activate` |
| `verify`、`status`、`stop` | 分别执行访问检查、查看容器状态、停止并保留数据 |
| `all` 或省略 | 依次检查配置、构建、制作镜像、启动和验证 |

镜像构建使用当前专用节点的本地 Docker，带版本的标签已存在时拒绝覆盖。仅本机的默认标签 `local` 支持重复构建。发布时先核对两个标签对应的镜像 ID，再核对实际运行的容器使用的镜像 ID。

健康检查通过回环端口核对登录页、验证码、公开房型列表、预约接口的 HTTP 与业务双重未登录状态，以及报警 WebSocket 无票据握手被拒绝（403）。该检查不使用真实账号。已登录的告警推送还需在隔离环境中用测试账号联调。

项目名固定为 `zzyl-deploy`，与本机开发项目 `zzyl` 的网络和数据卷分离。MySQL 仅在空卷执行基础配置中的初始化 SQL。升级已有部署库时按[数据库升级说明](../README.md#数据库升级)应用缺少的增量 SQL，勿重放初始化。Redis、附件和日志也使用命名卷。可选的 [ELK 日志排障](logging/README.md)仅读取日志卷。

对旧部署库，先核对备份、缺失增量、维护时间和恢复路径。只读检查会列出缺失或不兼容对象对应的脚本名，请人工核对并按需升级，切勿把该列表直接当成执行清单。脚本不会重放初始化、修改旧库或清空数据。新增结构变更时同步维护 [结构检查](migrations.py) 里的列、索引等要求。CI 会对比新库和升级后数据库，并对 26 号起的增量做重放验证。

## Java 编码规约检查

运行 `./bin/check-java.sh`，使用阿里 P3C 检查各模块源码。首次执行时脚本从 Maven Central 下载工具并校验摘要，随后将报告写入 `target/p3c.xml`。也可以在 IDEA 中使用 Alibaba Java Coding Guidelines 插件。

规约告警供人工复核，不会阻止打包。如果 PMD 提示数据流迭代超限，请单独检查对应方法。脚本返回非零状态时，先确认工具下载、校验和扫描是否完整。

## Jenkins 流水线

1. 使用受信任的专用节点，标签为 `zzyl-deploy`。节点需能在本机访问 Docker 和容器发布的回环端口，具备上述构建工具以及 `sha256sum` 或 `shasum`。不要让外部 PR 或其他不可信任务使用这个节点。
2. 安装 Pipeline、Git、JUnit、Credentials Binding 等插件。创建使用 Git 的 “Pipeline script from SCM” 任务，远程名为 `origin`，选用受信任的 `main` 加载仓库根 [Jenkinsfile](../../Jenkinsfile)，保留可拉取两个分支的默认 refspec。私有仓库在 SCM 中选择只读凭据。
3. 将独立部署配置保存为 Jenkins 的 Secret file，ID 为 `zzyl-deploy-env`。流水线仅在部署阶段绑定此文件。可选装 Mailer、配置 SMTP，并在节点设置 `ZZYL_FAILURE_EMAIL` 接收失败通知。
4. 选择 `dev` 或 `main` 构建。默认只执行构建、测试、[Java 规约检查](../bin/check-java.sh)和镜像制作。JUnit 结果与 `zzyl/target/p3c.xml` 可在构建详情查看。选中 `DEPLOY` 才会更新此节点的演示环境，两条分支共用这一环境。

## 恢复上一个版本

Jenkins 镜像标签为提交号前 12 位加构建号。本机默认标签为 `local`，要保留版本可在构建前设置唯一的 `ZZYL_RELEASE`。用 `docker image ls zzyl-api` 和 `docker image ls zzyl-web` 确认两张旧镜像仍在同一节点。使用与部署时相同的配置文件和端口，先核对数据库兼容性，再执行以下命令。

```bash
ZZYL_RELEASE=旧版本标签 ./deploy/deploy.sh up
./deploy/deploy.sh status
```

切换应用镜像不会回滚数据库。回退到不支持小程序的版本时使用该版本对应的验证脚本。若启动失败，先用 `./deploy/deploy.sh status` 确认异常服务，再在本机查看 `docker logs --tail=60 zzyl-deploy-api-1`。日志可能含业务数据，分享前请脱敏。
