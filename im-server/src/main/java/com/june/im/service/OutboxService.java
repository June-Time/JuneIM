package com.june.im.service;

import com.june.im.model.message.ReceiveMessage;

public interface OutboxService {
    void enqueue(Long messageId, ReceiveMessage<?> message, String exchange, String routingKey);
}
