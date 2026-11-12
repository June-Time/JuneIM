package com.june.im.netty.processor;

import cn.hutool.json.JSONUtil;
import com.june.im.common.exception.BizException;
import com.june.im.common.exception.constant.ErrorConstant;
import com.june.im.common.util.JwtUtil;
import com.june.im.model.message.LoginMessage;
import com.june.im.model.message.MessageType;
import com.june.im.model.message.SendMessage;
import com.june.im.netty.manager.ConnectManager;
import com.june.im.netty.route.NettyNode;
import com.june.im.netty.route.NodeMessageRouter;
import com.june.im.netty.route.UserRoute;
import com.june.im.netty.route.UserRouteService;
import io.netty.channel.ChannelHandlerContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@Slf4j
@RequiredArgsConstructor
public class LoginMessageProcessor extends AbstractMessageProcessor<LoginMessage> {
    private final JwtUtil jwtUtil;
    private final UserRouteService userRouteService;
    private final ConnectManager connectManager;
    private final NettyNode nettyNode;
    private final NodeMessageRouter nodeMessageRouter;

    @Override
    public void process(ChannelHandlerContext ctx, LoginMessage data) {
        if (!nettyNode.isAcceptingConnections()) {
            ctx.close();
            return;
        }
        String token = data.getToken();
        if (jwtUtil.isTokenExpired(token)) {
            ctx.close();
            throw new BizException(ErrorConstant.TOKEN_EXPIRED);
        }
        Long userId = jwtUtil.getUserId(token);
        String sessionId = UUID.randomUUID().toString();
        UserRoute route = UserRoute.builder()
                .nodeId(nettyNode.getNodeId())
                .sessionId(sessionId)
                .build();
        // 本地连接先就绪，再让 Redis 对其他节点暴露此路由。
        connectManager.bind(userId, sessionId, ctx.channel());
        UserRoute previous;
        try {
            previous = userRouteService.register(userId, route);
        } catch (RuntimeException exception) {
            log.warn("连接路由注册失败, userId = {}, exceptionType = {}", userId, exception.getClass().getSimpleName());
            ctx.close();
            return;
        }
        if (!nettyNode.isAcceptingConnections() || !ctx.channel().isActive()) {
            ctx.close();
            return;
        }
        ctx.writeAndFlush(SendMessage.builder().type(MessageType.LOGIN.code()).build());
        if (previous != null) {
            nodeMessageRouter.closeConnection(userId, previous);
        }
        log.info("WebSocket登录完成, userId = {}, nodeId = {}, sessionId = {}",
                userId, nettyNode.getNodeId(), sessionId);
    }

    @Override
    public LoginMessage transform(Object data) {
        return JSONUtil.toBean(JSONUtil.toJsonStr(data), LoginMessage.class);
    }
}
