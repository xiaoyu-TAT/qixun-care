# 仅索引定位问题所需的字段，跳过访问日志和无法识别的行。
def filter(event)
  text = event.get("message").to_s
  header = /\A(\d\d:\d\d:\d\d\.\d{3}) \[[^\]\n]+\] (INFO|ERROR) +([\w.$-]+) - \[([\w$<>?-]+),([0-9?-]+)\] - /.match(text)
  return [] unless header && header[3] != "sys-user"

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
