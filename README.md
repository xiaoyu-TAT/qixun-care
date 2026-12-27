# 栖巡 · 智慧养老照护与监测平台

[![主分支持续集成](https://github.com/xiaoyu-TAT/qixun-care/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/xiaoyu-TAT/qixun-care/actions/workflows/ci.yml?query=branch%3Amain)

栖巡（Qixun Care）把养老机构的入住、排班、日常护理和设备报警串在一起。工作人员在 **栖巡照护管理平台** 为长者办理入住、选定护理等级。系统按计划时点生成任务，结合班次分工和每周轮班确定负责人。护理员在工作台记录执行结果，未完成的任务可以交班。

访客可在微信小程序 **栖巡家属端** 浏览房型和护理服务，登录后可预约参观。绑定在住家人后，家属可预约探访、查看护理反馈和健康趋势、订购护理服务并核对账单。工作人员还可以通过 **栖巡护理助手** 查阅有出处的护理资料，按本人权限查询院内业务。

[快速启动](#快速启动) · [业务流程](#从入住到日常照护) · [系统架构](#系统架构) · [护理助手](#护理助手如何回答问题) · [持续集成](#持续集成) · [版本交付](#版本交付) · [开发文档](#开发文档)

![栖巡机构概览，显示入住办理趋势、床位分布、楼层使用情况和护理等级](docs/images/dashboard.png)

## 从入住到日常照护

| 场景 | 工作人员与家属可以做什么 | 关键实现 |
| --- | --- | --- |
| 入住评估 | 上传脱敏的 PDF 体检报告，复核摘要、风险分布和护理建议 | [评估服务](zzyl/zzyl-nursing-platform/src/main/java/com/zzyl/nursing/service/impl/HealthAssessmentServiceImpl.java)遮盖与表单匹配的姓名和证件号，调用千帆后校验结构化结果。建议由工作人员复核。 |
| 选床签约 | 根据房型和护理等级核对费用，确认入住 | [入住服务](zzyl/zzyl-nursing-platform/src/main/java/com/zzyl/nursing/service/impl/CheckInServiceImpl.java)在同一事务中占床、复核价格，保存长者档案、入住配置和合同。 |
| 入住变更 | 查询[长者档案](docs/长者档案.md)，办理续签、换床和退住 | [入住生命周期](docs/入住生命周期.md)区分预留、在住、到期和退住。合同到期后保留床位，办理退住后释放。 |
| 护理排班 | 在护理计划中预览[执行时点](docs/护理计划时点.md)，为每次入住设置各班次的默认负责人 | [每周轮班](docs/护理执行.md#每周轮班)按任务在上海时区的日期和班次匹配值班人。调整轮班只影响后续生成的任务。 |
| 任务执行 | 护理员记录结果、提出交班，主管处理待分配和超时任务 | [护理工作台](docs/护理执行.md)保留分配与交接记录。对方确认接班前，原负责人仍可执行任务。 |
| 设备监测 | 按楼层查看房间、床位和随身设备的最新读数 | [智能床位](zzyl/zzyl-nursing-platform/src/main/java/com/zzyl/nursing/iot/SmartBedService.java)按设备位置与当前入住关系展示数据，区分本次绑定与历史绑定。 |
| 异常处理 | 接单、交班、跟进超时报警，补发未收到回执的提醒 | 同一报警只能由一人接单。[接班确认或主管转派](zzyl/iot.md#值班交班和转派)后，由新负责人办结。[报警与通知](zzyl/iot.md#报警与通知)记录响应时间。 |
| 到访预约 | 分别配置参观、探访的时段和名额，办理到访或取消 | [预约服务](docs/预约服务.md)在事务内扣减和归还名额，助手只返回仍有效的探访名单。 |
| 服务订单 | 家属为在住长者下单，员工履约后家属核对账单 | [护理订单](docs/护理订单.md)保留下单时价格，重复完成不会再次出账。平台不收款。 |
| 照护分析 | 查看交班事项、执行回顾、手表趋势和运营数据 | [交班摘要](docs/照护分析.md)允许 AI 从脱敏计数中整理重点。[健康和运营](docs/健康趋势与运营.md)展示统计口径和每日依据。 |
| 家属查询 | 查看[当前入住合同摘要](zzyl/miniapp.md#我的合同)和护理反馈，有手表时还可查看心率、体温、血氧及趋势 | [查询授权](zzyl/zzyl-nursing-platform/src/main/resources/mapper/nursing/MemberHealthMapper.xml)逐次核对家人绑定、合同登记手机号和入住状态。手表数据还受设备绑定版本与时间限制。 |

![智能床位，显示房间环境、床位读数和待处理报警](docs/images/smart-beds.png)

为保护隐私，截图中的姓名、机构统计和设备读数均为合成数据。

## 系统架构

管理端与家属端共用一个 Spring Boot 服务，分别使用后台权限和会员身份。管理端经 Vite 或 Nginx 转发请求，微信小程序使用 `/member` 接口。

```mermaid
flowchart TD
    web["Vue 3 管理端"] --> admin["栖巡后端 · 员工鉴权"]
    mp["微信家属端"] --> member["会员身份校验"]
    admin --> care["照护与入住服务"]
    admin -->|校验对话权限| dify["Dify · 栖巡护理助手"]
    member --> care
    care --> ai["百度千帆 · 辅助评估"]
    care --> db[("MySQL")]
    care --> cache[("Redis")]
    devices["监测设备"] -->|MQTT| cloud["华为云 IoTDA"]
    cloud -->|AMQP| ingest["上报解析与去重"]
    ingest --> db
    ingest --> cache
    db --> alerts["Quartz 报警判断"]
    cache --> alerts
    alerts -->|WebSocket| web
```

- **管理端**使用 Vue 3、Element Plus、Pinia 和 ECharts。[首页](zzyl-vue3/README.md#登录后从哪里开始)按权限显示机构概览与常用功能。护理员可直接进入护理工作台，按计划时间、执行状态和负责人查看任务。
- **后端**基于 RuoYi-Vue、Spring Boot、Spring Security 和 MyBatis。MySQL 保存业务记录，Redis 缓存护理选项和设备快照。
- **可选集成**包括 Dify、RAGFlow、微信登录、百度千帆、[华为云 IoTDA](zzyl/iot.md) 和[阿里云 OSS](zzyl/README.md#附件与阿里云-oss)。基础服务可在本机独立启动。附件默认使用本地存储。
- **家属端**通过独立会员身份访问预约、护理反馈、健康周报、服务订单和账单。游客可浏览房型与服务，涉及长者的操作由服务端逐次核验绑定关系。

### 护理助手如何回答问题

询问交接班流程时，助手从 RAGFlow 知识库检索资料并标明出处。询问「今天有哪些护理任务」时，Dify 工作流调用后端只读接口。主管可以查看全员任务，护理员只能查看本人负责或待本人接收的任务。每次查询都要由后端核验权限。

下图以本地 Docker 部署 Dify 和 RAGFlow、云端生成回答和文本向量为例。这些服务需要单独配置。接入前请确认哪些资料和查询结果可以发送给模型服务商。

```mermaid
flowchart TD
    subgraph localAI ["本地 Docker 部署"]
        dify["Dify · 栖巡护理助手"] -->|检索护理资料| rag["RAGFlow · 护理知识库"]
        dify -->|业务查询| flow["Dify 工作流"]
    end
    rag -->|文本向量化| sf["硅基流动 · 云端"]
    dify -->|生成回答| ds["DeepSeek · 云端"]
    flow -->|整理结果| ds
    flow -->|只读查询| tools["栖巡后端 · 复核查询权限"]
    tools --> db[("MySQL")]
```

可查询的业务包括探访预约、长者档案、健康评估、当天护理任务、本人未完成报警和即将到期的合同。未配置模型时，有权限的员工仍可通过[院内只读查询](docs/护理助手.md#院内只读查询)手动选择查询条件。详见[护理助手配置与验证](docs/护理助手.md)和[离线评测](evaluation/assistant/README.md)。

## 快速启动

本地启动需要 JDK 17、Maven、Node.js（建议与 CI 一致使用 22）、npm、Docker Compose，以及 Bash、curl 和 OpenSSL。启动 Docker 后，首次克隆可执行以下命令。

```sh
git clone https://github.com/xiaoyu-TAT/qixun-care.git
cd qixun-care/zzyl
./dev.sh status
./dev.sh start
```

脚本首次生成 `zzyl/.env`，用 Compose 启动 MySQL 和 Redis，再在宿主机运行后端与管理端。请保留这份配置和对应数据卷。停止服务时在 `zzyl/` 运行 `./dev.sh stop`。

| 想检查什么 | 操作和预期结果 |
| --- | --- |
| 前后端连通 | 打开[管理端登录页](http://127.0.0.1:5173/login)，确认已启用的验证码正常显示。初始账号及端口设置见[本地运行](zzyl/README.md#本地运行)，失败时按[接口错误提示与排查](zzyl/README.md#接口错误提示与排查)核对。 |
| 新库初始化 | 打开[公开房型接口](http://127.0.0.1:8081/member/roomTypes?status=1)，确认 `code` 为 `200`。新库的 `data` 包含标准双人间和舒适单人间。 |
| 护理任务分配 | 新库有基础房间和护理计划，需另行配置护理员和有效入住。按[护理工作台配置](zzyl/README.md#配置护理工作台)核对时点、人员权限和班次。 |

**已有数据库请先备份并核对[升级顺序](zzyl/README.md#数据库升级)。** 启动脚本只初始化空数据卷。已升级至 42 的库需依次补齐 [43 号护理计划时点](zzyl/sql/43-care-plan-times.sql)和 [44 号每周轮班](zzyl/sql/44-care-rotation.sql)，再执行 `./dev.sh restart`。已执行到 44 的库无需重复导入。

## 持续集成

推送到 `dev`、`main` 或向这两个分支提交拉取请求时，[GitHub Actions](https://github.com/xiaoyu-TAT/qixun-care/actions/workflows/ci.yml) 会并行运行以下五项检查。也可以在 Actions 页面选择分支手动运行。构建完成后不会自动部署。

| 检查 | 覆盖范围 |
| --- | --- |
| 后端 | 先执行 [Java 零违规检查](zzyl/README.md#java-编码规约与测试)和门禁自测，再用 JDK 17 运行 Maven 测试并打包 |
| 数据库集成 | 演练 Jenkins 构建、审批和回退，核对迁移清单、日志配置与演示数据。在临时 MySQL 8.4 和 Redis 6 上验证新库、增量重放、报警接单与升级、护理轮班与交接、预约退额、订单与账单、会员持久化、手表授权、统计口径和缓存 |
| 管理端 | 使用 Node.js 22 安装锁定依赖，运行页面和业务测试，执行 Vite 生产构建 |
| 家属端 | 检查小程序 JavaScript 语法及页面注册，在模拟微信环境中测试登录、[合同跨批次加载](zzyl/miniapp.md#多批次加载)、服务目录、预约、护理反馈、订单和账单 |
| 护理助手与设备 | 使用 Python 3.12 校验工作流模板、模拟 MQTT 设备上报，核对护理助手合成题和离线评测 |

[工作流配置](.github/workflows/ci.yml)列出了各项检查的执行目录和命令。默认 Maven 构建跳过依赖 Redis 的测试，数据库集成任务要求专项用例实际运行。微信真机与云端服务另行联调。

### 代码审查

从 `dev` 向 `main` 提交 PR 后，可在 **Checks** 查看自动检查，在 **Files changed** 查看逐行意见。项目采用本地 Codex 独立审查，按提交号把脱敏结论和修复后的复查结果发布到 PR。这个步骤由协作者发起，独立于上述五项自动检查。可参考 [PR #4 首轮审查](https://github.com/xiaoyu-TAT/qixun-care/pull/4#pullrequestreview-6521335004)和[修复后复查](https://github.com/xiaoyu-TAT/qixun-care/pull/4#pullrequestreview-6521339599)。

### 版本交付

1. 审查及 CI 通过后**合入 `main`**，将 `dev` 快进到合并提交。用 `git fetch origin` 更新远端引用，`git rev-list --left-right --count origin/main...origin/dev` 返回 `0 0` 表示双方没有独有提交。
2. [Jenkins](Jenkinsfile) **默认只构建**。新版本必须对应当前 `main` 的完整提交号，且该次推送的五项检查全部通过。Jenkins 重新打包、执行 P3C 并归档 `target/p3c.xml`，通过后才构建镜像。选择部署时，还需核对目标环境、审批、切换并检查服务。
3. **回退前**确认目标版本有成功部署记录、镜像仍可用，且 Compose 与迁移摘要一致。部署预检只读，不会替已有库执行升级。详见[交付和回退](zzyl/deploy/README.md#jenkins-交付)。

## 开发文档

在本机演示护理工作台、预约余量、健康趋势或订单时，可以使用[合成演示数据](zzyl/demo/README.md)。工具默认预览，需显式指定开发库并按说明备份和导入。演示设备仅读取本地历史，不会连接云平台。请勿在部署库运行。

| 模块 | 常用入口 |
| --- | --- |
| [Java 后端](zzyl/) | [本地运行与调试](zzyl/README.md) · [规约与测试](zzyl/README.md#java-编码规约与测试) · [权限管理](zzyl/README.md#权限管理) · [千帆配置](zzyl/README.md#配置百度千帆) |
| [Vue 3 管理端](zzyl-vue3/) | [开发代理](zzyl-vue3/README.md#本地开发) · [登录后的操作入口](zzyl-vue3/README.md#登录后从哪里开始) · [界面与用语](zzyl-vue3/README.md#界面与用语) · [代码结构](zzyl-vue3/README.md#代码结构) · [打包](zzyl-vue3/README.md#构建) |
| [微信小程序](zzyl-mp-weixin/) | [导入微信开发者工具](zzyl-mp-weixin/README.md#首次导入) · [微信登录配置](zzyl/miniapp.md) |
| 部署与运维 | [容器部署](zzyl/deploy/README.md) · [Jenkins 流水线](zzyl/deploy/README.md#jenkins-交付) · [ELK 日志排查](zzyl/deploy/logging/README.md) |

若依上游代码的 MIT 许可见[后端许可证](zzyl/LICENSE)和[管理端许可证](zzyl-vue3/LICENSE)。

[![Powered by Alma](https://alma.now/badge.svg)](https://alma.now)
