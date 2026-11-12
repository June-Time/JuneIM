package com.june.im.netty.manager;

import com.june.im.common.constant.ChannelAttrKey;
import io.netty.channel.Channel;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 只维护本进程的具体连接，用户的当前连接归属统一以 Redis 为准。 */
@Component
public class ConnectManager {
    private final Map<String, Channel> channels = new ConcurrentHashMap<>();

    public void bind(Long userId, String sessionId, Channel channel) {
        channel.attr(ChannelAttrKey.USER_ID).set(userId);
        channel.attr(ChannelAttrKey.SESSION_ID).set(sessionId);
        channels.put(sessionId, channel);
    }

    public Channel getChannel(Long userId, String sessionId) {
        Channel channel = channels.get(sessionId);
        return channel != null && userId.equals(channel.attr(ChannelAttrKey.USER_ID).get()) ? channel : null;
    }

    public void removeChannel(String sessionId) {
        channels.remove(sessionId);
    }

    public void close(Long userId, String sessionId) {
        Channel channel = getChannel(userId, sessionId);
        if (channel != null) {
            channel.close();
        }
    }

    /** 返回当前连接快照，供停机清理使用。 */
    public Map<String, Channel> getChannels() {
        return Map.copyOf(channels);
    }
}
