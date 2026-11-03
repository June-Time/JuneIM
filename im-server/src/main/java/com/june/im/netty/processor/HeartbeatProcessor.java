package com.june.im.netty.processor;

import cn.hutool.json.JSONUtil;
import com.june.im.common.constant.ChannelAttrKey;
import com.june.im.common.constant.RedisConstant;
import com.june.im.common.constant.RedisKey;
import com.june.im.model.message.HeartbeatMessage;
import com.june.im.model.message.MessageType;
import com.june.im.model.message.SendMessage;
import io.netty.channel.ChannelHandlerContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
@Slf4j
@RequiredArgsConstructor
public class HeartbeatProcessor extends AbstractMessageProcessor<HeartbeatMessage> {

    private final RedisTemplate redisTemplate;

    /**
     * 处理心跳消息
     * @param ctx
     * @param data
     */
    @Override
    public void process(ChannelHandlerContext ctx, HeartbeatMessage data) {
        String channelId = ctx.channel().id().asLongText();
        Long userId = ctx.channel().attr(ChannelAttrKey.USER_ID).get();

        // 客户端每30秒发送一次心跳包
        SendMessage<Object> nettyMessage = SendMessage.builder()
                .type(MessageType.HEARTBEAT.code())
                .build();
        ctx.channel().writeAndFlush(nettyMessage);

        //增加心跳次数
        Long heartbeatTime = ctx.channel().attr(ChannelAttrKey.HEARTBEAT_TIME).get();
        ctx.channel().attr(ChannelAttrKey.HEARTBEAT_TIME).set(++heartbeatTime);

        log.info("心跳消息接收成功, channelId = {}, userId = {}, heartbeatTime = {}", channelId, userId, heartbeatTime);

        // 每10次更新用户的心跳时间
        if(heartbeatTime % 10 == 0){
            redisTemplate.expire(RedisKey.HEARTBEAT_KEY + userId,
                    RedisConstant.HEARTBEAT_TIMEOUT,
                    TimeUnit.SECONDS);

            log.info("心跳时间更新成功, channelId = {}, userId = {}", channelId, userId);
        }
    }

    @Override
    public HeartbeatMessage transform(Object data) {
        return JSONUtil.toBean(JSONUtil.toJsonStr(data), HeartbeatMessage.class);
    }
}
