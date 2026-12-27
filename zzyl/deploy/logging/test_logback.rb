# 使用合成事件调用真实过滤器，不启动 Logstash 或读取日志。
module LogStash
  class Event
    def initialize(fields)
      @fields = fields
    end

    def get(key)
      @fields[key]
    end

    def to_hash
      @fields
    end
  end
end

def test(name)
  yield
  puts "通过 #{name}"
end

def in_event
  @event = LogStash::Event.new(yield)
end

def expect(description)
  raise description unless yield(filter(@event))
end

require_relative "logback"

def metrics(body, logger = 'qixun.metrics')
  event = LogStash::Event.new({
    "@timestamp" => "2026-05-01T00:00:00Z",
    "message" => "08:00:00.017 [worker] INFO  #{logger} - [load,93] - QX_METRIC #{body}",
    "event" => { "original" => "合成内容" }
  })
  filter(event).map(&:to_hash)
end

test "仅保留固定标签和数值" do
  job = metrics("JOB CARE PARTIAL 130 2")
  raise unless job == [{
    "@timestamp" => "2026-05-01T00:00:00Z", "service" => "zzyl-admin",
    "qx_kind" => "JOB", "qx_scope" => "CARE", "qx_result" => "PARTIAL",
    "qx_duration_ms" => 130, "qx_failed_items" => 2
  }]
  cache = metrics("CACHE LEVEL READ_ERROR").first
  raise unless cache["qx_scope"] == "LEVEL" && cache["qx_result"] == "READ_ERROR"
  raise if cache.key?("qx_duration_ms") || cache.to_s.include?("合成内容")
end

test "拒绝未知标签、额外内容、越界数值、非指标来源" do
  ["CACHE ROOM MISS\n附加正文", "CACHE ROOM HIT 42", "CACHE ROOM OTHER", "CACHE CODE HIT",
   "JOB OTHER OK 8 1", "JOB CARE PARTIAL 0 0", "JOB CARE OK 600 -1",
   "JOB CARE FAILED 999999999999999999999 0", "JOB CUSTOM FAILED 31 1"].each do |body|
    raise unless metrics(body).empty?
  end
  raise if metrics("CACHE ROOM MISS", "c.z.Other").any? { |event| event.key?("qx_kind") }
end
