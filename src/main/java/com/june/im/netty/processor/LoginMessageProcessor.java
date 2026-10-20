package com.june.im.netty.processor;

import cn.hutool.json.JSONUtil;
import com.june.im.common.constant.*;
import com.june.im.common.exception.BizException;
import com.june.im.common.exception.constant.ErrorConstant;
import com.june.im.common.util.JwtUtil;
import com.june.im.model.message.LoginMessage;
import com.june.im.model.message.MessageType;
import com.june.im.model.message.SendMessage;
import com.june.im.netty.manager.ConnectManager;
import io.netty.channel.ChannelHandlerContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
@Slf4j
@RequiredArgsConstructor
public class LoginMessageProcessor extends AbstractMessageProcessor<LoginMessage> {

    private final JwtUtil jwtUtil;

    private final RedisTemplate redisTemplate;

    private final ConnectManager connectManager;

    /**
     * 处理登录信息
     *
     * @param ctx
     * @param data
     */
    @Override
    public void process(ChannelHandlerContext ctx, LoginMessage data) {
        String token = data.getToken();

        Long userId = jwtUtil.getUserId(token);
        String channelId = ctx.channel().id().asLongText();

        if(jwtUtil.isTokenExpired(token)){
            ctx.channel().close();

            log.error("用户token已过期, channelId = {}, userId = {}", channelId, userId);

            throw new BizException(ErrorConstant.TOKEN_EXPIRED);
        }

        ctx.channel().attr(ChannelAttrKey.USER_ID).set(userId);
        // 初始化心跳次数
        ctx.channel().attr(ChannelAttrKey.HEARTBEAT_TIME).set(0L);

        // 保存用户心跳信息
        redisTemplate.opsForValue().set(RedisKey.HEARTBEAT_KEY + userId,
                channelId,
                RedisConstant.HEARTBEAT_TIMEOUT,
                TimeUnit.SECONDS);

        // 绑定用户和通道信息
        long generatedChannelId = connectManager.bind(userId, ctx.channel());

        SendMessage<Object> nettyMessage = SendMessage.builder()
                .type(MessageType.LOGIN.code())
                .build();
        ctx.channel().writeAndFlush(nettyMessage);

        log.info("用户登录信息接收成功, channelId = {}, userId = {}", generatedChannelId, userId);
    }

    @Override
    public LoginMessage transform(Object data) {
        return JSONUtil.toBean(JSONUtil.toJsonStr(data), LoginMessage.class);
    }


}
