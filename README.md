# 栖巡 · 智慧养老照护与监测平台

[![主分支持续集成](https://github.com/xiaoyu-TAT/qixun-care/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/xiaoyu-TAT/qixun-care/actions/workflows/ci.yml?query=branch%3Amain)

栖巡（Qixun Care）面向养老机构的护理人员、运营人员和长者家属。工作人员在 **栖巡照护管理平台** 办理入住、安排护理、查看床位设备并处理报警。家属在微信小程序 **栖巡家属端** 浏览房型和服务，绑定家人后查看授权范围内的健康数据。

**栖巡护理助手**支持护理知识问答和业务查询。工作人员询问护理规范时，助手从 RAGFlow 知识库检索相关资料，在回答中标明出处。查询探访预约、在住老人档案或最新健康评估时，Dify 工作流调用栖巡后端，由后端核验员工权限并返回查询结果。

Dify 和 RAGFlow 通过 Docker 在本地部署。对话生成调用 DeepSeek 云端服务，文本向量化调用硅基流动云端服务。

[快速启动](#快速启动) · [系统架构](#系统架构) · [护理助手](docs/护理助手.md) · [智能监测](zzyl/iot.md) · [小程序接入](zzyl/miniapp.md) · [部署](zzyl/deploy/README.md)

![栖巡工作台，显示入住趋势、床位分布和护理等级](docs/images/dashboard.png)

## 从入住到日常照护

| 场景 | 工作人员与家属可以做什么 | 关键实现 |
| --- | --- | --- |
| 入住评估 | 上传脱敏的 PDF 体检报告，复核摘要、风险分布和护理建议 | [评估服务](zzyl/zzyl-nursing-platform/src/main/java/com/zzyl/nursing/service/impl/HealthAssessmentServiceImpl.java)遮盖与表单匹配的姓名和证件号，调用千帆后校验结构化结果。建议由工作人员复核。 |
| 选床签约 | 根据房型和护理等级核对费用，确认入住 | [入住服务](zzyl/zzyl-nursing-platform/src/main/java/com/zzyl/nursing/service/impl/CheckInServiceImpl.java)在同一事务中占床、复核价格，保存长者档案、入住配置和合同。 |
| 日常护理 | 编排护理项目，配置频次、时间和等级费用 | [护理计划](zzyl/zzyl-nursing-platform/src/main/java/com/zzyl/nursing/service/impl/NursingPlanServiceImpl.java)维护项目关联，变更提交后使相关缓存失效。 |
| 设备监测 | 按楼层查看房间、床位和随身设备的最新读数 | [智能床位](zzyl/zzyl-nursing-platform/src/main/java/com/zzyl/nursing/iot/SmartBedService.java)按设备位置与当前入住关系展示数据，区分本次绑定与历史绑定。 |
| 异常处理 | 设置监测规则、确认接单、记录处理结果 | [报警判断](zzyl/zzyl-nursing-platform/src/main/java/com/zzyl/nursing/iot/AlertEngine.java)按连续异常时长和静默期触发通知。多人收到同一报警时，由一人接单并完成，处理期间床位保持高亮。 |
| 家属查询 | 绑定家人，查看手表上报的心率、体温、血氧及趋势 | [查询授权](zzyl/zzyl-nursing-platform/src/main/resources/mapper/nursing/MemberHealthMapper.xml)复核有效合同和当前入住，按设备绑定版本与时间限定可见数据。 |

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

- **管理端**使用 Vue 3、Element Plus、Pinia 和 ECharts。工作台按照当前角色的权限展示统计和常用入口。
- **后端**基于 RuoYi-Vue、Spring Boot、Spring Security 和 MyBatis。MySQL 保存业务记录，Redis 缓存护理选项和设备快照。
- **可选集成**包括 Dify、RAGFlow、微信登录、百度千帆、华为云 IoTDA 和阿里云 OSS。基础服务可在本机独立启动。附件默认使用本地存储。
- **家属端**支持浏览护理服务、咨询入住和查看家人健康趋势。预约目前可查询当日取消次数，预约提交、订单与账单页面尚未接入对应的后端接口。

### 护理助手如何回答问题

询问交接班流程时，助手会检索护理资料并标明出处。先问「今天有哪些探访预约」，再追问「明天呢」，Dify 工作流会分别查询两天的预约。栖巡后端在每次查询前都会复核员工的查询权限。

```mermaid
flowchart TD
    subgraph localAI ["本地 Docker 部署"]
        dify["Dify · 栖巡护理助手"] -->|检索护理资料| rag["RAGFlow · 护理知识库"]
        dify -->|业务查询| flow["Dify 工作流"]
    end
    rag -->|文本向量化| sf["硅基流动 · 云端"]
    dify -->|生成回答| ds["DeepSeek · 云端"]
    flow -->|整理结果| ds
    flow -->|预约、档案、评估| tools["栖巡后端 · 复核查询权限"]
    tools --> db[("MySQL")]
```

接入步骤见[护理助手配置与验证](docs/护理助手.md)。

## 快速启动

准备 JDK 17、Maven、Node.js（建议 20 或更高版本）、npm 和 Docker Compose。启动 Docker 后，在装有 Bash、curl 和 OpenSSL 的终端中运行以下命令。

```sh
git clone https://github.com/xiaoyu-TAT/qixun-care.git
cd qixun-care/zzyl
./dev.sh status
./dev.sh start
```

打开[管理端登录页](http://127.0.0.1:5173/login)，确认验证码已显示。访问[房型接口](http://127.0.0.1:8081/member/roomTypes?status=1)，新库应返回 `code` 为 `200` 的响应，`data` 中包含标准双人间和舒适单人间。以上步骤无需微信或千帆凭证。

已有项目可直接在原来的 `zzyl/` 目录运行 `./dev.sh status` 和 `./dev.sh start`，无需重新克隆。旧库可按[数据库升级](zzyl/README.md#数据库升级)中的第 24 项更新机构名称、岗位和公告。

首次启动会生成 `zzyl/.env` 并初始化空数据库。已有数据库请先查看[升级说明](zzyl/README.md#数据库升级)。在 `zzyl/` 执行 `./dev.sh stop` 可停止服务并保留数据。

## 持续集成

推送到 `dev`、`main` 或向这两个分支提交拉取请求时，[GitHub Actions](https://github.com/xiaoyu-TAT/qixun-care/actions/workflows/ci.yml) 会并行运行以下五项检查。也可以在 Actions 页面选择分支手动运行。构建完成后不会自动部署。

| 检查 | 覆盖范围 |
| --- | --- |
| 后端 | 使用 JDK 17 运行默认 Maven 测试，打包管理服务及其依赖模块 |
| 数据库集成 | 在临时 MySQL 8.4 和 Redis 6 上验证新库、增量重放、报警接单与升级、护理排期和交接、预约返额、订单与账单、会员持久化、手表授权和缓存 |
| 管理端 | 使用 Node.js 22 安装锁定依赖，运行页面和业务测试，执行 Vite 生产构建 |
| 家属端 | 检查小程序 JavaScript 语法及页面注册，在模拟微信环境中测试登录、服务目录、预约、护理反馈、订单和账单 |
| 护理助手与设备 | 使用 Python 3.12 校验工作流模板，模拟 MQTT 设备上报 |

[工作流配置](.github/workflows/ci.yml)列出了各项检查的执行目录和命令。默认 Maven 构建跳过依赖 Redis 的测试，数据库集成任务要求专项用例实际运行。微信真机与云端服务另行联调。

### 版本交付

[Jenkins](Jenkinsfile) 默认只构建。候选版本必须与当前 `main` 的完整提交号一致，且该次推送对应的五项检查全部通过。流水线用提交号和构建号标记镜像，在独立演示环境核对迁移、镜像和审批内容。审批后重新核验，再切换并检查服务。开发机的配置和数据卷不参与部署。仅允许回退到有成功记录、镜像仍可用且数据库结构兼容的版本。详见[交付和回退](zzyl/deploy/README.md#jenkins-交付)。

## 开发文档

| 模块 | 常用入口 |
| --- | --- |
| [Java 后端](zzyl/) | [本地运行与调试](zzyl/README.md) · [权限管理](zzyl/README.md#权限管理) · [千帆配置](zzyl/README.md#配置百度千帆) |
| [Vue 3 管理端](zzyl-vue3/) | [开发代理](zzyl-vue3/README.md#本地开发) · [代码结构](zzyl-vue3/README.md#代码结构) · [打包](zzyl-vue3/README.md#构建) |
| [微信小程序](zzyl-mp-weixin/) | [导入微信开发者工具](zzyl-mp-weixin/README.md#首次导入) · [微信登录配置](zzyl/miniapp.md) |
| 部署与运维 | [容器部署](zzyl/deploy/README.md) · [Jenkins 流水线](zzyl/deploy/README.md#jenkins-交付) · [ELK 日志排查](zzyl/deploy/logging/README.md) |

若依上游代码的 MIT 许可见[后端许可证](zzyl/LICENSE)和[管理端许可证](zzyl-vue3/LICENSE)。

[![Powered by Alma](https://alma.now/badge.svg)](https://alma.now)
