package com.june.im.common.constant;

import io.netty.util.AttributeKey;

public class ChannelAttrKey {

    public static final AttributeKey<Long> USER_ID = AttributeKey.newInstance("userId");

    public static final AttributeKey<String> SESSION_ID = AttributeKey.newInstance("sessionId");

    public static final AttributeKey<String> USERNAME = AttributeKey.newInstance("username");

}
