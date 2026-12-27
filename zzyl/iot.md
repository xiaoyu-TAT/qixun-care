# 智能监测

栖巡通过 IoTDA 接收烟雾报警器、睡眠监测带和智能手表的上报数据。工作人员可以在管理端查看房间和床位的最新状态、查询历史趋势，并处理触发报警规则的事件。

换床后，床位设备从设备绑定、实际入住和最近换床三者中最晚的时刻开始判断老人异常和上报超时。上一位住户的迟到读数不归给新住户。换回原床时重新计算断报时间，原床的历史提醒不阻止本次提醒。随身手表仍按当前老人绑定和入住起点判断。

以房间温度监测为例，先在 IoTDA 定义室温属性，再将烟雾报警器绑定到房间。设备上报后，即可在管理端核对房间温度和历史曲线。本文的命令均在 `zzyl/` 目录执行。

| 功能 | 管理端入口 | 主要操作 |
| --- | --- | --- |
| 设备管理 | [智能监测 → 设备管理](http://127.0.0.1:5173/iot/device) | 同步产品，注册设备或绑定已有设备，打开详情查看运行状态 |
| 设备数据 | [智能监测 → 设备数据](http://127.0.0.1:5173/iot/data) | 按设备、指标和时间检索，查看明细和趋势 |
| 智能床位 | [在住管理 → 床位预览](http://127.0.0.1:5173/liveIn/floor) | 切换到“智能床位”，从楼层找到房间、床位和随身设备 |
| 报警与通知 | [报警规则](http://127.0.0.1:5173/iot/alertRule) · [报警记录](http://127.0.0.1:5173/iot/alertData) | 创建规则，设置接收人，用模拟上报触发通知并处理报警 |

## 启动与数据库

先按[后端说明](README.md#本地运行)准备 JDK 17、Docker 和管理端依赖。运行 `./dev.sh status` 查看服务状态。新库执行 `./dev.sh start` 时，[Compose](compose.yaml) 会按文件顺序初始化。已有库先核对已执行的脚本，保留数据库卷和原有 `.env`，只导入缺少的增量。下例适用于已经执行至 15 号脚本的本机开发库。

```sh
./dev.sh infra
for file in sql/16-iot-device.sql sql/17-iot-data.sql sql/18-smart-bed.sql sql/19-iot-alert.sql sql/20-member-watch.sql sql/27-iot-report-time.sql sql/28-alert-claim.sql sql/29-alert-response.sql sql/35-alert-delivery.sql sql/39-alert-duty.sql
do
  docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql --default-character-set=utf8mb4 -u"$MYSQL_USER" zzyl' < "$file" || break
done
```

| 文件 | 升级后可核对的内容 |
| --- | --- |
| [16](sql/16-iot-device.sql) | 设备、服务调用记录、智能监测菜单和权限 |
| [17](sql/17-iot-data.sql) | 设备绑定时间、绑定版本和 `device_data` 上报记录 |
| [18](sql/18-smart-bed.sql) | 楼层、房间、床位和老人关联，智能床位权限 |
| [19](sql/19-iot-alert.sql) | 规则、事件、接收人、护理分工，Quartz 任务 `iotAlertTask.evaluate` |
| [20](sql/20-member-watch.sql) | 会员与本次入住关联表 `family_watch_link`，依赖 [15](sql/15-family-member.sql) |
| [27](sql/27-iot-report-time.sql) | `device_data.create_time` 按毫秒记录入库时间，默认值为 `CURRENT_TIMESTAMP(3)`。`alert_data.report_check_in_id` 仅在内部区分不同入住，普通报警留空。升级前按[数据库升级说明](README.md#数据库升级)备份并安排维护窗口 |
| [28](sql/28-alert-claim.sql) | 在 27 后执行。新增接单员工编号和接单时间，可重复执行，旧报警的接单信息留空。 |
| [29](sql/29-alert-response.sql) | 在 28 后执行，保存接单时限。 |
| [35](sql/35-alert-delivery.sql) | 在 29 后执行，记录报警提醒的投递状态。 |
| [39](sql/39-alert-duty.sql) | 在 35 后执行，增加当前负责人、交接版本、处理时限、值班事件、分版本投递和主管转派权限。旧处理中记录沿用首次接单人，旧报警不补时限或事件。 |

补齐配置后运行 `./dev.sh start`。若应用已启动，使用 `./dev.sh restart` 重建并加载后端，再重新登录以刷新菜单和权限。管理端通过 Vite 的 `/dev-api` 访问后端，手机端使用独立的 `/member` 登录。

## 设备管理与物模型

产品定义同一类设备，物模型约定服务、属性标识和数据类型。每台注册设备有自己的设备 ID 和密钥。IoTDA 负责设备连接、最近一次状态和消息转发，养老系统保存具体房间、床位、在住老人及其绑定时间。

| 设备类型 | 服务标识 | 上报的属性 |
| --- | --- | --- |
| 烟雾报警器 | `somke_services` | `IndoorTemperature`、`CurrentHumidity`、`SmokeSensorState` |
| 睡眠监测带 | `sleep_services` | `BedTime`、`BedExitCount`、`SleepPhaseState`、`HeartRate`、`RespiratoryRate` |
| 智能定位报警手表 | `watch_services` | `HeartRate`、`BodyTemp`、`xueyang`、`BatteryPercentage` |

上报使用 MQTT 和 JSON。烟感服务标识使用物模型中定义的 `somke_services`，请保留原有拼写和大小写。设备密钥只用于对应设备连接。产品同步和管理调用使用[应用侧 SDK](https://support.huaweicloud.com/intl/zh-cn/sdkreference-iothub/iot_10_10002.html)。订阅消息还有单独的 AMQP 凭证。

### 本机接入配置

在 IoTDA 的目标实例和资源空间核对产品、设备和接入地址。在“规则 → 数据转发”中启用设备属性上报转发，目标为 AMQP 队列。应用订阅的队列名必须一致。参考[华为云 AMQP 说明](https://support.huaweicloud.com/usermanual-iothub/iot_01_00100_2.html)。

后端从本机 `.env` 读取以下变量，完整字段见 [IotSettings](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/iot/IotSettings.java)。把凭证保存在本机私有配置中，前端环境变量、日志、截图和提交都不应包含密钥。

| 变量 | 取值 |
| --- | --- |
| `ZZYL_IOT_REGION`、`ZZYL_IOT_PROJECT_ID` | 区域及其 IAM 项目 ID，上海一的区域为 `cn-east-3` |
| `ZZYL_IOT_ENDPOINT` | 应用侧接入域名，仅主机名，含 `iotda-app` |
| `ZZYL_IOT_APP_ID`、`ZZYL_IOT_INSTANCE_ID` | 资源空间 ID 和实例 ID |
| `ZZYL_IOT_AK`、`ZZYL_IOT_SK` | 专用 IAM 编程访问凭证，权限限制在对应项目、资源空间和实际使用的产品、设备、影子及命令操作 |
| `ZZYL_IOT_AMQP_KEY`、`ZZYL_IOT_AMQP_CODE` | 消息队列的接入键和接入码 |
| `ZZYL_IOT_AMQP_QUEUE`、`ZZYL_IOT_AMQP_ENABLED` | 默认 `DefaultQueue`，配置齐全时启用消费。仅做本地隔离测试时可设为 `false` |
| `ZZYL_IOT_DOOR_SERVICE`、`ZZYL_IOT_DOOR_COMMAND`、`ZZYL_IOT_DOOR_RESULT` | 可选的门禁服务、命令及结果字段，结果字段默认 `result`。三款监测设备都不具备开门功能 |

为接入账号配置区域项目策略，将授权范围限定到对应的 IoTDA 资源空间。使用的操作为 `iotda:products:queryList`、`iotda:products:query`、`iotda:devices:register`、`iotda:devices:query`、`iotda:devices:modify`、`iotda:devices:delete`、`iotda:shadow:query` 和 `iotda:commands:send`。可对照[华为云资源权限表](https://support.huaweicloud.com/usermanual-iothub/iot_01_0233.html)核对授权。

### 绑定和注册

1. 在设备管理中点击“同步产品”。后端分批拉取指定资源空间的产品，完成后更新 Redis 目录。
2. 点击“注册设备”。云端已经有设备时选择“绑定已有设备”，填入对应设备 ID、产品和设备标识码。注册新设备时立即保存页面仅显示一次的密钥。
3. 固定设备可以选择楼层、房间或床位。随身设备选择当前在住老人。相同产品在同一位置只能绑定一台，后端事务和唯一索引同时约束。没有在住老人时，仍可将烟雾报警器绑定到房间、将睡眠监测带绑定到床位。
4. 设备详情中的“运行状态”读取设备影子。“服务调用”保留命令结果。换绑后，新视图只读取本次绑定的值。**删除本系统注册的设备会同步删除云端注册并使原密钥失效**。解绑从控制台导入的设备会保留云端注册。

## 设备上报与历史查询

设备经 MQTT TLS 端口 8883 上报，IoTDA 将属性报告转发至 AMQP。[消费端](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/iot/IotAmqpConsumer.java)通过 TLS 端口 5671 接收消息。日志出现“已连接”代表订阅成功，仍需检查数据表或设备数据页确认实际入库。

- Spring 启动时将接收循环交给已有的 [threadPoolTaskExecutor](zzyl-framework/src/main/java/com/zzyl/framework/config/ThreadPoolConfig.java)。接收循环长时间占用一个工作线程，请求线程可以继续处理页面访问。一个 JMS 会话顺序读取和确认消息，避免多个线程共用会话或提前确认。
- [解析器](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/iot/PropertyReportParser.java)展开一条消息内的多个服务和属性，把设备上报的 UTC 时间换算为上海时间。未绑定的设备、产品不匹配或早于本次绑定的读数会被忽略。
- [入库服务](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/iot/ReportService.java)批量写入，通过设备、服务、属性和上报时间去重。事务成功后才确认消息。数据库写入失败时关闭会话，重新连接后可以接收重投。
- 在设备详情的“运行状态”点击“查看数据”，可以选择近 1 小时、24 小时、7 天或自定范围。明细走 `GET /nursing/data/list` 分页，数值趋势走 `GET /nursing/data/series`，按时间升序绘制最近 1,000 点。文本和日期类属性查看明细。

### 用测试设备上报一次

[模拟上报脚本](bin/report_iot.py)使用 Python 3.11 及以上版本和 Paho MQTT 2.1。首次使用时准备本地环境，离线预览无需云端凭证。

```sh
python3 -m venv .local/iot-venv
.local/iot-venv/bin/python -m pip install paho-mqtt==2.1.0
.local/iot-venv/bin/python bin/report_iot.py smoke sleep watch --preview
```

模拟上报请使用专用测试设备，避免和在线硬件共用设备 ID。按需在 `.local/iot/` 下准备 `smoke.json`、`sleep.json`、`watch.json`。文件各有两个字符串字段 `iotId` 和 `secret`，分别填写设备 ID 和该设备的密钥。仅允许本机当前用户读取。脚本根据 `.env` 的应用接入域名推导同实例的设备接入域名，支持域名中包含 `.iotda-app.` 的华为云 IoTDA 实例。

```sh
.local/iot-venv/bin/python bin/report_iot.py smoke sleep
```

这条命令发送烟感和睡眠带两组模拟值，收到平台确认后退出。两台设备都已绑定时，设备数据页可查到同一轮的 3 项和 5 项属性。手表完成在住老人绑定后，可单独运行 `.local/iot-venv/bin/python bin/report_iot.py watch`。短时间反复使用同一设备 ID 出现连接失败时，等数秒再试。脚本退出后设备显示离线属于正常现象。

## 智能床位与查询性能

在床位预览切换“智能床位”。[智能床位服务](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/iot/SmartBedService.java)将固定设备按位置分组，把随身设备挂到老人的当前床位。按接入层级分别匹配编号，避免房间和床位编号相同时显示串位。页面可见时每 30 秒刷新，也能手动刷新。

[最新值缓存](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/iot/LatestReadings.java)按设备主键和绑定版本批量读取 Redis，未命中的设备再集中查询 MySQL，快照两分钟过期。每次新上报提交后，按各属性的最大上报时间更新快照。迟到的数据不会替换更新读数，新住户也不会看到入住前的床位读数。

### 对比执行计划

在已执行 17 号脚本的 MySQL 8 上运行[索引对比脚本](sql/explain/iot-device-data.sql)。它建立会话临时表，写入十台虚拟设备各 1,000 条记录，执行结束释放临时表。

```sh
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql --default-character-set=utf8mb4 -u"$MYSQL_USER" zzyl' < sql/explain/iot-device-data.sql
```

InnoDB 的 B+ 树按索引列顺序排列。联合索引 `uk_report` 的前三列是设备、服务和属性，最后一列是上报时间。固定前三列后，同一小时的索引项彼此相邻。二级索引的叶子记录包含主键，查询未覆盖的属性值时还要根据主键读取数据行。

| 查询条件 | 一次本地执行的 `EXPLAIN` 结果 | 如何理解 |
| --- | --- | --- |
| 三列等值，时间大于等于 08:00 且小于 09:00 | `range`，`uk_report`，预计 60 行 | 直接确定时间区间，可以反向读取最新数据 |
| 同样三列等值，对时间列使用 `DATE_FORMAT` | `ref`，`uk_report`，预计 1,000 行 | 前三列仍能定位，时间列失去直接限定范围的能力 |
| 按设备、版本、服务和属性分组取最大时间 | `ix_data_latest`，`Using index` | 查询需要的列均包含在索引内 |
| 设备名称包含某段文字 | `ALL` | 该表需扫描记录做子串匹配 |

同时看 `type`、`key`、`key_len`、`rows` 和 `Extra`。这里的行数是优化器估算，会随数据分布和统计信息变化。创建新索引也会增加写入和存储成本。

## 报警与通知

1. 在“报警规则”选择产品、设备、指标、比较符、阈值、持续分钟数、生效时段、沉默时间和异常类型。可选择跨午夜时段。以下示例仅用于验证报警流程，不能用作医疗或消防判断。
2. 系统管理员接收两类报警。设备异常发给启用的维修工，老人异常发给该老人的负责护理员。先在用户管理分配对应角色，再在报警规则的“接收人设置”中为在住老人指定护理员。已有账号需要重新登录获取新权限。
3. 使用测试环境中的烟雾报警器创建一条启用的设备异常规则，选择 `IndoorTemperature >= 55`，持续 1 分钟，全天有效，沉默 5 分钟。以接收人登录，打开“报警记录”，确认“实时通知已连接”。同样的规则已存在时直接使用即可。
4. 执行 `.local/iot-venv/bin/python bin/report_iot.py smoke --temperature 58`。本分钟内暂缓上报普通值，避免最后一次读数覆盖这次异常。下一分钟第 5 秒后检查弹窗、报警记录和床位高亮。
5. 点击通知定位报警，选择“接单”，核对设备和位置后点击“确认接单”。核实情况后点击“处理”，填写结果并确认。处理后执行 `.local/iot-venv/bin/python bin/report_iot.py smoke` 恢复常规模拟值。语音提醒默认关闭，可在支持语音的浏览器中手动启用。

[分钟任务](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/task/IotAlertTask.java)每分钟第 5 秒按上海时间检查最近 **5 个完整自然分钟**。例如 00:02:05 这一轮从前一天 23:57:00 查到当天 00:02:00 之前，当前分钟和未来读数不参与。按时调度时，每分钟的读数在首次判断后还有 4 次补判机会。窗口外的分钟不再单独触发报警。已有任务的备注可能仍写着“上一完整分钟”，升级后沿用原调度配置即可。

[规则判断](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/iot/AlertEngine.java)先找出窗口内有上报的设备、绑定版本、服务及指标。[报警服务](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/iot/AlertService.java)锁定规则和设备后，按上报时间取每分钟的末条读数。即使先前是正常值，取锁前已提交的更晚读数也会参与判断。最终异常时，报警保存这条读数的值、时间和位置。最终正常时不发新报警。最后一轮查询未发现的指标，或取得设备锁后才入库的读数，滑出窗口后只保留历史，不再单独补发。

持续 2 分钟要求相邻两分钟都命中。持续周期没有额外的业务上限。需要更早的证据时，[查询](zzyl-nursing-platform/src/main/resources/mapper/nursing/AlertMapper.xml)只沿同一设备、绑定版本、服务及指标向前查，每批最多 60 分钟。缺报、正常值或超出生效时段会打断连续命中。用已发事件核对前后沉默期和已计入的分钟，重跑不会消耗新的连续次数。后到的修正不会撤回已发通知。

老人异常要求在住老人、当前床位和本次入住记录相符。设备改绑后只看新绑定版本。重新入住时，从设备绑定、入住开始、实际办理和规则生效四个时刻中最晚的一个开始判断，补录入住也不会带入之前的读数。相同规则版本、设备绑定版本和老人每分钟最多一条报警。即使在同一分钟重新入住，前一次入住的沉默期也不会阻止后续分钟的报警。

浏览器使用短时一次性票据连接 `/ws/alerts`，开发和部署分别通过 Vite 与 [Nginx](deploy/zzyl-vue.conf) 转发。看板收到刷新通知后按权限查询。个人弹窗定向推送给该条记录的接收人。断线期间可手动查询报警记录。当前部署使用单个后端实例。

### 核对收件箱

报警记录页显示上次成功查询的时间。查询失败时会一直提示，点击“重新查询”可重试。同条件刷新失败保留上次结果，改动筛选、切换通知或翻页会清掉旧结果。只有查询成功并返回零条时才显示没有符合条件的记录。连接状态只反映通知通道，不能据此判断有无报警。

一次查询进行中，同条件连续收到多条推送只在结束后补查一次。切换条件会立即发起新查询，迟到的回包不能覆盖新结果。列表刷新与提醒投递分开，合并刷新不会合并报警、丢弃提醒编号或省略回执。

点击“同组”可从任意报警查看连续异常。系统按本人的收件范围、设备编号、绑定版本、老人编号和已有的断报入住编号筛选，再按上报时间排序。相邻两条间隔不超过 30 分钟属于同组。例如 08:00、08:30 和 09:00 属于同组，09:30:01 另起一组。分组只便于查阅，不证明异常一直持续。每条报警仍独立接单、完成、计数。普通报警没有入住编号，不能据分组推断入住归属。

### 接单与完成

老人异常、设备异常和长时间未上报共用以下流程。只有该报警的原接收人同时具备报警记录查看、处理权限才能接单和处理。

| 状态 | 值班人员的操作 |
| --- | --- |
| 未处理（0） | 确认接单后，服务端记录当前员工和接单时间。多人同时确认时仅一人成功，重复点击不会改写归属或时间。 |
| 处理中（2） | 当前负责人点击“处理”提交结果，其他接收人可查看进度。符合当前绑定和入住条件的报警继续高亮。 |
| 已完成（1） | 可查看原处理人、时间和结果。历史已完成报警无需补接单。 |

`PUT /alert-data/claim/{id}` 无需请求体。原 `PUT /alert-data/handleAlertData/{id}` 继续接收 `processingResult`，只允许本人完成已接单的报警。旧客户端直接提交会收到先接单提示，请刷新到新版管理端。接单通知只刷新状态，不重复弹窗或播报。

### 值班、交班和转派

1. 打开“我的处理中”，查看本人当前负责的报警。处理时长从首次接单算到本次查询时刻，已完成则算到办结时刻，缺少依据显示“—”。交班不会重新计时。
2. 点击“值班详情”，选择另一位有查看、处理权限的在用原收件人，填写交接说明后发起交班。对方在“待我接班”核对详情和时间线后确认。确认前仍由原负责人负责，可以撤回交班或直接完成。确认后仅新负责人可完成。两个操作同时提交时只有一个生效，另一方刷新查看。
3. 如果负责人被停用、被删除、失去原收件关系或有效角色不再具有查看和处理权限，具有 `nursing:alertData:list` 和 `nursing:alertData:reassign` 的原收件主管可在详情内选择可用原收件人，填写转派原因并确认。主管不能抢走仍有有效负责人的报警。转派权限须单独分配。若无人可选，先核对原收件人的账号和授权。转派不会扩大收件范围。
4. 从“查看”或“值班详情”核对处理时间线。交班、撤回、确认、主管转派和超时跟进与原有产生、首次接单、完成记录一起展示。操作历史保留人员编号，页面按现有昵称显示，历史缺失的环节不补造。

| 接口 | 说明 |
| --- | --- |
| `GET /alert-data/pageQuery` | `mine=true`、`awaitingMe=true`、`overdue=true` 分别筛选我的处理中、待我接班和处理超时。`seriesOf` 传入本人收到的报警编号。保留分页和原筛选。 |
| `GET /alert-data/duty/{id}` | 查看本人收到的报警时间线、当前负责人和交接版本。仅有权发起交班或转派时返回可选人员。 |
| `PUT /alert-data/duty/{id}/offer`、`/accept`、`/withdraw` | 需查看和处理权限，提交 `version`。发起交班还须提交 `targetId` 和 `reason`。撤回后再交给同一人也须重新确认。 |
| `PUT /alert-data/duty/{id}/reassign` | 需查看和主管转派权限，提交 `version`、`targetId` 和 `reason`。说明或原因最多 300 字。 |

`claimedByMe` 始终表示本人首次接单，`ownedByMe` 表示当前责任归属。办结时以服务端当前归属、收件关系和账号权限为准。交接使用报警行锁和交接版本，负责人、交班状态、操作历史和提醒在同一事务中写入，提交后才推送。

### 报警响应

接单时限默认 10 分钟，可通过后端环境变量 `ZZYL_ALERT_CLAIM_MINUTES` 调整，非正值不再为新报警设置时限。截止时间从报警记录创建时起算，达到截止时间仍未接单才进入超时范围。迟到补判不会缩短处理时间。重启调整时限不改变已生成的截止时间，历史报警没有截止时间。

`GET /alert-data/response?days=7` 需要报警记录查看权限。按上海时间的创建日期汇总本人收到的近 7 天或 30 天报警，每条报警在本人统计中只计一次。首次响应从创建算到接单，接单后处理从接单算到办结，总办结从创建算到办结。各均值使用自己的有效样本数。超时率只统计有时限且已经接单或已经到期的报警，恰在截止时接单计入超时。

`GET /alert-data/notices` 每次至多返回 50 条属于本人的待收提醒。客户端展示后用 `PUT /alert-data/notices/ack` 批量确认。接单后停止补发新报警和未接单提醒。处理超时、待接班、主管转派各有独立提醒。浏览器回执不会代替接单或接班确认。

### 超时升级与补收

新报警在同一事务中保存收件人、提醒和接单时限。事务回滚时三者一同撤销。每分钟第 35 秒，`alertDeliveryTask.dispatch` 检查到期未接单的报警。只有仍在用且原先收到该报警的系统管理员会再收到一次超时提醒，原未读提醒随之失效。它不会增加收件人、自动指派或改变报警状态。管理员未启用时仍可从原收件人的报警列表跟进。

接单后的处理时限由后端环境变量 `ZZYL_ALERT_HANDLE_MINUTES` 设置，默认 30 分钟。非正值关闭后续接单的计时，已保存的时限不变。到达时限且尚未办结的报警进入“处理超时”。同一调度每分钟检查一次，将跟进提醒分别交给当前负责人和系统管理员中仍有处理权限的在用原收件人，同一人只收一条。每条报警只触发一轮跟进，交接不重置截止时间或原接单超时率。时间线显示入队，不能据此确认送达。

浏览器打开或重连时会补收，同一窗口对已展示过的提醒只补交回执。没有回执时，调度从首次发送后 1 分钟起尝试，随后分别间隔 2、4、8 分钟，最后再等 16 分钟标记为重试耗尽。每轮最多处理 100 条未接单超时、100 条处理超时和 100 条待补发提醒，实际时间受调度及积压影响。重试耗尽后重新连接仍可补收。停用账号、解除收件关系或报警已完成后停止补发。交班撤回、确认或转派后，旧的接班申请停止补发。回执仅说明浏览器已展示，不能证明员工阅读或已到场。

同时具有 `nursing:alertData:list` 与 `nursing:alertData:retry` 才能查看并补发本人收件范围内重试耗尽的提醒。补发权限需单独授予。列表按到期先后最多展示 100 条，收件人只显示类别。点击“重新排队”后由下一轮调度处理，不保证对方在线。刷新列表能查看仍需跟进的记录，紧急情况请按机构流程直接联系值班人员。

### 长时间未上报提醒

值班人员在“智能监测 → 报警记录”筛选“设备异常”，查看“长时间未上报”的设备、位置、检查时间和持续时长。当前订阅只接收属性上报，没有持续心跳或可用于定时判断的在线状态。遇到这类提醒，请核对设备供电、佩戴或铺设情况、上报周期和消息转发链路。仅凭这条提醒无法确定设备断网。

- **适用设备**只包括床位绑定且产品名含“睡眠监测带”或“睡眠带”的设备，以及随老人绑定且产品名含“手表”的设备。要求老人、在住记录和占用床位一致，入住尚未结束。烟感、门禁、其他产品、空床和已解绑设备不参与。
- **时限**由后端环境变量 `ZZYL_IOT_REPORT_TIMEOUT_MINUTES` 设置，默认 15 分钟，非正整数关闭此项。协议没有统一的上报周期，启用前请按实际周期和传输延迟留出余量，修改后重启后端。智能床位的读数过期提示、缓存有效期和指标规则的补判窗口各自独立。
- **开始计时**取本次绑定、入住开始、实际办理三个时间中最晚的一个。此后使用表中对应服务下任一有效属性的最新上报时间。数值允许为零，`BedTime` 使用 `yyyyMMddTHHmmssZ` 格式的有效 UTC 日期时间。空值、错误服务、未知属性以及检查时仍在未来的上报均不算。上报时间和入库时间均按上海时间比较。新读数按毫秒排除早于上报时间入库的记录。升级前只记录入库秒的历史行保留原值，`create_time_precision` 为 0。同秒内带小数的旧上报在原有效期内仍可阻止首轮误报，不能作为恢复证据。新行即使恰好在整秒入库也按毫秒判断。
- **触发与恢复**沿用每分钟第 5 秒的任务，不依赖启用的指标规则。达到时限后在首次检查时发一条，首绑后从未收到数据也能触发。调度重跑、跨日或人工处理不会重复提醒。上次检查后收到入库时仍未过期的有效读数，才允许下一次超时重新提醒。补到时已达到时限的旧读数不会重置状态。换绑、换住户后重新计时。

提醒沿用设备异常的接收人和权限。启用中的系统管理员、维修工可从通知定位记录，按原流程处理，家属端不可见。恢复上报不会代替人工处理。历史记录保留，换住户后旧提醒不再高亮当前床位。内部使用 `alertRuleId=0`、`functionId=ReportTimeout` 标识这类记录，`alarmTime` 为检查时间，`dataValue` 为“无有效上报”。

在隔离环境中，给已办理入住的测试床位绑定睡眠带，保持静默至满 15 分钟，连续检查两轮应只有一条提醒。恢复任一有效指标后再次静默满 15 分钟，核对第二条提醒。用同样的烟感设备静默场景核对不会生成此类提醒。

## 家属端验证

参照[小程序导入说明](../zzyl-mp-weixin/README.md)和[会员登录说明](miniapp.md)连接 `http://127.0.0.1:8081/member`。本机已有的环境文件由准备脚本保留。家属使用微信 OpenID 登录，在“绑定家人”中按需授权手机号，再输入老人姓名、证件号和关系。手机号须与当前有效入住合同的丙方一致。

绑定手表后，家人页可进入健康数据，分别查看心率、体温和血氧。日图按小时、周图按天展示平均值。缺测时段留空，当前手表没有血压读数。家属只可查看本次入住及当前手表绑定期间的健康异常，不能查看设备故障、内部处理意见或处理报警。解绑后原关联失效。

## 复测与排查

```sh
docker compose config --quiet
mvn -pl zzyl-nursing-platform -am test
mvn -pl zzyl-admin -am package
npm --prefix ../zzyl-vue3 run build
.local/iot-venv/bin/python -m pip install pytest
.local/iot-venv/bin/python -m pytest -q bin/test_report_iot.py
```

单独运行 [MemberWatchIT](zzyl-admin/src/test/java/com/zzyl/security/MemberWatchIT.java) 时，先准备具有相同增量表结构和本机测试凭证的独立 MySQL、Redis。下例端口用于隔离测试，按实际测试环境替换。该测试使用模拟微信响应，合成业务数据随数据库事务回滚。

```sh
mvn -pl zzyl-admin -am -Dtest=MemberWatchIT -Dsurefire.failIfNoSpecifiedTests=false \
  -DZZYL_DB_PORT=13327 -DZZYL_REDIS_PORT=16400 test
```

| 现象 | 先检查 |
| --- | --- |
| 同步产品失败或列表为空 | 核对区域、项目 ID、资源空间、应用侧接入域名和 IAM 权限 |
| MQTT 已确认，历史表没变化 | 检查设备是否已绑定、上报时间是否早于绑定时间、转发规则和队列是否匹配，排查是否还有其他程序消费同一队列 |
| 看不到智能床位 | 核对 `elder:floor:smart` 权限和设备所属楼层，切换到“智能床位” |
| 有异常值但没有弹窗 | 在任务管理确认 `iotAlertTask.evaluate` 已启用，查该分钟最后一次读数、生效时段、沉默期、接收人和实时连接状态 |
| 会员请求返回 403 | 核对有效合同、授权手机号、当前入住和手表绑定状态 |

## 离线手表样例

在隔离演示库中，进入「智能监测 → 设备管理」，找到标有“离线样例”的手表并选择「查看」。详情从本地 `watch_services` 历史中分别读取心率、血氧和体温。只显示当前绑定版本且不早于绑定时间的最新读数。每项显示自己的单位与时间，缺测时显示“暂无上报”。

有 `nursing:data:list` 权限的人员可选择「查看数据」，按当前设备、绑定版本和指标查看趋势及明细。若最近一次上报已超过一天，默认显示截至该次上报的 24 小时记录。

- 样例设备须同时满足 `managed=0`、`product_key=qx-demo-band`、`iot_id` 为 `qx.demo.v1.band` 后接一位或多位数字。大小写、批次和后缀均须精确匹配。请为正式产品使用独立的产品标识。
- 样例详情状态为 `SAMPLE`，不查询云端状态、设备影子或物模型。设备仅供查看，不能编辑、解绑或开门。演示产品不能用于云端注册或新建报警规则，无须同步产品或运行上报脚本。
- 报警规则中，演示产品且创建标记为 `qx.demo.v1` 的规则仅供查看。样例设备不接收实时上报，不参与断报和阈值检查。智能床位保留历史读数、未完成报警和过期提示。
- 复测时可对照正式产品的合成设备，确认其状态查询、操作入口和报警检查仍按原权限运行。用模拟网关执行，避免接入真实设备。

[![Powered by Alma](https://alma.now/badge.svg)](https://alma.now)
