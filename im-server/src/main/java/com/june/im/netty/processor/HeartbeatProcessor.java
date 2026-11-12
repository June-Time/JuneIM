package com.june.im.netty.processor;

import cn.hutool.json.JSONUtil;
import com.june.im.common.constant.ChannelAttrKey;
import com.june.im.model.message.HeartbeatMessage;
import com.june.im.model.message.MessageType;
import com.june.im.model.message.SendMessage;
import com.june.im.netty.route.NettyNode;
import com.june.im.netty.route.UserRoute;
import com.june.im.netty.route.UserRouteService;
import io.netty.channel.ChannelHandlerContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class HeartbeatProcessor extends AbstractMessageProcessor<HeartbeatMessage> {
    private final UserRouteService userRouteService;
    private final NettyNode nettyNode;

    @Override
    public void process(ChannelHandlerContext ctx, HeartbeatMessage data) {
        Long userId = ctx.channel().attr(ChannelAttrKey.USER_ID).get();
        UserRoute route = UserRoute.builder()
                .nodeId(nettyNode.getNodeId())
                .sessionId(ctx.channel().attr(ChannelAttrKey.SESSION_ID).get())
                .build();
        try {
            // 路由缺失时不能重新注册，防止旧连接抢回已登出或被替换的路由。
            if (!userRouteService.refresh(userId, route)) {
                ctx.close();
                return;
            }
        } catch (RuntimeException exception) {
            log.warn("连接路由续期失败，关闭连接, userId = {}, exceptionType = {}",
                    userId, exception.getClass().getSimpleName());
            ctx.close();
            return;
        }
        ctx.writeAndFlush(SendMessage.builder().type(MessageType.HEARTBEAT.code()).build());
    }

    @Override
    public HeartbeatMessage transform(Object data) {
        return JSONUtil.toBean(JSONUtil.toJsonStr(data), HeartbeatMessage.class);
    }
}
