package com.june.im.common.constant;

public class RabbitMqConstant {
    public static final String EXCHANGE_DIRECT_NAME = "im.exchange.direct";
    public static final String EXCHANGE_TOPIC_NAME = "im.exchange.topic";

    public static final String PRIVATE_MESSAGE_QUEUE = "im.message.private.queue";
    public static final String PRIVATE_MESSAGE_ROUTING_KEY = "im.message.private";

    public static final String GROUP_MESSAGE_QUEUE = "im.message.group.queue";
    public static final String GROUP_MESSAGE_ROUTING_KEY = "im.message.group";

    public static final String NETTY_NODE_QUEUE_PREFIX = "im.netty.node.";
    public static final String PRIVATE_ROUTER_LISTENER = "privateMessageRouter";
    public static final String GROUP_ROUTER_LISTENER = "groupMessageRouter";
    public static final String NETTY_NODE_LISTENER = "nettyNodeListener";

}
