# 栖巡照护管理平台后端

后端基于 [RuoYi-Vue 3.8.9](https://github.com/yangzongzhuan/RuoYi-Vue/tree/v3.8.9) 和 Spring Boot 2.5.15。`zzyl-admin` 加载[护理业务模块](zzyl-nursing-platform/)，为[管理端](../zzyl-vue3/README.md)和[微信小程序](../zzyl-mp-weixin/README.md)提供入住、护理排期、预约、订单、健康评估和设备报警等接口。员工与家属使用不同的登录身份和授权范围。

[本地运行](#本地运行) · [IDEA 调试](#在-idea-中调试) · [规约与测试](#java-编码规约与测试) · [数据库升级](#数据库升级) · [护理工作台](#配置护理工作台) · [健康评估](#健康评估) · [微信登录](miniapp.md) · [智能监测](iot.md) · [部署](deploy/README.md)

## 本地运行

按照[快速启动](../README.md#快速启动)准备环境。以下命令均在 `zzyl/` 下执行。**已有数据库先核对[升级顺序](#数据库升级)**，确认备份可恢复后再补齐缺少的增量。启动脚本不会自动升级旧库。

在 macOS 上，打开 Docker Desktop，双击[启动栖巡.command](bin/启动栖巡.command) 即可启动服务并打开[登录页](http://127.0.0.1:5173/login)。结束时双击[停止栖巡.command](bin/停止栖巡.command)，MySQL 数据和上传文件会保留。

也可以在终端检查当前状态后启动服务。

```sh
./dev.sh status
./dev.sh start
```

初始管理员为 `admin`，请使用若依示例数据中的初始密码，验证码填写图片中的计算结果。登录后可先打开[床位预览](http://127.0.0.1:5173/liveIn/floor)，新库默认提供两层楼、四间房和六张床。

| 命令 | 用途 |
| --- | --- |
| `./dev.sh start` | 启动容器，按需安装前端依赖，打包并运行后端，启动 Vite，检查验证码接口 |
| `./dev.sh status` | 查看脚本管理的进程和容器状态 |
| `./dev.sh restart` | 重新打包 Java 代码并重启前后端，Vue 页面日常编辑由 Vite 热更新 |
| `./dev.sh stop` | 关闭脚本启动的前后端和本项目容器 |
| `./dev.sh infra` | 只启动 MySQL 和 Redis，适合在 IDE 中调试 |

脚本从 `.local/zzyl-admin.jar` 启动后端。开发时可以单独运行 `mvn package`，构建产物不会覆盖正在运行的副本。需要加载新代码时执行 `./dev.sh restart`。

## 接口错误提示与排查

验证码不显示时，先查看[开发代理的验证码接口](http://127.0.0.1:5173/dev-api/captchaImage)。业务码 `code=200` 且 `captchaEnabled=true` 时应包含 `uuid` 和可显示的 `img`。若开关为 `false`，页面不需要验证码。排查时只记录时间、操作、业务码和提示，勿转发验证码内容、令牌或请求正文。

| 场景 | 处理方式 |
| --- | --- |
| 验证码图片生成失败 | JPEG 编码失败返回 `code=500` 和「验证码生成失败，请刷新页面重试。」本次不写验证码缓存。持续失败时检查后端日志及 Redis 状态。 |
| 登录或注册失败 | 验证码错误或失效时响应附带 `captchaEnabled=true`，页面据此显示验证码并重新获取图片。账号锁定时按照提示等待。认证服务异常时稍后重试，仍失败请联系管理员。 |
| 单文件与多文件上传 | 按提示核对文件类型、大小和文件名。上传服务故障时稍后重试，勿在错误提示中拼接原文件名或存储路径。 |
| 导入用户 | 按导入数据的顺序核对失败项，序号从 1 开始，不含表头。部分成功时先核对已导入记录，只重试失败项。 |
| 导入表结构 | 创建表后导入失败时先确认表是否已存在，避免重复建表。 |

登录、操作与调度日志的查询和导出会隐藏历史失败消息中的异常原文。操作和调度详情也使用相同处理。历史记录保留在原库，无需执行 SQL。此前导出的文件仍保留原内容，分享前请先核对并脱敏。

开发时仅向客户端返回本地定义的业务提示。保留接口原有的业务码和成功字段，区分登录过期与权限不足。未知异常由[全局异常处理器](zzyl-framework/src/main/java/com/zzyl/framework/web/exception/GlobalExceptionHandler.java)或对应模块的处理器转换。禁止将依赖返回内容、异常原文或堆栈拼入 `ServiceException`、批量回执和可查询日志。用合成异常覆盖响应、日志和导出，运行下方的后端测试。

## 在 IDEA 中调试

1. 在 IDEA 中打开本目录 `zzyl`，加载根 [pom.xml](pom.xml) 里的 Maven 项目。项目 SDK 和 Maven 运行时选择 JDK 17。编译目标保持 Java 11。
2. 如已一键启动，先执行 `./dev.sh stop` 以释放端口，再执行 `./dev.sh infra`。
3. 运行或调试 [com.zzyl.RuoYiApplication](zzyl-admin/src/main/java/com/zzyl/RuoYiApplication.java)。使用 `zzyl-admin` 的类路径，将工作目录设为根 `pom.xml` 所在目录。这样 Spring 可以读取本机的 `.env`。
4. 按[管理端开发说明](../zzyl-vue3/README.md#本地开发)在同级目录 `zzyl-vue3/` 启动 Vite，打开[管理端](http://127.0.0.1:5173/login)。
5. 调试结束后在 IDEA 和终端里停止手动启动的进程，再用 `./dev.sh stop` 停止容器。

## Java 编码规约与测试

使用 JDK 17，编译目标为 Java 11。提交前可按 [GitHub Actions 后端任务](../.github/workflows/ci.yml)的顺序执行以下检查。规约脚本还需要 Python 3，首次运行会从 Maven Central 下载并校验 P3C 工具。

```sh
./bin/check-java.sh &&
  ./bin/test-check-java.sh &&
  mvn -B -ntp -pl zzyl-admin -am clean package
```

- [规约检查](bin/check-java.sh)扫描所有 `zzyl-*/src/main/java` 目录。任意一条违规、源码解析失败或报告损坏都会中止上述命令。日志列出违规文件、行号和规则，按提示修复后重新运行。
- [门禁自测](bin/test-check-java.sh)在临时目录中验证合规样例通过、缺少大括号和语法错误被拦截。它复用第一步下载的工具。
- 本地报告在 `target/p3c.xml`。`clean` 会清除该目录，打包后需要报告时可再次运行第一条命令。PR 的 **Checks → Backend Tests & Build** 可查看检查日志，Jenkins 在打包后复扫并归档 XML。详见[持续集成与版本交付](../README.md#持续集成)。
- 单独执行 `mvn package` 或 `./dev.sh start` 不会触发 P3C。默认 Maven 测试跳过需要运行中 Redis 的用例，见[Redis 集成测试](#redis-集成测试)。CI 的数据库任务在独立 MySQL 和 Redis 实例中验证持久化、并发和缓存行为。

## 连接信息

| 服务 | 本机地址 | 说明 |
| --- | --- | --- |
| Vue 3.4.31 | [登录页](http://127.0.0.1:5173/login) | Vite 5、Element Plus、Pinia，开发代理会移除 `/dev-api` 前缀 |
| Spring Boot 2.5.15 | [后端首页](http://127.0.0.1:8081/) | JDK 17 运行，Maven 以 Java 11 为编译目标 |
| Knife4j 3.0.3 | [直接访问后端](http://127.0.0.1:8081/doc.html) · [经 Vite 访问](http://127.0.0.1:5173/dev-api/doc.html) | 管理端入口为“系统工具 → 系统接口”，保留 [Swagger UI](http://127.0.0.1:5173/dev-api/swagger-ui/index.html) |
| MySQL 8.4 | `127.0.0.1:13307` | 库名和用户名均为 `zzyl`，密码见 `.env` 的 `ZZYL_DB_PASSWORD` |
| Redis 6 | `127.0.0.1:16380` | DB 0，密码见 `ZZYL_REDIS_PASSWORD` |
| Druid | [数据源监控](http://127.0.0.1:5173/dev-api/druid/login.html) | 用户名 `zzyl`，密码见 `ZZYL_DRUID_PASSWORD` |

若端口已占用，先停止本项目，再在同一个终端中用环境变量指定端口，例如 `ZZYL_API_PORT=8082 VITE_PORT=5174 ./dev.sh start`。一键启动会同步设置前端代理。单独运行 Vite 时见[前端配置说明](../zzyl-vue3/README.md)。

### 在 Knife4j 中查看护理接口

1. 在 IDEA 重新加载 Maven 项目并启动后端。只查看文档时可直接打开 [Knife4j](http://127.0.0.1:8081/doc.html)。通过管理端访问还需要启动前端。
2. 展开“护理项目管理”，选择“分页查询护理项目列表”。`pageNum` 和 `pageSize` 控制分页，`rows` 是本页记录，`total` 是匹配总数。详情接口的单条记录在 `data` 中。
3. 在线调试业务接口前，先正常登录，再在 Knife4j 的 Authorize 中为 `Authorization` 设置本次登录的 `Bearer <令牌>`。仍需具备相应业务权限。结束后清除授权，避免在导出文件和截图中保留令牌。

[SwaggerConfig](zzyl-admin/src/main/java/com/zzyl/web/core/config/SwaggerConfig.java) 只收录带 `@ApiOperation` 的接口。直连后端使用 `/nursing/project/list`，开发代理通过 `X-Forwarded-Prefix` 告知文档加上 `/dev-api`。新增接口可参照 [护理项目控制器](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/controller/NursingProjectController.java)。

## 项目结构和数据

- `zzyl-admin` 是启动入口，包含控制器和 [Spring 配置](zzyl-admin/src/main/resources/application.yml)。[数据库配置](zzyl-admin/src/main/resources/application-druid.yml) 使用本机独立账号。
- `zzyl-common` 提供公共类，`zzyl-framework` 负责框架配置与鉴权，`zzyl-system` 提供系统业务和 MyBatis 映射。
- `zzyl-generator` 的默认包为 `com.zzyl.nursing`，模块名为 `nursing`。生成器支持 Lombok、Swagger 注解和 MyBatis-Plus 3.5.2。新导入的 `int`、`tinyint` 默认使用 `Integer`，`int unsigned` 和 `bigint` 使用 `Long`。
- 生成器将 `date` 映射为 `LocalDate`，将表示一天内时刻的 `time` 映射为 `LocalTime`，将 `datetime` 和 `timestamp` 映射为 `LocalDateTime`。例如生日只选日期，探访时刻只选时分秒。若用 `time` 存储负时长或超过一天的时长，请另行处理。已有配置和基类的 `Date` 字段仍可使用，已导入的表可在生成器的字段信息中核对 Java 类型后预览。
- 护理项目、计划和等级的主表写入由 [MyMetaObjectHandler](zzyl-framework/src/main/java/com/zzyl/framework/interceptor/MyMetaObjectHandler.java) 填充登录用户编号和操作时间。列表沿用 XML 和 PageHelper，关联查询、事务与缓存失效逻辑保留。`zzyl-quartz` 提供定时任务。
- 执行 `mvn package` 可生成 `zzyl-admin/target/zzyl-admin.jar`。前端产物见[管理端构建说明](../zzyl-vue3/README.md#构建)。
- [Compose 配置](compose.yaml)使用独立的 MySQL 数据卷 `zzyl_mysql-data`。空卷首次启动时会依次导入[系统表](sql/ry_20240629.sql)、[Quartz 表](sql/quartz.sql)和[业务脚本](#数据库升级)。**前两份 SQL 包含删表语句，已有数据的库不要重复导入。**
- `.env` 首次启动自动生成，已在 Git 中忽略。请保留这份文件与对应的数据卷，勿分享或提交。示例账号仅供本机开发。
- 控制台日志在 `.local/backend.log` 和 `.local/frontend.log`，应用日志在 `.local/logs/`。
- [业务附件](#附件与阿里云-oss)默认保存在 `.local/attachments/`（`ZZYL_ATTACH_DIR`），富文本内嵌图片等原有上传文件使用 `.local/uploads/`（`ZZYL_UPLOAD_DIR`）。本机备份时请核对两个目录。

## 权限管理

管理端通过角色分配菜单和按钮权限。以删除房型为例，`sys_user_role` 关联用户与角色，`sys_role_menu` 关联角色与菜单，`sys_menu.perms` 提供 `elder:roomType:remove`。登录时系统根据启用的角色加载权限，调用接口时由 `@PreAuthorize` 校验。不同角色的预期结果见[后台权限测试](zzyl-admin/src/test/java/com/zzyl/security/AdminPermissionTest.java)。

小程序使用[独立的安全配置](zzyl-admin/src/main/java/com/zzyl/web/core/config/MemberSecurityConfig.java)。管理端与家属端的令牌不能互用。房型浏览允许匿名访问，查询当天取消次数时后端从登录身份取得会员 ID。详见[微信登录配置](miniapp.md)。

## 附件与阿里云 OSS

业务表只保存相对引用。未启用 OSS 时附件存放在 `.local/attachments/`，通过登录后的 `/common/attachments/` 接口取回。旧的 `/profile/upload/` 图片继续可读。富文本编辑器中的内嵌图片仍走原来的本地图片路径。

启用云存储时，在本机 `.env` 设置 `ZZYL_OSS_ENABLED=true`、`ZZYL_OSS_BUCKET`、`ZZYL_OSS_REGION`、`ZZYL_OSS_ENDPOINT`（对应地域的 HTTPS 服务域名）以及 `ZZYL_OSS_ENV`（默认 `dev`）。在启动后端的进程环境中提供 `OSS_ACCESS_KEY_ID` 和 `OSS_ACCESS_KEY_SECRET`，再运行 `./dev.sh restart`。从 IDEA 启动时也要让运行配置能读取这两个环境变量。密钥不要写入源码、前端或可提交的运行配置。

[zzyl-oss](zzyl-oss/) 使用私有对象。对象名形如 `zzyl/dev/nursing-project/2026/12/<随机标识>.png`。业务目录包括 `nursing-project`、`room-type`、`elder-photo`、`identity`、`invoice`、`contract` 和 `health-report`。每个环境要保持桶和前缀稳定。启用 OSS 后仍可访问原有本地附件。云端上传失败会提示错误，不会把失败的路径写入业务数据。

验证时在护理项目中上传一张护理项目配图，保存后刷新并重新打开修改弹窗，检查列表和表单都能显示图片。移除表单引用不会自动删除已上传的文件。

## 数据库升级

若需要在开发库扩充演示内容，请先核对本节迁移，使用包含离线样例识别的后端，再按[合成演示数据](demo/README.md)预览和导入。合成记录只用于开发演示，不会随空库初始化或生产部署自动写入。

**首次启动空库时，[Compose](compose.yaml) 按顺序执行 01 至 20、24 至 37、39 至 44 号共 40 份脚本，创建 65 张表。** 已有库请先备份，从下表中找出缺少的脚本并按编号执行。系统表和 Quartz 初始化脚本包含删表语句，请勿在已有库中重复执行。

| 顺序 | 脚本 | 升级后检查 |
| --- | --- | --- |
| 03–07 | [护理项目](sql/03-nursing-project.sql) · [项目菜单](sql/04-nursing-project-menu.sql) · [计划与等级](sql/05-nursing-plan-level.sql) · [计划与等级菜单](sql/06-nursing-plan-level-menu.sql) · [字典](sql/07-nursing-dictionaries.sql) | “服务管理”下有护理项目、计划、等级三个菜单 |
| 08–10 | [房间与入住表](sql/08-residence.sql) · [可选示例数据](sql/09-residence-starter.sql) · [在住管理菜单](sql/10-facility-menu.sql) | 可打开房型设置和床位预览 |
| 11–12 | [入住和费用时间](sql/11-residence-time.sql) · [入住办理菜单](sql/12-check-in-menu.sql) | “入退管理”下有入住办理入口 |
| 13 | [合同调度任务](sql/13-contract-jobs.sql) | 重启后在定时任务列表查看合同任务 |
| 14 | [健康评估](sql/14-health-assessment.sql) | 已有 `health_assessment` 表和评估菜单，依赖 12 的父菜单 |
| 15 | [家属与预约](sql/15-family-member.sql) | 已有 `family_member`、`reservation` 两张表 |
| 16–20 | [智能监测与家属健康数据](iot.md#启动与数据库) | 设备管理、历史上报、智能床位、报警和会员绑定 |
| 21 | [家属手机号允许为空](sql/21-member-phone-optional.sql) | 仅旧版家属表需要，按[会员升级说明](miniapp.md#数据库准备)核对 `family_member.phone` 允许为空 |
| 22 | [本机房型与服务目录](sql/22-care-catalog.sql) | 可选，在 09 之后按[本机图片导入](#本机图片导入)执行，需要本机素材 |
| 23 | [入住发票引用](sql/23-check-in-invoice.sql) | 旧库在启动新后端前执行，检查 `check_in_config.invoice_image` 允许为空。新库已包含在 08 中，不依赖 22 |
| 24 | [栖巡机构资料](sql/24-qixun-display.sql) | 旧库可选。备份后执行，核对机构、岗位、公告及护理调度心跳名称。按原始值匹配，更新未修改的默认账号显示名和备注，保留自定义内容，不变更登录名、权限、任务状态或入住记录。新库无需手动执行 |
| 25 | [护理助手菜单](sql/25-assistant-menu.sql) | 在护理目录下建立聊天入口与三项独立业务权限，普通员工需管理员授权 |
| 26 | [探访预约](sql/26-assistant-reservation.sql) | 在 08 和 15 后补充预约的老人、访客、探访时间与状态，保留取消记录。详见[护理助手配置](../docs/护理助手.md) |
| 27 | [设备上报超时](sql/27-iot-report-time.sql) | 依赖 19。在启动新后端前执行，核对 `device_data.create_time` 为 `DATETIME(3)`，默认值为 `CURRENT_TIMESTAMP(3)`，`create_time_precision` 默认值为 3。`alert_data.report_check_in_id` 允许为空，`uk_alert_period` 的第 7 项按入住去重。变更精度和唯一索引可能重建表，大表请预留维护时间和磁盘空间。详见[长时间未上报提醒](iot.md#长时间未上报提醒) |
| 28 | [报警接单](sql/28-alert-claim.sql) | 27 之后执行，核对 `alert_data.claimed_by`、`claimed_at` 均可为空。历史完成记录保留原值。先升级数据库，再同步更新后端和管理端，避免旧服务继续直接完成未接单的报警。详见[接单与完成](iot.md#接单与完成)。 |
| 29 | [报警响应与通知](sql/29-alert-response.sql) | 在 28 后、更新后端前执行。仅新报警写入接单时限，历史记录不回填。 |
| 30 | [参观与探访预约](sql/30-reservation-slots.sql) | 在 20 和 26 后执行。核对时段、入住编号、预约菜单和按钮权限，旧记录不补写入住。详见[预约服务](../docs/预约服务.md)。 |
| 31 | [护理执行](sql/31-care-tasks.sql) | 在 08 后执行。任务按入住、护理项目和计划时间唯一，执行备注限员工使用。 |
| 32 | [护理工作台](sql/32-care-workbench.sql) | 在 19 和 31 后执行。核对工作台菜单、岗位权限和 `careTaskJob.run` 作业。主管权限需单独授予。 |
| 33 | [护理订单与账单](sql/33-care-orders.sql) | 在 03、08、15 和 20 后执行。核对下单请求和成账的唯一索引。账单仅作费用核对，不接入支付。 |
| 34 | [照护分析](sql/34-assistant-insights.sql) | 在 32 后执行。查阅、生成摘要和全院运营分别授权。普通角色不会自动获得权限。 |
| 35 | [报警提醒投递](sql/35-alert-delivery.sql) | 在 29 后、更新后端前执行。只记录报警编号、原接收人、投递状态和重试时间，不保存医疗或设备内容。 |
| 36 | [完整入住资料权限](sql/36-check-in-privacy.sql) | 在 12 后执行。详情默认脱敏，确需核对原件的岗位另授 `nursing:checkIn:sensitive`，重放脚本不会自动授权。 |
| 37 | [入住生命周期](sql/37-stay-lifecycle.sql) | 新增续签、换床和退住历史，调整原装合同生效任务，保留定制频率和暂停状态。 |
| 39 | [报警交班](sql/39-alert-duty.sql) | 在 35 后执行。交接版本参与投递去重，完成后核对旧的三列唯一键已移除。主管转派权限单独授予。 |
| 40 | [订单服务](sql/40-order-service.sql) | 在 33 后执行。停写后更新状态约束及服务、评价字段。旧订单保留原状态，开始和中止权限按岗位授予。 |
| 41 | [长者档案](sql/41-resident-archive.sql) | 增加菜单和索引。档案各栏目还要满足原业务的权限与可见范围。 |
| 42 | [助手查询](sql/42-assistant-tools.sql) | 护理、报警和合同查询分别授权，并保留对应业务的数据范围。 |
| 43 | [护理计划时点](sql/43-care-plan-times.sql) | 仅修正与旧版示例完全匹配的计划明细。核对周期、频次和执行时间，保留自定义明细。没有匹配记录时可以不产生变更。 |
| 44 | [护理周轮班](sql/44-care-rotation.sql) | 新增空表 `care_rotation`，沿用 31 的固定分工和 32 的查看、管理权限。不会预填员工、修改已生成任务或重置交班记录。 |

升级前先备份并验证恢复方案，在维护窗口暂停业务写入和护理排期，按上表补齐增量后再更新应用。从 36 升级依次执行 37、39、40、41、42、43、44，排期优化无需 38 号脚本。**已到 42 的库只需依次执行 43、44。** 既有库禁止重跑全量初始化。部署预检只读，不代执行升级。

- 43 只改数据。核对维护记录和护理计划预览，已自定义但仍缺少明确时点的明细由负责人确认后再修改。在新库初始化后另行导入旧版 22 目录时，也要核对导入流程是否已执行 43，遗漏时在导入后补执行。
- 在目标库运行 `SHOW CREATE TABLE care_rotation;`，核对主键 `(shift_no, base_user_id, day_no)`、唯一键 `uk_rotation_day(day_no, user_id)` 和两项启用的检查约束。班次为 0、1、2，周一至周日为 1 至 7。首次建表且尚未配置时，`SELECT COUNT(*) FROM care_rotation;` 应返回 0。重放 44 会保留已有轮班。
- 部署新版后，在护理工作台核对固定分工与后续新任务的轮班安排。按升级前状态恢复排期，保留原定制任务时，请核对合同激活与护理扫描频率是否匹配。

本机开发库可在数据库客户端执行对应文件，或通过 Compose 导入。以下示例为已升级到 13 的开发库添加健康评估，并查询表名和三项菜单权限。

```sh
./dev.sh infra
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"' < sql/14-health-assessment.sql
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE" -e "SHOW TABLES LIKE \"health_assessment\"; SELECT perms FROM sys_menu WHERE perms LIKE \"nursing:healthAssessment:%\";"'
```

[容器部署](deploy/README.md)使用独立数据库。升级部署库时参照[部署库导入示例](miniapp.md#数据库准备)选择目标容器。完成升级后重启对应后端并重新登录，刷新菜单和字典。

## 护理业务数据库

在“服务管理”里先添加护理项目，再把项目编排为护理计划，最后为等级绑定计划并设置费用。三个状态字典分别为 `nursing_project_status`、`nursing_plan_status`、`nursing_level_status`，其中 `1` 表示启用，`0` 表示禁用。普通角色修改记录需要同时具备查询和修改权限。

| 页面 | 数据表 | 验证方法 |
| --- | --- | --- |
| [护理项目](http://127.0.0.1:5173/nursing/project) | `nursing_project` | 新增服务、上传图片、按名称和状态查询 |
| [护理计划](http://127.0.0.1:5173/nursing/plan) | `nursing_plan`、`nursing_project_plan` | 选择多个项目，保存后再次编辑，检查时间、周期和频次 |
| [护理等级](http://127.0.0.1:5173/nursing/level) | `nursing_level` | 选择计划并保存费用，再新增等级时同一计划不可重复绑定 |

同一计划里的项目只选一次，多次执行用频次和执行时间表示。修改计划时，省略 `projectPlans` 会保留关联，传入空数组会清空关联。旧客户端仍可传 `nursingProjectPlanList`。删除已绑定的数据前，先修改或删除对应等级，再解除计划中的项目关联。删除计划会同时删除它的明细，保留项目本身。

### 配置护理工作台

旧库先按[数据库升级](#数据库升级)核对表结构和菜单权限。即使只用固定分工，排期也需要 44 号脚本创建的 `care_rotation` 表。进入「服务管理 → [护理工作台](http://127.0.0.1:5173/nursing/arrange)」后，按下表排查。

| 现象 | 检查与处理 |
| --- | --- |
| 看不到全员任务或分工入口 | 主管需同时具备 `nursing:care:list` 和 `nursing:care:manage`。核对[工作台菜单和授权](sql/32-care-workbench.sql)，更新权限后重新登录。 |
| 任务清单为空或项目被跳过 | 新库需先办理有效入住。确认床位、入住与合同有效，等级、计划及项目已启用。检查[执行时点](../docs/护理计划时点.md)与频次是否一致，保存计划后由主管补排今日任务。 |
| 分配时提示「暂无可选护理员」 | 在系统管理中核对员工账号已启用、拥有启用的「护理员」角色（`iot_nurse`），并同时具有 `nursing:care:list`、`nursing:care:execute` 两项权限。仅设置岗位名称不能满足[候选人条件](zzyl-nursing-platform/src/main/resources/mapper/nursing/CareTaskMapper.xml)。 |
| 后续任务仍待分配 | 分配时勾选「同时设为…默认负责人」，为本次入住按班次保存分工。需要替班时，在「值班与轮班」中设置原岗和每天的值班人，保存整周。核对实际值班人的账号及执行权限。 |

排期按上海时间计算，班次从 00:00、08:00、16:00 开始。修改分工或周轮班只影响后续新生成的任务，已有任务需要单独分配或转派。详见[排期、轮班与交接规则](../docs/护理执行.md)。运行 `mvn -pl zzyl-nursing-platform -am test` 可检查护理模块及其依赖。

## 房型、床位和入住数据

房间通过房型 ID 关联价格。入住记录关联床位和护理等级，费用配置和合同通过入住 ID 关联。`bed.bed_status = 0` 表示空闲，`check_in.status = 0` 表示尚未退住。判定当前在住还需核对合同、时间和床位等条件，详见[入住状态计算](zzyl-nursing-platform/src/main/resources/mapper/nursing/CheckInMapper.xml)。

09 脚本只在对应的一组表全部为空时插入数据。设施示例包含两层楼、四间房和六张床，护理示例包含两个项目、一份计划和一个等级。不会插入老人、家属、合同或入住记录。已有部分数据时，请在管理端补全对应配置。

进入 [房型设置](http://127.0.0.1:5173/liveIn/houseSet) 和 [床位预览](http://127.0.0.1:5173/liveIn/floor)。先建立启用的房型，再依次添加楼层、房间、床位。停用房型后，空床不再出现在入住选择器里。已有住户仍可在床位预览中查看。

11 脚本将原先只记录日期的入住及费用字段扩展到秒。旧值保留为当日零点。新库由 08 直接使用日期时间字段，11 会跳过这些列。

在[入住办理](http://127.0.0.1:5173/enterQuit/checkIn)中，列表默认显示「已登记（未退住）」，包含预留和到期待办等记录。只看有效入住时选择「当前在住」。可以按姓名或完整身份证号查询，列表中的证件号脱敏显示。续签、换床和退住操作见[入住生命周期](../docs/入住生命周期.md)。

本地验证请使用合成资料和不含个人信息的附件。配置一个已启用的等级和一张可入住的空床后，即可发起申请。合同编号按 HT、十四位时间、四位秒内序号组成。五张表在同一事务内写入，文件上传在办理前完成。

普通角色按岗位分配列表、发起、详情和查看完整入住资料四项权限。只有具备详情权限时，列表才查询头像。入住详情和床位预览默认隐藏证件、出生日期、具体地址、联系方式和家属全名。同时获得详情和完整资料两项权限后，员工可主动核对原件。查看完整资料会产生操作审计，审计不保存资料正文。签约后仍可在普通详情核对收费和合同期限。

管理端通过 `POST /nursing/checkIn/search` 的请求体传递 `scope`、`elderName` 和 `idNumber`，分页参数保留在查询串。页面默认传 `OPEN`，选择「当前在住」时传 `ACTIVE`。旧版 GET 查询只返回当前在住记录，调用方应迁移到 POST，避免在地址和访问日志中留下证件号。完整资料通过 `GET /nursing/checkIn/detail/{id}/sensitive` 按需读取，核对后点击“隐藏完整资料”即可回到脱敏视图。

### 本机图片导入

如需丰富 09 生成的开发库，请先备份数据库。在 `../Picture/09_素材/` 下按[准备脚本](bin/prepare-care.py)中的名称准备图片。

| 用途 | 相对素材目录的路径 |
| --- | --- |
| 房型图片（必需） | `房型图片/<房型名>@2x.png` |
| 护理项目图片（必需） | `服务项目图片/<项目名>@2x.png` |
| [小程序详情大图](miniapp.md#访客浏览护理服务)（可选） | `素材图片（执行记录+身份证+发票）/执行记录/执行-<项目名>@4x.jpg`，缺少时沿用项目列表图 |

在 `zzyl/` 使用 Python 3.9 及以上版本运行脚本。脚本将图片归档到本地附件目录。如已自定义 `ZZYL_ATTACH_DIR`，请先将其导出为与后端一致的目录。

```sh
./dev.sh status
python3 bin/prepare-care.py > .local/care-catalog.sql &&
  docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"' < .local/care-catalog.sql
```

准备脚本生成图片映射，并将 [43 号时点修正](sql/43-care-plan-times.sql)合入 [22 号目录导入](sql/22-care-catalog.sql)的事务，只修正本批新增计划。直接执行 22 会缺少图片映射。已有定价、已上传的图片及住户资料会保留。默认命令不会导入住户、证件、合同或发票。图片和生成的 SQL 均留在本机。

在原始 09 数据上执行后，应有 10 种房型、12 个护理项目、12 间房、23 张床、6 份计划和 6 个等级。复查房型设置、护理项目和小程序首页。若选项仍是旧值，等待最多 5 分钟再刷新，或在本机清除对应的选项和房价缓存。

```sh
docker compose exec -T redis redis-cli DEL zzyl:nursingProject:all zzyl:nursingPlan:all zzyl:nursingLevel:all zzyl:room:price
```

#### 本机入住附件

新库的 08 号脚本已包含发票字段，旧库请按[数据库升级](#数据库升级)核对 23 号增量。确认开发库中已有在住记录和生效合同。核对完整资料时，基本信息按人像面、国徽面显示证件，入住配置显示本次入住的发票。读取证件、合同或发票需要详情和完整资料两项权限。发起入住时，上传人可在 30 分钟内预览本人刚上传的证件或合同。发票不提供通用上传入口。无附件时隐藏对应项。

仅使用开发库的虚构档案和配套素材。在 `.local/check-in.txt` 每行写一个素材序号、一个空格和对应合同编号（HT 加 18 位数字）。序号按“身份证背面”文件名的数字填写，对应同号“票据详情”，所有人共用无序号的国徽面。请按档案核对编号，避免按列表顺序分配。

```sh
umask 077
python3 bin/prepare-care.py --check-in .local/check-in.txt > .local/check-in.sql &&
  docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"' < .local/check-in.sql
```

此命令只补充在住记录中为空的证件和发票引用，缺少同号发票时保留空值。它不会调整费用、合同状态或创建缴费记录。请在入住办理和床位预览中打开同一份入住详情，检查图片与档案的对应关系。对应表、生成的 SQL 和附件均留在本机。

## 护理项目查询与代码生成

1. 打开 [护理项目](http://127.0.0.1:5173/nursing/project)，输入名称后点击搜索。[页面](../zzyl-vue3/src/views/nursing/project/index.vue) 把名称和页码交给 [listProject](../zzyl-vue3/src/api/nursing/project.js)。Vite 去掉 `/dev-api`，将请求转发给 `GET /nursing/project/list`。
2. [控制器](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/controller/NursingProjectController.java) 检查 `nursing:project:list` 权限并调用 `startPage()`。服务调用 [MyBatis 映射](zzyl-nursing-platform/src/main/resources/mapper/nursing/NursingProjectMapper.xml)，按名称模糊查询，按排序号和编号排序。
3. 列表返回 `rows` 和 `total`。点击修改会按编号请求详情，表单从 `data` 读取记录。提交时由后端记录操作人。

详情接口使用 [`ApiResult<T>`](zzyl-common/src/main/java/com/zzyl/common/core/domain/ApiResult.java) 封装业务码、消息和可选的 `data`。旧 Java 代码引用 `com.zzyl.common.core.domain.R` 时，需同步更新导入和类型名。HTTP 客户端仍按原字段读取。[控制器模板](zzyl-generator/src/main/resources/vm/java/controller.java.vm)遇到同名实体 `ApiResult` 时使用响应类的全限定名，[模板测试](zzyl-generator/src/test/java/com/zzyl/generator/util/GeneratorTemplateTest.java)会实际编译生成的 Java 源码。

生成护理业务代码时，选择 `com.zzyl.nursing` 包、`nursing` 模块和 Vue 3 Element Plus 模板。护理项目和等级使用单表模板。计划使用主子表模板，先导入 `nursing_project_plan`，再将其设为 `nursing_plan` 的子表，关联字段为 `plan_id`。新库只初始化运行所需的数据，生成器的配置记录可在“系统工具 → 代码生成”中自行导入。再次生成时选择下载压缩包，对比后合入，保留手写校验、关联处理及权限配置。

## 合同定时任务

后端在启动时读取任务表。完成 13、37 号脚本升级后，开发环境需执行 `./dev.sh restart`。进入 [系统监控 → 定时任务](http://127.0.0.1:5173/monitor/job) 可立即执行并查看调度日志。原装合同任务每分钟第 0、30 秒执行，禁止并发。合同进入有效期时须核对入住、长者及床位关联。过期合同进入待办理状态，床位仍保留至退住。详见[入住生命周期](../docs/入住生命周期.md)。

“护理调度心跳”默认暂停。开启后每五秒记录一次日志，可在定时任务页查看运行情况。独立的 Spring Task 由启动参数 `--zzyl.demo.spring-task=true` 控制，默认关闭。两者均不修改业务记录。

## 健康评估

在“入退管理 → 健康评估”选择“发起评估”。管理员可分别授权列表、详情和发起操作。已有数据库请先核对[评估表与菜单](#数据库升级)。

### 配置百度千帆

在后端 `.env` 或进程环境中设置下列变量。使用默认模型时只需提供 API Key。修改后在开发环境运行 `./dev.sh restart`。请勿将密钥写入前端、小程序或仓库。

| 变量 | 用途 |
| --- | --- |
| `ZZYL_QIANFAN_API_KEY` | 千帆 V2 API Key。未配置时仍可启动系统并查看历史评估。 |
| `ZZYL_QIANFAN_MODEL` | 默认 `ernie-5.5-flash-preview`。可切换到已开通且支持 JSON 输出的模型。Spring 属性 `baidu.qianfan.model` 优先。 |
| `ZZYL_QIANFAN_BASE_URL` | 默认 `https://qianfan.baidubce.com/v2/`。[客户端](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/health/QianfanClient.java)调用该地址下的 `chat/completions`。 |

如果提示千帆鉴权失败，请核对 API Key 和模型权限。旧配置会覆盖默认值，恢复默认模型时需移除已有的模型覆盖项。

### 上传与复核

1. 使用虚构身份和已脱敏的报告。**模型仍会收到处理后的报告正文。** 服务端会清理常见的证件、联系方式、住址及编号字段，并在调用模型前替换表单姓名。规则不能识别全部自由文本，请在上传前人工核对。PDF 必须未加密且可提取文字，大小不超过 10 MB，最多 50 页、32,000 个字符。
2. 上传后在 15 分钟内发起评估。Redis 临时数据按上传人和随机附件路径隔离，用绑定摘要校验证件，不再将明文证件号拼在正文前。旧缓存仍可在原有效期内使用。模型超时或返回格式有误时可重试，不延长有效期。
3. 评估成功后，核对报告摘要、五档风险占比、八大系统评分和异常解读。护理等级和入住建议需要人工复核，系统不会自动办理入住。

评估成功或缓存到期后，系统会清除临时正文。原件仍保存在[本地附件目录或私有 OSS](#附件与阿里云-oss)。

## Redis 集成测试

执行 `./dev.sh infra` 后，Redis 在本机 16380 端口提供服务。应用使用 DB 0。下面的 [RedisTest](zzyl-admin/src/test/java/com/zzyl/redis/RedisTest.java) 单独装配 Spring Data Redis 和若依 RedisCache，连接 DB 9。用例只操作本次随机前缀下的键，每个用例结束后清理。默认构建跳过需要运行 Redis 的测试。

在后端目录运行，使用项目生成的本地配置。

```sh
(
  set -a
  . ./.env
  set +a
  ZZYL_REDIS_TEST=true mvn -pl zzyl-admin -am test
)
```

分别验证字符串与条件写入、哈希字段、列表顺序、集合交并、有序集合分值和键的过期与删除。测试运行期间可通过 `docker compose exec redis redis-cli -n 9 --scan --pattern 'zzyl:exercise:*'` 查看测试键。

## 入住选项缓存

[查询缓存](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/cache/NursingLookupCache.java) 使用项目 Redis 的 DB 0。命中时从哈希字段读取指定类型的 JSON，未命中时查询数据库。每个哈希创建时设置五分钟有效期，重复读取不会续期。

| 键 | 缓存内容 | 哪些操作会清除 |
| --- | --- | --- |
| `zzyl:nursingLevel:all` | 入住时可选的启用等级，含计划名 | 护理等级或计划增删改 |
| `zzyl:nursingPlan:all` | 计划列表和选项，含已绑定的等级编号 | 护理计划或等级增删改 |
| `zzyl:nursingProject:all` | 项目列表和选择器选项 | 护理项目增删改 |
| `zzyl:room:price` | 按房间 ID 存放的房价与楼层、房型信息 | 房间、楼层或房型增删改 |

事务内查询直接读库，写入成功后再清除对应的键。每个哈希有独立的 `_version`。回填时用 Redis 脚本核对版本，防止慢查询在并发写入后恢复旧值。缓存读取失败时回源，删除失败时由有效期兜底。管理分页、空床树和住户详情始终实时查询。正式提交入住时，后端锁定记录并重新核对房费、护理费和床位。

登录管理端后，依次打开护理等级、护理计划的新增弹窗和入住配置，选择床位。可在另一终端只读核对键和有效期。

```sh
docker compose exec redis redis-cli -n 0 --scan --pattern 'zzyl:*'
docker compose exec redis redis-cli -n 0 HKEYS zzyl:nursingPlan:all
docker compose exec redis redis-cli -n 0 TTL zzyl:room:price
```

[![Powered by Alma](https://alma.now/badge.svg)](https://alma.now)
