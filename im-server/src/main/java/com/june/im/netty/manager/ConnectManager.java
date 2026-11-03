package com.june.im.netty.manager;

import com.june.im.common.constant.ChannelAttrKey;
import io.netty.channel.Channel;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class ConnectManager {

    private final AtomicLong channelIdGenerator = new AtomicLong();

    private final Map<Long, Channel> channelMap = new ConcurrentHashMap<>();

    private final Map<Long, Long> userChannelIdMap = new ConcurrentHashMap<>();

    /**
     * 为连接分配自增 ID 并绑定用户路由。
     *
     * @param userId
     * @param channel
     */
    public long bind(Long userId, Channel channel){
        Long previousChannelId = channel.attr(ChannelAttrKey.CHANNEL_ID).get();
        if (previousChannelId != null) {
            removeChannel(previousChannelId);
        }

        long channelId = channelIdGenerator.incrementAndGet();
        channel.attr(ChannelAttrKey.CHANNEL_ID).set(channelId);
        channelMap.put(channelId, channel);
        userChannelIdMap.put(userId, channelId);
        return channelId;
    }

    /**
     * 根据用户 ID 获取当前连接。
     *
     * @param userId
     * @return
     */
    public Channel getChannelByUserId(Long userId){
        Long channelId = userChannelIdMap.get(userId);
        return channelId == null ? null : channelMap.get(channelId);
    }

    /**
     * 移除指定连接，并在它仍是用户当前连接时清理用户索引。
     *
     * @param channelId
     */
    public void removeChannel(Long channelId) {
        Channel channel = channelMap.remove(channelId);
        if (channel != null) {
            Long userId = channel.attr(ChannelAttrKey.USER_ID).get();
            userChannelIdMap.remove(userId, channelId);
        }
    }

    /**
     * 移除用户当前连接的路由和通道记录。
     *
     * @param userId
     */
    public void removeUser(Long userId) {
        Long channelId = userChannelIdMap.remove(userId);
        if (channelId != null) {
            channelMap.remove(channelId);
        }
    }

    //TODO 部分功能待实现
}
