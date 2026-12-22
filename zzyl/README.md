# 中州养老

本地开发环境使用若依 3.8.9。后端基于 [RuoYi-Vue v3.8.9](https://github.com/yangzongzhuan/RuoYi-Vue/tree/v3.8.9)，前端使用配套的 Vue 3 源码。护理业务代码统一放在 [zzyl-nursing-platform](zzyl-nursing-platform/)，由 `zzyl-admin` 引入。

后端和前端是两个并列目录。一键启动脚本放在后端，按相对路径找到前端。

```text
中洲养老/
├── zzyl/          Spring Boot 后端、pom.xml、dev.sh、sql/
└── zzyl-vue3/     Vue 3 前端、package.json、src/、vite.config.js
```

## 在 Mac 上运行

先打开 Docker Desktop。双击 [启动中州养老.command](bin/启动中州养老.command) 会启动服务并打开[登录页](http://127.0.0.1:5173/login)。本机初始管理员为 `admin`，使用若依示例数据中的初始密码，验证码填写图片中的计算结果。结束时双击 [停止中州养老.command](bin/停止中州养老.command)，MySQL 数据和上传文件会保留。

也可以在仓库根目录打开终端运行。

```bash
cd zzyl
./dev.sh start
```

| 命令 | 用途 |
| --- | --- |
| `./dev.sh start` | 启动容器，按需安装前端依赖，打包并运行后端，启动 Vite，检查验证码接口 |
| `./dev.sh status` | 查看脚本管理的进程和容器状态 |
| `./dev.sh restart` | 重新打包 Java 代码并重启前后端，Vue 页面日常编辑由 Vite 热更新 |
| `./dev.sh stop` | 关闭脚本启动的前后端和本项目容器 |
| `./dev.sh infra` | 只启动 MySQL 和 Redis，适合在 IDE 中调试 |

脚本从 `.local/zzyl-admin.jar` 启动后端。开发时可以单独运行 `mvn package`，构建产物不会覆盖正在运行的副本。需要加载新代码时执行 `./dev.sh restart`。

## 在 IDEA 中调试

1. 在 IDEA 中打开本目录 `zzyl`，加载根 [pom.xml](pom.xml) 里的 Maven 项目。项目 SDK 和 Maven 运行时选择 JDK 17。Apple Silicon Mac 上本机 JDK 路径为 `/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home`。
2. 如已一键启动，先执行 `./dev.sh stop` 以释放端口，再执行 `./dev.sh infra`。
3. 运行或调试 [com.zzyl.RuoYiApplication](zzyl-admin/src/main/java/com/zzyl/RuoYiApplication.java)。使用 `zzyl-admin` 的类路径，将工作目录设为根 `pom.xml` 所在目录。这样 Spring 可以读取本机的 `.env`。
4. 在 IDEA 或 VS Code 中单独打开同级目录 [zzyl-vue3](../zzyl-vue3/)，在前端终端执行 `npm run dev`。首次安装或锁文件变化时先执行 `npm ci`。如果终端位于后端 `zzyl/`，可直接执行 `npm --prefix ../zzyl-vue3 run dev`。打开[管理端](http://127.0.0.1:5173/login)。
5. 调试结束后在 IDEA 和终端里停止手动启动的进程，再用 `./dev.sh stop` 停止容器。

## 连接信息

| 服务 | 本机地址 | 说明 |
| --- | --- | --- |
| Vue 3.4.31 | [登录页](http://127.0.0.1:5173/login) | Vite 5、Element Plus、Pinia，开发代理会移除 `/dev-api` 前缀 |
| Spring Boot 2.5.15 | [后端首页](http://127.0.0.1:8081/) | JDK 17 运行，Maven 以 Java 11 为编译目标 |
| Swagger | [示例接口](http://127.0.0.1:5173/dev-api/swagger-ui/index.html) | 当前初始框架展示了带 Swagger 注解的示例接口 |
| MySQL 8.4 | `127.0.0.1:13307` | 库名和用户名均为 `zzyl`，密码见 `.env` 的 `ZZYL_DB_PASSWORD` |
| Redis 6 | `127.0.0.1:16380` | DB 0，密码见 `ZZYL_REDIS_PASSWORD` |
| Druid | [数据源监控](http://127.0.0.1:5173/dev-api/druid/login.html) | 用户名 `zzyl`，密码见 `ZZYL_DRUID_PASSWORD` |

若端口已占用，先停止本项目，再在同一个终端中用环境变量指定端口，例如 `ZZYL_API_PORT=8082 VITE_PORT=5174 ./dev.sh start`。一键启动会同步设置前端代理。单独运行 Vite 时见[前端配置说明](../zzyl-vue3/README.md)。

## 项目结构和数据

- `zzyl-admin` 是启动入口，包含控制器和 [Spring 配置](zzyl-admin/src/main/resources/application.yml)。[数据库配置](zzyl-admin/src/main/resources/application-druid.yml) 使用本机独立账号。
- `zzyl-common` 提供公共类，`zzyl-framework` 负责框架配置与鉴权，`zzyl-system` 提供系统业务和 MyBatis 映射。
- `zzyl-generator` 提供代码生成，默认生成包为 `com.zzyl.system`，前端模板为 Vue 3 Element Plus。`zzyl-quartz` 提供定时任务。
- 在后端 `zzyl/` 中执行 `npm --prefix ../zzyl-vue3 run build` 可生成前端产物 `../zzyl-vue3/dist/`，执行 `mvn package` 可生成后端产物 `zzyl-admin/target/zzyl-admin.jar`。
- [Compose 配置](compose.yaml) 使用独立的 MySQL 数据卷 `zzyl_mysql-data`。空卷首次启动时会依次导入 [系统表](sql/ry_20240629.sql) 和 [Quartz 表](sql/quartz.sql)。**这两份 SQL 包含删表语句，已有数据的库不要重复导入。**
- `.env` 首次启动自动生成，已在 Git 中忽略。请保留这份文件与对应的数据卷，勿分享或提交。初始账号和课程版本仅供本机开发。
- 控制台日志在 `.local/backend.log` 和 `.local/frontend.log`，应用日志在 `.local/logs/`，上传文件默认保存在 `.local/uploads/`。

## 附件与阿里云 OSS

业务表只保存相对引用。未启用 OSS 时附件存放在 `.local/attachments/`，通过登录后的 `/common/attachments/` 接口取回。旧的 `/profile/upload/` 图片继续可读。富文本编辑器中的内嵌图片仍走原来的本地图片路径。

启用云存储时，在本机 `.env` 设置 `ZZYL_OSS_ENABLED=true`、`ZZYL_OSS_BUCKET`、`ZZYL_OSS_REGION`、`ZZYL_OSS_ENDPOINT`（对应地域的 HTTPS 服务域名）以及 `ZZYL_OSS_ENV`（默认 `dev`）。在启动后端的进程环境中提供 `OSS_ACCESS_KEY_ID` 和 `OSS_ACCESS_KEY_SECRET`，再运行 `./dev.sh restart`。从 IDEA 启动时也要让运行配置能读取这两个环境变量。密钥不要写入源码、前端或可提交的运行配置。

[zzyl-oss](zzyl-oss/) 使用私有对象。对象名形如 `zzyl/dev/nursing-project/2026/12/<随机标识>.png`。业务目录包括 `nursing-project`、`room-type`、`elder-photo`、`identity` 和 `contract`。每个环境要保持桶和前缀稳定。启用 OSS 后仍可访问原有本地附件。云端上传失败会提示错误，不会把失败的路径写入业务数据。

验证时在护理项目中上传一张测试图片，保存后刷新并重新打开修改弹窗，检查列表和表单都能显示图片。移除表单引用不会自动删除已上传的文件。

## 护理业务数据库

空数据卷由 Compose 自动导入增量脚本。已有数据库在 `zzyl/` 下按顺序执行下列命令，或在 IDEA 的 `zzyl` 数据源中执行对应文件。脚本可重复执行，不会删除业务数据。执行后重启后端并重新登录以刷新菜单和字典。

```bash
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"' < sql/03-nursing-project.sql
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"' < sql/04-nursing-project-menu.sql
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"' < sql/05-nursing-plan-level.sql
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"' < sql/06-nursing-plan-level-menu.sql
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"' < sql/07-nursing-dictionaries.sql
```

在 MySQL 8.4 上执行后，检查“服务管理”下的三个菜单。项目、计划和等级分别使用 `nursing_project_status`、`nursing_plan_status` 和 `nursing_level_status`，其中 `1` 表示启用，`0` 表示禁用。普通角色需要在角色管理中分配菜单和对应按钮权限。修改记录需要同时有查询和修改权限。路由练习页 [护理安排](http://127.0.0.1:5173/nursing/arrange) 保留直达地址，默认隐藏。

| 页面 | 数据表 | 验证方法 |
| --- | --- | --- |
| [护理项目](http://127.0.0.1:5173/nursing/project) | `nursing_project` | 新增服务、上传图片、按名称和状态查询 |
| [护理计划](http://127.0.0.1:5173/nursing/plan) | `nursing_plan`、`nursing_project_plan` | 选择多个项目，保存后再次编辑，检查时间、周期和频次 |
| [护理等级](http://127.0.0.1:5173/nursing/level) | `nursing_level` | 选择计划并保存费用，再新增等级时同一计划不可重复绑定 |

同一计划里的项目只选一次，多次执行用频次和执行时间表示。修改计划时，省略 `projectPlans` 会保留关联，传入空数组会清空关联。旧客户端仍可传 `nursingProjectPlanList`。删除已绑定的数据前，先修改或删除对应等级，再解除计划中的项目关联。删除计划会同时删除它的明细，保留项目本身。

执行 `mvn -pl zzyl-nursing-platform -am test` 可单独验证护理模块。角色权限、事务回滚、图片存储和 Excel 下载需在运行环境中联调。

## 房型、床位和入住数据

已有库按编号执行 [08 建表](sql/08-residence.sql) 和可选的 [09 教学示例](sql/09-residence-starter.sql)。首次启动空库会自动执行。房间通过房型 ID 关联价格。入住记录保存当时的床位和等级，费用配置和合同通过入住 ID 关联。床位状态 0 表示空闲，入住记录状态 0 表示在住。

09 脚本只在对应的一组表全部为空时插入数据。设施示例包含两层楼、四间房和六张床，护理示例包含两个项目、一份计划和一个等级。不会插入老人、家属、合同或入住记录。已有部分数据时，请在管理端补全对应配置。

已有库接着执行 [10 在住管理菜单](sql/10-facility-menu.sql)，重新登录后进入 [房型设置](http://127.0.0.1:5173/liveIn/houseSet) 和 [床位预览](http://127.0.0.1:5173/liveIn/floor)。先建立启用的房型，再依次添加楼层、房间、床位。停用房型后，空床不再出现在入住选择器里。已有住户仍可在床位预览中查看。

已有库执行 [11 入住及费用时间](sql/11-residence-time.sql)，将原先只记录日期的字段扩展到秒。旧值保留为当日零点。新库由 08 直接使用日期时间字段，11 会跳过这些列。

执行 [12 入住办理菜单](sql/12-check-in-menu.sql) 并重新登录。在 [入住办理](http://127.0.0.1:5173/enterQuit/checkIn) 可按姓名或完整身份证号查询，列表只显示当前在住记录和脱敏证件号。学习时请使用合成数据和测试附件。配置一个已启用的等级和一张可入住的空床后，即可发起申请。合同编号按 HT、十四位时间、四位秒内序号组成。五张表在同一事务内写入，文件上传在办理前完成。

普通角色按需分配列表、发起、详情三项权限。详情内含完整个人信息，查看已入住床位的住户详情也需要该权限。签约后可从详情核对本次入住的收费和合同，或在床位预览核对占用状态。

### 从页面跟到数据库

1. 打开 [护理项目](http://127.0.0.1:5173/nursing/project)，输入名称后点击搜索。[页面](../zzyl-vue3/src/views/nursing/project/index.vue) 把名称和页码交给 [listProject](../zzyl-vue3/src/api/nursing/project.js)。Vite 去掉 `/dev-api`，将请求转发给 `GET /nursing/project/list`。
2. [控制器](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/controller/NursingProjectController.java) 检查 `nursing:project:list` 权限并调用 `startPage()`。服务调用 [MyBatis 映射](zzyl-nursing-platform/src/main/resources/mapper/nursing/NursingProjectMapper.xml)，按名称模糊查询，按排序号和编号排序。
3. 列表返回 `rows` 和 `total`。点击修改会按编号请求详情，表单从 `data` 读取记录。提交时由后端记录操作人。

代码生成器使用 `com.zzyl.nursing` 包、`nursing` 模块和 Vue 3 Element Plus 模板。护理项目和等级使用单表模板。计划使用主子表模板，先导入 `nursing_project_plan`，再将其设为 `nursing_plan` 的子表，关联字段为 `plan_id`。新库只初始化运行所需的数据，生成器的配置记录可在“系统工具 → 代码生成”中自行导入。再次生成时选择下载压缩包，对比后合入，保留手写校验、关联处理及权限配置。

后端与前端分别保留了上游的 [MIT 许可证](LICENSE) 和 [前端 MIT 许可证](../zzyl-vue3/LICENSE)。

## 合同定时任务

已有库执行 [13 合同调度任务](sql/13-contract-jobs.sql) 一次，再执行 `./dev.sh restart`，若依会在启动时读取任务表。进入 [系统监控 → 定时任务](http://127.0.0.1:5173/monitor/job) 可立即执行并查看调度日志。合同任务按应用时区每天 01:00 触发，禁止并发。只有状态为 0 且当前时间在起止时间内的合同会变为 1，更新人记为 system。重复执行不会重写已生效的合同。

护理调度演示默认暂停，可在定时任务页短暂开启，查看五秒一次的日志后再暂停。独立的 Spring Task 示例由启动参数 `--zzyl.demo.spring-task=true` 控制，默认关闭。两项演示只记录日志。

## Redis 练习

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

分别验证字符串与条件写入、哈希字段、列表顺序、集合交并、有序集合分值和键的过期与删除。要手动练习可用 `docker compose exec redis redis-cli -n 9`，用 `SCAN 0 MATCH zzyl:exercise:*` 分批查看练习键。保留业务库和其他项目的数据。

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
