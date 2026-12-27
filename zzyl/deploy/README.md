# 容器部署与 Jenkins 流水线

在受信任的单机环境中使用 Docker Compose 部署后端和管理端，由 Nginx 提供统一入口。微信小程序需要单独[导入和联调](../../zzyl-mp-weixin/README.md)。

- **本机演示**直接运行下方脚本。脚本会构建和切换应用，不会查询 GitHub Actions、执行 P3C、请求审批或写入 Jenkins 发布台账。请与 Jenkins 管理的环境分开使用。
- **受控交付**先核对 [GitHub Actions 的五项检查](#github-actions-验收)，再按 [Jenkins 交付](#jenkins-交付)配置专用节点。默认只构建，部署与回退均需人工审批。

准备 JDK 17、Maven、Node.js（CI 使用 22）、npm、Python 3.9+、Bash、tar、curl、OpenSSL 和 Docker Compose 2.24.4 或更新版本。启动 Docker，进入仓库的 `zzyl/` 目录。以下命令均从这里运行。

## 本机独立演示环境

```bash
./bin/init-env.sh --deploy
./deploy/deploy.sh
```

[初始化脚本](../bin/init-env.sh)带 `--deploy` 时只为新环境生成缺失的 `.local/deploy.env`。已有独立部署配置时，跳过初始化，先执行 `export ZZYL_ENV_FILE=/绝对路径/部署配置文件`。外部配置文件应仅允许部署用户读取，放在仓库外。需要提供 `ZZYL_DB_ROOT_PASSWORD`、`ZZYL_DB_PASSWORD`、`ZZYL_REDIS_PASSWORD`、`ZZYL_DRUID_PASSWORD` 和 `ZZYL_TOKEN_SECRET`。MySQL 首次建库后应保留对应密码。避免在日志中输出环境变量或展开后的 Compose 配置。

[部署配置](compose.yaml)支持按需接入[护理助手](../../docs/护理助手.md#后端私有配置)、千帆、OSS 和微信登录（`ZZYL_WECHAT_APP_ID`、`ZZYL_WECHAT_APP_SECRET`）。接入 Dify 时，`QIXUN_DIFY_BASEURL` 应使用 API 容器能访问的地址并保留 `/v1`。容器内的 `127.0.0.1` 指向容器自身。Dify 和 RAGFlow 需另行部署。

部署只读取 `ZZYL_ENV_FILE` 指定的独立绝对路径或 `.local/deploy.env`。脚本拒绝开发 `.env` 及其文件别名，也不继承终端导出的开发数据库配置。开发服务仍使用原来的 `.env`。

### 设备接入与超时设置

在独立部署配置中填写[设备接入参数](../iot.md#本机接入配置)和下表中需要调整的项。Jenkins 使用文件凭据 `zzyl-deploy-env`。只有 `api` 容器接收这些业务变量。首次升级前请核对配置文件中是否已有会启用云端订阅的值。需要关闭消费时显式设置 `ZZYL_IOT_AMQP_ENABLED=false`。含 `$` 或 `#` 的值建议用单引号包裹，避免被展开或截断。

| 变量 | 默认分钟数 | 生效范围 |
| --- | ---: | --- |
| `ZZYL_IOT_REPORT_TIMEOUT_MINUTES` | 15 | [设备长时间未上报](../iot.md#长时间未上报提醒)，非正值关闭检查 |
| `ZZYL_ALERT_CLAIM_MINUTES` | 10 | 新报警的接单时限，非正值关闭计时 |
| `ZZYL_ALERT_HANDLE_MINUTES` | 30 | 后续接单的处理时限，非正值关闭计时 |
| `ZZYL_CARE_GRACE_MINUTES` | 60 | [新护理任务的超时提醒](../../docs/护理执行.md)，须填正整数 |

未填写或留空时沿用默认值。先运行 `./deploy/deploy.sh config` 核对配置能否解析。基础服务就绪后，`./deploy/deploy.sh preflight` 在切换前检查四项时限是否符合 Java 整数范围和上表规则，并校验 AMQP 开关。配置有误时按提示修改对应变量，重新预检和部署。单纯重启旧容器不会加载变更。既有报警和护理任务的截止时间保持不变。预检不验证云端可用性，启用后还要核对订阅和实际入库。

本次参数映射改变了 Compose 摘要，无需数据库增量。旧摘要的发布记录不能作为当前脚本的回退目标。按[受控回退演练](#受控回退演练)建立两份兼容的成功记录后再验证回退。

### 核对部署环境

**已有部署卷**请先确认原来使用的部署配置与数据库匹配。曾复用开发配置的环境应先由维护者核对原有口令和目标卷，把必要值单独保存为部署配置，再安排凭据轮换。不要直接用随机新密码启动旧卷。

镜像内的文件权限独立于构建用户。后端 JAR 对运行组 `10001` 只读，Nginx 工作进程可读取前端资源、遍历目录。两个镜像都在构建阶段以实际读取用户检查入口文件。可在专用工作区设置 `umask 077`，执行 `build`、`images` 后复核。请保留部署配置和凭据的私有权限。

默认访问 [管理端](http://127.0.0.1:18080/login)。端口冲突时，先执行 `export ZZYL_WEB_PORT=18081`。只有 Nginx 发布本机回环端口。[代理配置](zzyl-vue.conf)将 `/prod-api/captchaImage` 转发给 `api:8081/captchaImage`，原样转发小程序的 `/member/` 路径。真机访问需要单独的 HTTPS 入口。

[部署脚本](deploy.sh)支持按阶段执行，任一阶段失败都会返回非零状态。

| 命令参数 | 行为 |
| --- | --- |
| `config` | 合并[基础服务](../compose.yaml)和[部署配置](compose.yaml)，静默检查配置 |
| `build` | Maven 清理、编译、运行测试并打包，前端执行 `npm ci` 和 `npm run build`，检查启动类和页面入口 |
| `images` | 仅用 JAR、dist 和部署文件构建 `zzyl-api`、`zzyl-web` 两个镜像。使用 gzip 压缩的 tar 流，避免 macOS 扩展文件头引起 Dockerfile 来源冲突 |
| `infra` | 首次准备独立的 MySQL 与 Redis，已有容器不重建 |
| `preflight` | 使用候选 API 的连接配置核对在役 MySQL、Redis 及库表、关键字段、索引、调度入口和菜单 |
| `snapshot` | 只读显示部署项目的 API 和 Web 容器 ID、镜像 ID、运行和健康状态，包含已经停止的容器 |
| `activate` | 再次核对后只切换 API 与 Web，等待健康并检查业务入口 |
| `up` | 本机依次执行 `infra` 和 `activate` |
| `verify`、`status`、`stop` | 分别执行访问检查、查看容器状态、停止并保留数据 |
| `all` 或省略 | 依次检查配置、构建、制作镜像、启动和验证 |

镜像构建使用本地 Docker，带版本的标签已存在时拒绝覆盖。仅默认标签 `local` 支持重复构建。Jenkins 切换应用前核对两个标签对应的镜像 ID，切换后核对实际运行的容器使用的镜像 ID。

审批前和切换前，[连接检查](preflight.py)都先核对 MySQL 和 Redis 两个容器的项目、服务、数据卷及挂载位置。两者只能连接目标项目的默认网络，且不得向宿主机发布端口。任何一项不符合要求都会在发起数据库或缓存连接前停止。请先核对卷与网络归属，保留现有数据。

通过隔离检查后，探针按照完整容器 ID，使用候选 API 的口令执行只读结构查询和 Redis 连通性检查。即使在役容器仍能使用旧配置，候选口令错误或缺失也会阻止切换。请勿打印、重定向保存或归档展开后的配置。

健康检查通过回环端口核对登录页、验证码、公开房型列表、预约接口的 HTTP 与业务双重未登录状态，以及报警 WebSocket 无票据握手被拒绝（403）。该检查不使用真实账号。已登录的告警推送还需在隔离环境中用测试账号联调。

## 部署库升级

默认项目 `zzyl-deploy` 和[回退演练项目](#在同一台机器隔离回退演练) `zzyl-deploy-verify` 各有独立网络和数据卷，与开发项目 `zzyl` 分离。MySQL 仅在空卷执行基础配置中的初始化 SQL。升级已有部署库时按[数据库升级说明](../README.md#数据库升级)应用缺少的增量 SQL，勿重放初始化。Redis、附件和日志也使用命名卷。可选的 [ELK 日志排障](logging/README.md)只读取默认部署项目的日志卷。

对旧部署库，先核对备份、缺失增量、维护时间和恢复路径。只读检查会列出缺失或不兼容对象对应的脚本名，请人工核对并按需升级，切勿把该列表直接当成执行清单。脚本不会重放初始化、修改旧库或清空数据。新增结构变更时同步维护 [结构检查](migrations.py) 里的列、索引等要求。CI 会对比新库和升级后数据库，并对 26 至 37、39 至 44 号共 18 份增量做两轮验证。

已升级到 42 的部署库请在切换前暂停护理排期和业务写入，备份并确认可恢复后，依次执行 [43 护理计划时点](../sql/43-care-plan-times.sql)、[44 护理周轮班](../sql/44-care-rotation.sql)。核对以下两项，再执行 `./deploy/deploy.sh preflight`。

- 43 只修正匹配的历史样例。预检只核对计划和项目相关列，无法判断数据脚本是否执行过。请核对维护记录与计划时点，保留自定义设置。
- 44 首次创建空的 `care_rotation`。预检核对 InnoDB、六列的类型和非空要求、保存时间默认值、主键、同日员工唯一键及两个已启用的检查约束名。若目标库已有同名表，请用 `SHOW CREATE TABLE care_rotation;` 对照脚本检查定义。重复执行建表脚本不会修复已有表，也不会重置轮班。

早期升级过的部署库还需核对 11 号入住、计费、合同的日期时间类型，17 号设备绑定时间、版本和上报唯一索引，以及 18 号楼层、房间、床位、长者四个绑定生成列及其同库外键。旧库只完成部分变更时，应由维护者核对实际定义并修复缺项。仅补同名普通列无法通过检查。

## Java 编码规约检查

在 `zzyl/` 中依次运行以下命令。第一条[扫描生产源码](../bin/check-java.sh)，第二条[用临时样例验证检查脚本](../bin/test-check-java.sh)，覆盖合规、违规和解析失败三种情况。

```bash
./bin/check-java.sh
./bin/test-check-java.sh
```

脚本首次从 Maven Central 下载阿里 P3C PMD 2.1.1，后续复用本机缓存，每次校验 SHA-256。用 JDK 17 按 Java 11 语法扫描全部 `zzyl-*/src/main/java`，不含测试源码和 `demo/`。报告写入 `target/p3c.xml`，日志按文件、行号和规则列出违规位置。要求零违规，不设历史豁免。工具或解析失败、报告缺失或损坏也会返回非零状态。

GitHub Actions 在后端打包前执行两条命令。Jenkins 的 `BUILD` 和 `DEPLOY` 在打包后、制作镜像前重新扫描生产源码，并归档生成的报告。`ROLLBACK` 核验原发布和原 CI 记录，不重新扫描或打包。

本地可用 Codex 辅助审查变更、核对业务规则和测试覆盖，按[协作规范](../AGENTS.md)记录实际验证范围。GitHub Actions 和 Jenkins 均未配置 Codex 自动审查，部署和回退由授权人员在 Jenkins 中批准。

## GitHub Actions 验收

[CI](../../.github/workflows/ci.yml) 在推送到 `dev`、`main` 或向这两个分支提交合并请求时运行，也支持手动触发。Jenkins 仅接受 `main` 推送产生的检查结果。[发布核验脚本](ci_gate.py)要求同一轮运行恰好包含以下五个任务且全部成功。增删或重命名任务时，请同步更新脚本。

| 任务 | 自动检查 |
| --- | --- |
| `Backend Tests & Build` | P3C 全量扫描与脚本自测，Maven 测试和打包 |
| `Database Integration` | 模拟 Jenkins 流程，检查交付脚本、日志过滤与看板、[合成样例](../demo/README.md)，再运行临时数据库和缓存集成测试 |
| `Frontend Tests & Build` | 安装锁定依赖，执行管理端 Node.js 测试和生产构建 |
| `WeChat Mini Program` | 检查 JavaScript 语法、页面和组件注册，模拟业务流程，并在三个额外时区复测预约选择器 |
| `AI & IoT Tests` | 运行 Python 测试，核对工作流模板、模拟设备上报、护理助手合成题与离线评测 |

微信真机、云服务和实际 Jenkins 审批仍需单独联调。

[数据库集成脚本](ci_integration.py)在 GitHub 托管运行器中创建本次专用的 MySQL 8.4 和 Redis 6，使用随机口令、临时回环端口与空库。验证全新初始化、旧数据增量重放、自定义计划时点保留、轮班唯一性与范围限制、Redis、会员持久化、[合同跨批次续签和绑定变更](../miniapp.md#合同回归)、智能手表接口、报警接单与升级、护理排期及跨班交接、预约取消返额、订单履约与账单核对。八组指定测试均须有唯一报告、实际执行且无跳过或失败。该任务不接入部署网络和凭据。请勿在本机模拟托管运行器变量或对现有数据库执行初始化。

以下检查完全使用临时目录与模拟外部调用，适合在开发机离线验证。第二条命令需事先准备 CI 中同版本、同校验值的 Groovy 3.0.25 JAR，使用 JDK 17。模拟检查覆盖流水线分支、阻断和通知调用。插件加载、脚本审批、浏览器操作与真实邮件收发需在专用 Jenkins 上验收。

```bash
python3 -B -m unittest discover -s deploy -p 'test_*.py'
java -cp /绝对路径/groovy-3.0.25.jar groovy.ui.GroovyMain deploy/test_jenkins.groovy
```

## 在同一台机器隔离回退演练

默认项目为 `zzyl-deploy`。机器上已有部署库时，请为演练使用专用节点、单独生成的部署配置、空发布目录与空闲的回环端口。不要复制已有数据库、开发配置或发布台账。首次准备前，核对演练项目名下没有旧容器或数据卷。

在准备基础服务的终端和 Jenkins 专用节点上同时设置 `ZZYL_DEPLOY_PROJECT=zzyl-deploy-verify` 和 `ZZYL_WEB_PORT=18081`。终端还需将 `ZZYL_ENV_FILE` 指向独立的绝对路径。节点则由 Jenkins 文件凭据提供相同配置。检查 `./deploy/deploy.sh config` 后，按下节准备基础服务。演练项目的 MySQL 和 Redis 无宿主机端口，数据卷和网络以 `zzyl-deploy-verify_` 开头。

审批时核对候选中的 `project`、版本和两份镜像 ID。脚本拒绝切到开发项目，也拒绝跨部署项目套用台账。旧版没有项目名的记录仅适用于默认项目。先成功交付两个版本，再回退至第一个版本，核对服务、数据卷和版本记录，最后切回第二个版本。整个过程只切换应用。

## Jenkins 交付

默认通过 HTTPS 查询 GitHub Actions。若专用节点上已经配置了只读 GitHub CLI，可在节点设置 `ZZYL_GITHUB_TRANSPORT=gh`，不设置 `ZZYL_GITHUB_READ_ID`。该模式仅向固定仓库发起 GET，客户端在本机处理登录，查询失败会终止发布。两种方式均核对完整提交号、运行轮次与五个任务，不自动切换认证方式。请勿向构建参数或控制台复制任何凭据。

1. 仅允许受信任的维护者配置任务、凭据、Replay 和节点。使用一个专用 Linux 或 macOS 节点，标签为 `zzyl-deploy`，保持单执行器、固定本机 Docker 上下文和专属工作区。不要复用开发机仓库，禁止外部 PR、开发任务与其他作业使用本节点及部署目录。
2. 安装支持[声明式流水线](https://www.jenkins.io/doc/book/pipeline/syntax/)的 Pipeline、Git、JUnit、Credentials Binding 和 Pipeline Input Step。创建 Pipeline script from SCM 任务，唯一远程为 `https://github.com/xiaoyu-TAT/qixun-care.git`（也支持 GitHub SSH），分支固定 `*/main`，加载根 [Jenkinsfile](../../Jenkinsfile)。保护 main 和流水线的变更审批。来源限制必须在 Jenkins 任务中设置，因为加载脚本发生在脚本自检之前。
3. 公开仓库可匿名读取 API。私有仓库及频繁构建应配置 GitHub 只读访问，只授予目标仓库 Contents 和 Actions 读取权限。SCM 使用只读检出凭据。API 凭据使用 Secret text，节点变量 `ZZYL_GITHUB_READ_ID` 填凭据 ID。禁止把令牌作为构建参数。可选配置 Mailer、SMTP 和 `ZZYL_FAILURE_EMAIL`，流水线未成功时尝试发送通知，失败则在构建日志提示。
4. 仅部署和回退需要下列设置。将独立环境配置保存为 [Secret file](https://www.jenkins.io/doc/pipeline/steps/credentials-binding/)，ID 为 `zzyl-deploy-env`。在节点上配置 `ZZYL_APPROVERS`，用逗号分隔有权[审批](https://www.jenkins.io/doc/pipeline/steps/pipeline-input-step/)的用户或组。Jenkins 管理员也拥有审批权。设置 `ZZYL_RELEASE_DIR` 为工作区外的专用绝对路径，事先由部署用户创建并设置权限 0700。该目录和本机镜像共同构成恢复依据，限制访问并单独备份。
5. 首次部署前由维护者在专用节点使用同一份部署配置执行 `./deploy/deploy.sh infra`，核对目标卷、备份和升级计划后执行 `./deploy/deploy.sh preflight`。已有库由维护者按增量升级。流水线不会创建基础服务、改表或删除数据卷。

| ACTION | 运行条件与结果 |
| --- | --- |
| `BUILD`（默认） | 核验当前 main 完整提交号及 CI，按该提交号再次检出，打包、执行 P3C、复核 CI 并制作两个版本镜像。记录候选清单，不绑定部署凭据 |
| `DEPLOY` | 使用本次构建号重新执行上述流程，再核对部署库、缓存与版本清单。审批后复核 CI、镜像、部署配置和最近成功版本，再切换服务、等待健康并检查业务入口 |
| `ROLLBACK` | 使用当前 main 的交付脚本和 `ROLLBACK_VERSION` 指定的成功部署记录及本机镜像。按原运行号和轮次复核 CI，核对数据库兼容性并重新审批。历史提交无需等于当前 main |

部署和回退的人工审批窗口均为 15 分钟。仅执行过 `BUILD` 的候选版本没有成功部署记录，不能作为回退目标。

构建或部署可提供预期 `TARGET_SHA`，必须与当前 main 的完整小写提交号一致。核验只接受指定仓库及其 `.github/workflows/ci.yml` 的 main 推送。按完整提交号选择[最近运行](https://docs.github.com/en/rest/actions/workflow-runs)，检查[同轮全部必要任务](https://docs.github.com/en/rest/actions/workflow-jobs)。遇到失败、跳过、取消、分支前进、重试轮次变化、无权读取或无法确认时终止。部分任务重跑可能缺少其他结果，请重跑完整工作流并重新构建。

每次运行只清理自己新建的目录。Jenkins 保留 JUnit 结果、P3C 报告和 `target/delivery/` 下的候选清单、切换结果。版本格式为 `完整提交号-构建号`。清单包含 CI 运行号及轮次、两张镜像的完整 ID、Compose 和迁移文件的联合摘要。审批人在 Jenkins 中记录。部署只用本机镜像并禁用拉取，详见 [Compose up](https://docs.docker.com/reference/cli/docker/compose/up/)。

本版[发布脚本](release.py)按 Compose 清单将 43、44 纳入联合摘要。升级前的发布记录与本版摘要不同，不能直接用本版流水线回退到升级前的镜像。跨版本恢复需按事先验证的数据库和应用恢复方案处理。

### 切换起点

审批页同时显示 `origin.json` 与 `candidate.json`。请逐项核对最近成功版本、预期镜像和实际容器。流水线在审批后重新核对台账和容器，在切换命令执行前再次核对容器。容器被重建、镜像被替换、状态变化或审批内容变动时，本次批准失效。

| 部署项目的实况 | 允许的操作 |
| --- | --- |
| 没有应用容器，发布目录无当前记录和历史记录 | 首次 `DEPLOY` |
| 两个应用都在运行且健康，镜像与当前台账及原成功记录一致 | `DEPLOY` 或 `ROLLBACK` |
| 停机、服务缺失、镜像不符、上次切换只完成一部分，或缺少当前台账 | 暂停普通部署。核对现场后，可显式选择有完整成功记录的版本发起 `ROLLBACK`，审批页会标明受控恢复 |
| 目标版本无成功记录，或发现同一服务的多个容器 | 终止切换。请维护者核对容器归属和备份，不要编造台账或删除卷 |

首次切换失败若留下应用容器且从未成功发布，请维护者先核对现场。自动化不会将这种情况视为全新环境，也不会自行覆盖旧容器。

## 受控回退演练

1. 在独立演示节点按顺序完成两次使用相同迁移及 Compose 配置的合成数据发布，记下第一版的版本号。保留两版镜像和历史记录。核对备份与恢复窗口。
2. 选择 `ROLLBACK`，`TARGET_SHA` 留空，`ROLLBACK_VERSION` 填第一版的完整版本号。在审批页核对原 SHA、CI 编号、镜像 ID 和兼容摘要。审批后核对健康检查、`result.json`、`current.json` 和实际容器镜像。确认最近成功版本已更新，原记录未被覆盖。
3. 再使用不存在的版本测试阻断。原 CI 证据过期、缺任一镜像、迁移或 Compose 内容变化、当前库缺字段等情况都应停止切换。遇到跨库版本变更，请人工评估数据库兼容性及恢复方案。
4. 使用离线模拟器验证同镜像更换容器、停机和部分切换。普通部署应阻断，恢复审批必须显示实际状态。模拟审批后容器发生变化时，确认未发出切换命令。

自动化仅切换应用镜像，数据库保持原状。失败后不会自动降级。`current.json` 表示最近一次验证成功的版本，切换中断时容器可能已经部分更新。先使用同一部署配置执行 `./deploy/deploy.sh status` 及 `./deploy/deploy.sh verify`，确认实际服务状态，再选择是否发起新的回退审批。排查日志时请先脱敏。
