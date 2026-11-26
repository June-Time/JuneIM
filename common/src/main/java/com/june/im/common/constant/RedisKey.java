package com.june.im.common.constant;

public class RedisKey {
    public static final String USER_ROUTE = "im:route:user:";
    public static final String MESSAGE_WRITE_DONE = "im:message:write:done:";
    public static final String MESSAGE_WRITE_LOCK = "im:message:write:lock:";
    public static final String PRIVATE_MESSAGE_LOCK = "im:lock:message:private:";
    public static final String GROUP_MESSAGE_LOCK = "im:lock:message:group:";
    public static final String PRIVATE_MESSAGE_SEQUENCE = "im:seq:message:private:";
    public static final String GROUP_MESSAGE_SEQUENCE = "im:seq:message:group:";
    public static final String PRIVATE_MESSAGE_READ_POSITION = "im:read:private:position:";
    public static final String GROUP_MESSAGE_READ_POSITION = "im:read:group:position:";
}
