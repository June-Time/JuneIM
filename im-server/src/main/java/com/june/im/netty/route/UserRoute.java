package com.june.im.netty.route;

import lombok.Builder;

/** Redis 中的连接归属；所有比较操作必须同时匹配节点和会话。 */
@Builder
public record UserRoute(String nodeId, String sessionId) {
    public String value() {
        return nodeId + ":" + sessionId;
    }

    public static UserRoute parse(String value) {
        if (value == null) {
            return null;
        }
        String[] parts = value.split(":", 2);
        return UserRoute.builder()
                .nodeId(parts[0])
                .sessionId(parts[1])
                .build();
    }
}
