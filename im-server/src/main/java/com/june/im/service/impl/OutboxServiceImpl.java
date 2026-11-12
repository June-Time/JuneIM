package com.june.im.service.impl;

import com.june.im.entity.MessageOutbox;
import com.june.im.mapper.MessageOutboxMapper;
import com.june.im.model.message.ReceiveMessage;
import com.june.im.contract.OutboxMessageCreated;
import com.june.im.service.OutboxService;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

@Service
public class OutboxServiceImpl implements OutboxService {
    private final MessageOutboxMapper messageOutboxMapper;
    private final MessageConverter messageConverter;
    private final ApplicationEventPublisher applicationEventPublisher;

    public OutboxServiceImpl(MessageOutboxMapper messageOutboxMapper,
                             @Qualifier("messageConverter") MessageConverter messageConverter,
                             ApplicationEventPublisher applicationEventPublisher) {
        this.messageOutboxMapper = messageOutboxMapper;
        this.messageConverter = messageConverter;
        this.applicationEventPublisher = applicationEventPublisher;
    }

    /** 必须加入聊天记录的事务；序列化、插入失败均由调用方事务一起回滚。 */
    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(Long messageId, ReceiveMessage<?> message, String exchange, String routingKey) {
        String payload = new String(messageConverter.toMessage(message, new MessageProperties()).getBody(),
                StandardCharsets.UTF_8);
        LocalDateTime now = LocalDateTime.now();
        MessageOutbox outbox = MessageOutbox.builder()
                .messageType(message.getType())
                .messageId(messageId)
                .exchangeName(exchange)
                .routingKey(routingKey)
                .payload(payload)
                .status(0)
                .attemptCount(0)
                .nextRetryTime(now)
                .createTime(now)
                .updateTime(now)
                .build();
        if (messageOutboxMapper.insert(outbox) != 1) {
            throw new IllegalStateException("本地消息保存失败");
        }
        applicationEventPublisher.publishEvent(new OutboxMessageCreated(outbox.getId()));
    }
}
