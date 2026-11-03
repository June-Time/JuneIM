package com.june.im.common.constant;

import io.netty.util.AttributeKey;

public class ChannelAttrKey {

    public static final AttributeKey<Long> USER_ID = AttributeKey.newInstance("userId");

    public static final AttributeKey<Long> CHANNEL_ID = AttributeKey.newInstance("channelId");

    public static final AttributeKey<String> USERNAME = AttributeKey.newInstance("username");

    public static final AttributeKey<Long> HEARTBEAT_TIME = AttributeKey.newInstance("heartbeatTime");
}
