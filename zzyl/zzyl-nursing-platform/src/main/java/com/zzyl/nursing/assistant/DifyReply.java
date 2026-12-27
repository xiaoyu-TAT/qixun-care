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

/**
 * 流式回复与历史消息采用同一套可见文本规则，每条回复独立处理。
 *
 * @author zzyl
 */
final class DifyReply
{
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String RETRIEVER_RESOURCES_FIELD = "retriever_resources";
    private static final String EVENT_DATA_PREFIX = "data:";
    private static final int MAX_BRIEF_STREAM_LENGTH = 131072;
    private static final int MAX_BRIEF_LENGTH = 1024;
    private static final Pattern HIDDEN = Pattern.compile(
        "(?i)</?(?:think|thinking|reasoning|analysis|tool_call|tool_calls|tool_response|tool_result)(?:\\s[^>]*)?>");
    private final StringBuilder tag = new StringBuilder();
    private int hiddenDepth;
    private String taskId;
    private String conversationId = "";
    private String messageId = "";

    static void stream(InputStream input, OutputStream output) throws IOException
    {
        new DifyReply().read(input, output, null);
    }

    static String brief(InputStream input) throws IOException
    {
        var answer = new StringBuilder();
        new DifyReply().read(input, null, answer);
        return answer.toString().strip();
    }

    private void read(InputStream input, OutputStream output, StringBuilder answer) throws IOException
    {
        BufferedReader reader = new BufferedReader(new InputStreamReader(input, UTF_8));
        boolean sentIdentity = false;
        int received = 0;
        String line;
        while ((line = reader.readLine()) != null)
        {
            if (answer != null && (received += line.length()) > MAX_BRIEF_STREAM_LENGTH)
            {
                throw DifyClient.unavailable();
            }
            if (!line.startsWith(EVENT_DATA_PREFIX))
            {
                continue;
            }
            JsonNode item = JSON.readTree(line.substring(EVENT_DATA_PREFIX.length()));
            if (item == null)
            {
                throw DifyClient.unavailable();
            }
            String event = item.path("event").asText();
            captureIds(item);
            if ("message".equals(event) || "agent_message".equals(event))
            {
                String text = accept(item.path("answer").asText(""));
                if (text.isEmpty())
                {
                    continue;
                }
                if (answer != null)
                {
                    appendBrief(answer, text);
                    continue;
                }
                // 首段正文带上会话编号，中途停止后仍能在同一会话追问。
                if (!sentIdentity && !conversationId.isEmpty())
                {
                    forward(output, Map.of("event", "delta", "answer", text,
                        "conversationId", conversationId, "messageId", messageId));
                    sentIdentity = true;
                }
                else
                {
                    forward(output, Map.of("event", "delta", "answer", text));
                }
            }
            else if ("message_end".equals(event))
            {
                String trailingText = tail();
                if (answer != null)
                {
                    appendBrief(answer, trailingText);
                    return;
                }
                if (!trailingText.isEmpty())
                {
                    forward(output, Map.of("event", "delta", "answer", trailingText));
                }
                forward(output, Map.of("event", "end", "conversationId", conversationId,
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

    /** 任务、会话和消息编号可能分散在不同事件中，各自保留首次取得的值。 */
    private void captureIds(JsonNode item)
    {
        if (taskId == null)
        {
            taskId = item.path("task_id").textValue();
        }
        if (conversationId.isEmpty())
        {
            conversationId = item.path("conversation_id").asText("");
        }
        if (messageId.isEmpty())
        {
            messageId = item.path("message_id").asText("");
        }
    }

    private static void appendBrief(StringBuilder answer, String fragment)
    {
        if (answer.length() + fragment.length() > MAX_BRIEF_LENGTH)
        {
            throw DifyClient.unavailable();
        }
        answer.append(fragment);
    }

    static void send(OutputStream output, Map<String, ?> event) throws IOException
    {
        output.write((EVENT_DATA_PREFIX + " " + JSON.writeValueAsString(event) + "\n\n").getBytes(UTF_8));
        output.flush();
    }

    /** 区分浏览器断开和上游读取失败，已断开的响应不能再次写入错误事件。 */
    private void forward(OutputStream output, Map<String, ?> event)
    {
        try
        {
            send(output, event);
        }
        catch (IOException e)
        {
            throw new DisconnectedException(taskId);
        }
    }

    static final class DisconnectedException extends RuntimeException
    {
        private static final long serialVersionUID = 1L;
        final String taskId;

        DisconnectedException(String taskId)
        {
            this.taskId = taskId;
        }
    }

    static Set<String> sources(JsonNode item)
    {
        Set<String> names = new LinkedHashSet<>();
        for (JsonNode resource : item.path(RETRIEVER_RESOURCES_FIELD))
        {
            String name = resource.path("document_name").asText("").strip();
            if (!name.isEmpty())
            {
                names.add(name);
            }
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
                if (hiddenDepth == 0)
                {
                    text.append(tag);
                }
                tag.setLength(0);
                tag.append(ch);
            }
            else if (tag.length() > 0)
            {
                tag.append(ch);
                if (ch != '>')
                {
                    continue;
                }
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
