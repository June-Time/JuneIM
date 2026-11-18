package com.june.im.netty.route;

import cn.hutool.json.JSONUtil;
import com.june.im.common.constant.RabbitMqConstant;
import com.june.im.config.properties.NettyProperties;
import com.june.im.model.message.NodeRouteMessage;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Service
@RequiredArgsConstructor
public class NodeMessagePublisher {
    private final RabbitTemplate rabbitTemplate;
    private final NettyProperties nettyProperties;

    public void publish(String nodeId, NodeRouteMessage envelope, String messageId) {
        MessageProperties messageProperties = new MessageProperties();
        messageProperties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        messageProperties.setContentEncoding(StandardCharsets.UTF_8.name());
        // 节点队列是临时队列，持久聊天记录仍由数据库和原 Outbox 负责。
        messageProperties.setDeliveryMode(MessageDeliveryMode.NON_PERSISTENT);
        messageProperties.setMessageId(messageId);
        Message message = new Message(JSONUtil.toJsonStr(envelope).getBytes(StandardCharsets.UTF_8), messageProperties);
        CorrelationData correlation = new CorrelationData(UUID.randomUUID().toString());
        try {
            rabbitTemplate.send(RabbitMqConstant.EXCHANGE_DIRECT_NAME, nodeId, message, correlation);
            CorrelationData.Confirm confirm = correlation.getFuture()
                    .get(nettyProperties.getRouting().getConfirmTimeoutMs(), TimeUnit.MILLISECONDS);
            if (correlation.getReturned() != null) {
                throw new AmqpException("节点消息被退回, replyCode = " + correlation.getReturned().getReplyCode());
            }
            if (!confirm.ack()) {
                throw new AmqpException("节点消息发布收到NACK");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AmqpException("节点消息发布被中断");
        } catch (TimeoutException | ExecutionException exception) {
            throw new AmqpException("节点消息发布失败, exceptionType = " + exception.getClass().getSimpleName());
        }
    }
}
