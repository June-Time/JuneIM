package com.june.im.netty.manager;

import com.june.im.model.message.SendMessage;
import io.netty.channel.Channel;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class ConnectManager {

    private final Map<Long, Channel> userChannelMap = new ConcurrentHashMap<>();

    /**
     * 绑定用户id和channel
     *
     * @param userId
     * @param channel
     */
    public void bind(Long userId, Channel channel){
        userChannelMap.put(userId, channel);
    }

    /**
     * 根据用户id获取channel
     *
     * @param userId
     * @return
     */
    public Channel getChannel(Long userId){
        return userChannelMap.get(userId);
    }

    /**
     * 删除用户id和channel的绑定
     *
     * @param userId
     */
    public void remove(Long userId) {
        userChannelMap.remove(userId);
    }

    //TODO 部分功能待实现
}
