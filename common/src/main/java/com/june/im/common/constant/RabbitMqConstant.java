package com.june.im.common.constant;

public class RabbitMqConstant {
    public static final String EXCHANGE_DIRECT_NAME = "im.exchange.direct";
    public static final String EXCHANGE_TOPIC_NAME = "im.exchange.topic";

    public static final String PRIVATE_MESSAGE_QUEUE = "im.message.private.queue";
    public static final String PRIVATE_MESSAGE_ROUTING_KEY = "im.message.private";

    public static final String GROUP_MESSAGE_QUEUE = "im.message.group.queue";
    public static final String GROUP_MESSAGE_ROUTING_KEY = "im.message.group";

    public static final String PRIVATE_MESSAGE_RESULT_QUEUE = "im.result.private.queue";
    public static final String PRIVATE_MESSAGE_RESULT_ROUTING_KEY = "im.result.private";

    public static final String GROUP_MESSAGE_RESULT_QUEUE = "im.result.group.queue";
    public static final String GROUP_MESSAGE_RESULT_ROUTING_KEY = "im.result.group";
}
