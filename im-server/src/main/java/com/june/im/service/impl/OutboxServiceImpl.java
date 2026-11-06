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
    private final MessageOutboxMapper mapper;
    private final MessageConverter converter;
    private final ApplicationEventPublisher events;

    public OutboxServiceImpl(MessageOutboxMapper mapper, @Qualifier("messageConverter") MessageConverter converter,
                             ApplicationEventPublisher events) {
        this.mapper = mapper;
        this.converter = converter;
        this.events = events;
    }

    /** 必须加入聊天记录的事务；序列化、插入失败均由调用方事务一起回滚。 */
    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(Long messageId, ReceiveMessage<?> message, String exchange, String routingKey) {
        String payload = new String(converter.toMessage(message, new MessageProperties()).getBody(),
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
        if (mapper.insert(outbox) != 1) {
            throw new IllegalStateException("本地消息保存失败");
        }
        events.publishEvent(new OutboxMessageCreated(outbox.getId()));
    }
}
