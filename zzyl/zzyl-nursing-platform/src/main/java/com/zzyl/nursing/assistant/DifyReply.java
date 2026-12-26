package com.zzyl.nursing.assistant;

import static java.nio.charset.StandardCharsets.UTF_8;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** 流式回复与历史消息采用同一套可见文本规则，每条回复独立处理。 */
final class DifyReply
{
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern HIDDEN = Pattern.compile(
        "(?i)</?(?:think|thinking|reasoning|analysis|tool_call|tool_calls|tool_response|tool_result)(?:\\s[^>]*)?>");
    private final StringBuilder tag = new StringBuilder();
    private int hiddenDepth;
    private String taskId;

    static void stream(InputStream input, OutputStream output) throws IOException
    {
        read(input, output, null);
    }

    static String brief(InputStream input) throws IOException
    {
        var answer = new StringBuilder();
        read(input, null, answer);
        return answer.toString().strip();
    }

    private static void read(InputStream input, OutputStream output, StringBuilder answer) throws IOException
    {
        BufferedReader reader = new BufferedReader(new InputStreamReader(input, UTF_8));
        DifyReply reply = new DifyReply();
        String conversationId = "";
        String messageId = "";
        boolean sentIdentity = false;
        int received = 0;
        String line;
        while ((line = reader.readLine()) != null)
        {
            if (answer != null && (received += line.length()) > 131072) throw DifyClient.unavailable();
            if (!line.startsWith("data:")) continue;
            JsonNode item = JSON.readTree(line.substring(5));
            if (item == null) throw DifyClient.unavailable();
            String event = item.path("event").asText();
            if (reply.taskId == null) reply.taskId = item.path("task_id").textValue();
            if (conversationId.isEmpty()) conversationId = item.path("conversation_id").asText("");
            if (messageId.isEmpty()) messageId = item.path("message_id").asText("");
            if ("message".equals(event) || "agent_message".equals(event))
            {
                String text = reply.accept(item.path("answer").asText(""));
                if (text.isEmpty()) continue;
                if (answer != null)
                {
                    if (answer.length() + text.length() > 1024) throw DifyClient.unavailable();
                    answer.append(text);
                    continue;
                }
                // 首段正文带上会话编号，中途停止后仍能在同一会话追问。
                if (!sentIdentity && !conversationId.isEmpty())
                {
                    reply.forward(output, Map.of("event", "delta", "answer", text,
                        "conversationId", conversationId, "messageId", messageId));
                    sentIdentity = true;
                }
                else
                {
                    reply.forward(output, Map.of("event", "delta", "answer", text));
                }
            }
            else if ("message_end".equals(event))
            {
                String tail = reply.tail();
                if (answer != null)
                {
                    if (answer.length() + tail.length() > 1024) throw DifyClient.unavailable();
                    answer.append(tail);
                    return;
                }
                if (!tail.isEmpty()) reply.forward(output, Map.of("event", "delta", "answer", tail));
                reply.forward(output, Map.of("event", "end", "conversationId", conversationId,
                    "messageId", messageId, "sources", sources(item.path("metadata"))));
                return;
            }
            else if ("error".equals(event))
            {
                throw DifyClient.unavailable();
            }
        }
        // 连接提前中断时，不能将不完整的回答标记为成功。
        throw DifyClient.unavailable();
    }

    static void send(OutputStream output, Map<String, ?> event) throws IOException
    {
        output.write(("data: " + JSON.writeValueAsString(event) + "\n\n").getBytes(UTF_8));
        output.flush();
    }

    // 区分浏览器断开和上游读取失败，已断开的响应不能再次写入错误事件。
    private void forward(OutputStream output, Map<String, ?> event)
    {
        try
        {
            send(output, event);
        }
        catch (IOException e)
        {
            throw new Disconnected(taskId);
        }
    }

    static final class Disconnected extends RuntimeException
    {
        private static final long serialVersionUID = 1L;
        final String taskId;

        Disconnected(String taskId)
        {
            this.taskId = taskId;
        }
    }

    static Set<String> sources(JsonNode item)
    {
        Set<String> names = new LinkedHashSet<>();
        for (JsonNode resource : item.path("retriever_resources"))
        {
            String name = resource.path("document_name").asText("").strip();
            if (!name.isEmpty()) names.add(name);
        }
        return names;
    }

    static String visible(String answer)
    {
        DifyReply reply = new DifyReply();
        return reply.accept(answer) + reply.tail();
    }

    private String accept(String fragment)
    {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < fragment.length(); i++)
        {
            char ch = fragment.charAt(i);
            // 标签可能跨多个事件，遇到右尖括号才能判断是否为思考内容。
            if (ch == '<')
            {
                if (hiddenDepth == 0) text.append(tag);
                tag.setLength(0);
                tag.append(ch);
            }
            else if (tag.length() > 0)
            {
                tag.append(ch);
                if (ch != '>') continue;
                if (HIDDEN.matcher(tag).matches())
                {
                    hiddenDepth = tag.charAt(1) == '/' ? Math.max(0, hiddenDepth - 1) : hiddenDepth + 1;
                }
                else if (hiddenDepth == 0)
                {
                    text.append(tag);
                }
                tag.setLength(0);
            }
            else if (hiddenDepth == 0)
            {
                text.append(ch);
            }
        }
        return text.toString();
    }

    private String tail()
    {
        return hiddenDepth == 0 ? tag.toString() : "";
    }
}
