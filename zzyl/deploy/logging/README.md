# 使用 ELK 排查应用日志

先按[部署说明](../README.md)启动应用。在 `zzyl/` 执行下面的命令。日志栈使用独立的 Compose 项目，仅读取部署卷 `zzyl-deploy_app-logs`，不挂载附件或数据库。仅适用于受信任的单机环境。Elasticsearch 未启用认证，只接入内部网络。Kibana 只绑定回环地址。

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
