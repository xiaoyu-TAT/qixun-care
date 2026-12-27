# 仅索引定位问题所需的字段，跳过访问日志和无法识别的行。
def filter(event)
  text = event.get("message").to_s
  header = /\A(\d\d:\d\d:\d\d\.\d{3}) \[[^\]\n]+\] (INFO|ERROR) +([\w.$-]+) - \[([\w$<>?-]+),([0-9?-]+)\] - /.match(text)
  return [] unless header && header[3] != "sys-user"

  if header[3] == "qixun.metrics"
    return [] unless header[2] == "INFO"
    return metric(event.get("@timestamp"), text[header.end(0)..-1])
  end

  # 只保留 Java 异常类型和调用位置，不传递请求内容、异常详情或 event.original。
  frames = text.scan(/^[ \t]*(?:Caused by: |Suppressed: )?([\w.$]+(?:Exception|Error))(?=:|$)|^[ \t]+at ([\w.$<>\/]+\([\w.$]+\.java:\d+\))/)
  fields = {
    "@timestamp" => event.get("@timestamp"), "service" => "zzyl-admin",
    "log_time" => header[1], "level" => header[2], "logger_name" => header[3],
    "method" => header[4], "line" => header[5]
  }
  fields["stack_trace"] = frames.flatten.compact.join("\n") unless frames.empty?
  [LogStash::Event.new(fields)]
end

# 整条匹配后重建事件。拒绝附加字段和多行正文，不转发原事件。
def metric(timestamp, message)
  fields = { "@timestamp" => timestamp, "service" => "zzyl-admin" }
  cache = /\AQX_METRIC CACHE (LEVEL|PLAN|PROJECT|ROOM) (HIT|MISS|BYPASS|INVALID|READ_ERROR|WRITE_ERROR|CLEAR|CLEAR_ERROR)\z/.match(message)
  if cache
    fields.merge!("qx_kind" => "CACHE", "qx_scope" => cache[1], "qx_result" => cache[2])
  else
    job = /\AQX_METRIC JOB (CARE|CONTRACT|IOT|DELIVERY|HEARTBEAT|OTHER) (OK|PARTIAL|FAILED) ([0-9]{1,13}) ([0-9]{1,10})\z/.match(message)
    return [] unless job
    failed = job[4].to_i
    return [] if failed > 2147483647 || (job[2] == "OK" && failed != 0) || (job[2] == "PARTIAL" && failed == 0)
    fields.merge!("qx_kind" => "JOB", "qx_scope" => job[1], "qx_result" => job[2],
                  "qx_duration_ms" => job[3].to_i, "qx_failed_items" => failed)
  end
  [LogStash::Event.new(fields)]
end

test "keep Java locations without raw values" do
  in_event do
    { "message" => "09:10:11.123 [main] ERROR c.z.Demo - [load,17] - private\njava.lang.Exception: private\n\tat c.z.Demo.load(Demo.java:17)",
      "event" => { "original" => "private" } }
  end
  expect("keeps one sanitized stack trace") do |events|
    events.size == 1 && events.first.get("stack_trace") == "java.lang.Exception\nc.z.Demo.load(Demo.java:17)" &&
      !events.first.to_hash.to_s.include?("private")
  end
end

test "ignore login records" do
  in_event { { "message" => "09:10:11.123 [main] INFO  sys-user - [run,17] - private" } }
  expect("drops access logs") { |events| events.empty? }
end

test "仅导出匿名指标字段" do
  in_event { { "message" => "09:10:11.123 [worker] INFO  qixun.metrics - [measure,48] - QX_METRIC JOB CARE PARTIAL 27 1" } }
  expect("识别任务与毫秒数") do |events|
    events.size == 1 && events.first.get("qx_scope") == "CARE" && events.first.get("qx_duration_ms") == 27 &&
      events.first.get("qx_failed_items") == 1 && events.first.get("message").nil?
  end
end

test "含额外字段的指标不入库" do
  in_event { { "message" => "09:10:11.123 [worker] INFO  qixun.metrics - [load,82] - QX_METRIC CACHE ROOM HIT extra" } }
  expect("丢弃整条事件") { |events| events.empty? }
end
