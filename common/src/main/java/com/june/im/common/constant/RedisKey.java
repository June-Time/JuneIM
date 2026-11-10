package com.june.im.common.constant;

public class RedisKey {
    public static final String HEARTBEAT_KEY = "im:heartbeat:";
    public static final String PRIVATE_MESSAGE_LOCK = "im:lock:message:private:";
    public static final String GROUP_MESSAGE_LOCK = "im:lock:message:group:";
    public static final String PRIVATE_MESSAGE_SEQUENCE = "im:seq:message:private:";
    public static final String GROUP_MESSAGE_SEQUENCE = "im:seq:message:group:";
    public static final String GROUP_MESSAGE_READ_POSITION = "im:read:group:position:";
}
