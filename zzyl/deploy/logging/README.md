# 使用 ELK 排查应用日志

先按[部署说明](../README.md)启动默认项目 `zzyl-deploy`，再在 `zzyl/` 执行以下命令。[日志栈](compose.yaml)使用独立的 Compose 项目 `zzyl-logging`，只读挂载固定卷 `zzyl-deploy_app-logs`，不挂载附件或数据库。即使设置了 `ZZYL_DEPLOY_PROJECT=zzyl-deploy-verify`，本页命令仍读取默认部署项目的日志。请勿据此判断回退演练或本地开发服务的状态。

仅适用于受信任的单机环境。Elasticsearch 未启用认证，只接入内部网络。Kibana 只绑定回环地址。

```bash
docker compose -f deploy/logging/compose.yaml config --quiet
docker compose -f deploy/logging/compose.yaml run --rm --no-deps logstash -t
docker compose -f deploy/logging/compose.yaml up -d
docker compose -f deploy/logging/compose.yaml ps
docker compose -f deploy/logging/compose.yaml exec -T elasticsearch curl -fsS 'http://localhost:9200/_cat/indices/zzyl-admin-*?v'
```

第二条命令在启动前校验管道，并运行过滤脚本中的样例。启动后等应用产生 INFO 或 ERROR 日志，确认索引的 `docs.count` 大于零。打开 [Kibana](http://127.0.0.1:5601)，在 Discover 创建 `zzyl-admin-*` 数据视图，选择 `@timestamp`。先查 `level : "INFO"`，再按时间范围筛选 `level : "ERROR" and stack_trace : *`，展开事件查看 `logger_name`、`method`、`line` 和多行异常栈。

[Logback](../../zzyl-admin/src/main/resources/logback.xml) 的行首只有时分秒。索引按采集时间 `@timestamp` 分日，`log_time` 保留应用时间。Logstash 首次读取最近 24 小时内更新的 sys-info、sys-error 文件，随后按卷内读取位置续传。它跳过 sys-user、格式异常的行和消息正文，只保留定位字段、异常类型及 Java 调用位置。原文仅在本机按时间与代码位置核查，分享前请脱敏。

若没有索引，运行 `docker compose -f deploy/logging/compose.yaml logs --tail=60 logstash elasticsearch`，依次确认部署卷存在、Elasticsearch 健康、管道已启动。排查结束后运行 `docker compose -f deploy/logging/compose.yaml stop`。索引和读取位置会保留，长期运行需另行设置索引保留策略。

## 护理选项缓存和调度看板

更新后端和 Logstash 过滤器，确认两者运行，再从 `zzyl/` 执行以下命令。看板需要 Python 3.9 或更高版本及现有 Docker Compose。默认输出终端表格，第二条命令生成可独立打开的 HTML 快照。

```bash
python3 -B deploy/logging/monitor.py
python3 -B deploy/logging/monitor.py --html > /tmp/qixun-monitor.html
```

[看板脚本](monitor.py)经 Compose 在 Elasticsearch 容器内查询最近 15 分钟的 `zzyl-admin-*`。只请求聚合结果，`size` 为 0，不需要开放端口。每次执行检查一次，未配置定时执行或外部通知。若要定期巡检，可让现有调度器每分钟运行第一条命令并收集退出码与终端输出。滑动窗口内可能连续命中同一次异常。

| 退出码 | 默认规则 | 建议操作 |
| --- | --- | --- |
| 0 | 有调度样本，本次未触发规则 | 核对各项任务的执行轮次，零次也可能表示作业停用 |
| 2 | 任意任务中断或部分失败至少一轮，任一缓存区域清理失败至少一次，或同一区域读取失败、写入失败和内容异常合计至少 3 次 | 查看命中项，按任务类别复查调度记录，或核对 Redis 状态和缓存格式 |
| 3 | 查询失败、超时、分片失败、聚合不完整或没有调度样本 | 检查日志栈、映射和作业启用情况。无调度样本但已知缓存告警时保留退出码 2 |

以上是初始巡检阈值。先核对业务量和调度频率，再按实际情况调整脚本中的 `WINDOW` 和 `ERROR_LIMIT`。导出 HTML 时也会返回上述退出码。按采集时间统计，首次补采或日志延迟可能令历史事件进入当前窗口。

### 指标口径

- 只接收 `qixun.metrics` 记录器发出的固定格式 INFO 事件。[过滤器](logback.rb)重新构建事件，仅保留采集时间、服务名、固定类别和数值。指标不含员工、长者、房间编号、缓存键值、任务参数、异常正文或访问日志。
- [护理缓存](../../zzyl-nursing-platform/src/main/java/com/zzyl/nursing/cache/NursingLookupCache.java)每次读取记录一个结果。命中率按 `HIT / (HIT + MISS + INVALID + READ_ERROR)` 计算。事务内直接查库记作 `BYPASS`。回填失败单独记作 `WRITE_ERROR`，不会重复增加读取分母。清理按触发区域和批次计数，等级和计划一起清理也只计一次。无有效读取时显示破折号。
- [Quartz 指标](../../zzyl-common/src/main/java/com/zzyl/common/utils/JobMetrics.java)在每轮任务方法退出时记录耗时，单位为毫秒，不包含写调度日志的时间。正常返回记作 `OK`。业务循环捕获异常后继续时，每个失败项调用一次 `JobMetrics.itemFailed()`，同线程正常结束的该轮记作 `PARTIAL`。方法异常退出记作 `FAILED`，保留此前已计数的失败项。未知任务统一归入 `OTHER`。手工刷新、未接入计数的内部异常和仍在运行的任务不会产生部分失败指标。
- Kibana Discover 刷新数据视图后，可用 `qx_kind.keyword : "JOB" and qx_result.keyword : ("FAILED" or "PARTIAL")` 核对失败轮次，展开 `qx_scope`、`qx_duration_ms` 和 `qx_failed_items`。用 `qx_kind.keyword : "CACHE" and qx_scope.keyword : "ROOM"` 核对房间价格缓存。若结果为空，请先确认新索引中的类别字段有 `.keyword` 子字段，耗时和失败项为数值。

### 离线复现

以下测试只用合成数据。在 `zzyl/` 按顺序执行，Maven 需要本机已缓存依赖和 JDK 17。[GitHub Actions](../../../.github/workflows/ci.yml) 的 `Database Integration` 执行下方 Ruby 和 Python 测试，分别用简化事件对象检查过滤器、用模拟聚合结果检查巡检规则。CI 不启动 ELK。完整 Logstash 配置校验和索引采集验证见本页开头。

```bash
mvn -o -pl zzyl-admin -am -Dtest=OperationMetricsTest,NursingLookupCacheTest -Dsurefire.failIfNoSpecifiedTests=false test
ruby deploy/logging/test_logback.rb
python3 -B -m unittest discover -s deploy/logging -p 'test_*.py'
```

以下示例只向看板传递合成聚合结果，不连接 Docker 或 Elasticsearch。预期房间价格命中率为 80.0%，护理排期 13 轮中有 1 轮部分失败，捕获 2 个失败项，退出码为 2。去掉 `, PARTIAL=1` 后再执行，预期退出码为 0。

```bash
cd deploy/logging
python3 -B - <<'PY' | python3 -B monitor.py --offline
import json
from test_monitor import response, record
data = response()
record(data, "ROOM", HIT=8, MISS=2, BYPASS=3, CLEAR=1)
record(data, "CARE", OK=12, PARTIAL=1)
print(json.dumps(data))
PY
echo "$?"
```
