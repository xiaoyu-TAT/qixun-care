package com.zzyl.nursing.iot;

import java.util.concurrent.Future;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import java.util.concurrent.TimeUnit;
import javax.jms.BytesMessage;
import javax.jms.Connection;
import javax.jms.JMSException;
import javax.jms.Message;
import javax.jms.MessageConsumer;
import javax.jms.Session;
import javax.jms.TextMessage;
import java.nio.charset.StandardCharsets;
import lombok.extern.slf4j.Slf4j;
import org.apache.qpid.jms.JmsConnectionFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/**
 * 接收 IoTDA 队列中的属性上报，在上报处理完成后确认消息。
 *
 * @author zzyl
 */
@Component
@Slf4j
public class IotAmqpConsumer implements SmartLifecycle
{
    private final IotSettings settings;
    private final PropertyReportParser parser;
    private final ReportService service;
    private final ThreadPoolTaskExecutor executor;
    private volatile Future<?> task;

    public IotAmqpConsumer(IotSettings settings, PropertyReportParser parser, ReportService service,
                           @Qualifier("threadPoolTaskExecutor") ThreadPoolTaskExecutor executor)
    {
        this.settings = settings;
        this.parser = parser;
        this.service = service;
        this.executor = executor;
    }

    @Override
    public synchronized void start()
    {
        if (isRunning() || !settings.isAmqpEnabled() || settings.getEndpoint().isBlank()
                || settings.getAmqpKey().isBlank() || settings.getAmqpCode().isBlank()
                || settings.getQueue().isBlank() || settings.getInstanceId().isBlank())
        {
            return;
        }
        task = executor.submit(this::listen);
    }

    @Override
    public synchronized void stop()
    {
        if (task != null)
        {
            task.cancel(true);
        }
        task = null;
    }

    @Override
    public boolean isRunning()
    {
        return task != null && !task.isDone();
    }

    private void listen()
    {
        while (!Thread.currentThread().isInterrupted())
        {
            try
            {
                consume();
                return;
            }
            catch (JMSException | RuntimeException e)
            {
                if (!isRunning())
                {
                    return;
                }
                log.warn("S IoTDA 队列接收中断，15 秒后重连，异常类型={}", e.getClass().getSimpleName());
                try
                {
                    TimeUnit.SECONDS.sleep(15);
                }
                catch (InterruptedException stop)
                {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    private void consume() throws JMSException
    {
        // 重连时必须重新生成带当前毫秒时间戳的用户名，不能复用旧连接的凭证。
        try (Connection connection = connect();
             Session session = connection.createSession(false, Session.CLIENT_ACKNOWLEDGE);
             MessageConsumer consumer = session.createConsumer(session.createQueue(settings.getQueue())))
        {
            connection.start();
            log.info("IoTDA 属性上报队列已连接");
            while (!Thread.currentThread().isInterrupted())
            {
                Message message = consumer.receive(2000);
                if (message != null)
                {
                    process(message);
                }
            }
        }
    }

    private Connection connect() throws JMSException
    {
        String url = "amqps://" + settings.getEndpoint() + ":5671?amqp.vhost=default"
            + "&amqp.idleTimeout=8000&amqp.saslMechanisms=PLAIN&jms.prefetchPolicy.queuePrefetch=20";
        JmsConnectionFactory factory = new JmsConnectionFactory(url);
        factory.setConnectTimeout(10000);
        factory.setRequestTimeout(10000);
        factory.setCloseTimeout(3000);
        String username = "accessKey=" + settings.getAmqpKey() + "|timestamp=" + System.currentTimeMillis()
            + "|instanceId=" + settings.getInstanceId();
        return factory.createConnection(username, settings.getAmqpCode());
    }

    void process(Message message) throws JMSException
    {
        String body = null;
        if (message instanceof BytesMessage)
        {
            byte[] bytes = message.getBody(byte[].class);
            if (bytes != null)
            {
                body = new String(bytes, StandardCharsets.UTF_8);
            }
        }
        else if (message instanceof TextMessage)
        {
            body = ((TextMessage) message).getText();
        }

        // 事务提交后才确认消息。写入失败时关闭会话，由队列重新投递。
        if (body != null)
        {
            parser.parse(body).ifPresent(service::accept);
        }
        message.acknowledge();
    }
}
