package com.june.im.netty.handler;

import com.june.im.common.constant.ChannelAttrKey;
import com.june.im.model.message.MessageType;
import com.june.im.model.message.SendMessage;
import com.june.im.netty.factory.ProcessorFactory;
import com.june.im.netty.manager.ConnectManager;
import com.june.im.netty.processor.AbstractMessageProcessor;
import com.june.im.netty.route.NettyNode;
import com.june.im.netty.route.UserRoute;
import com.june.im.netty.route.UserRouteService;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.timeout.IdleState;
import io.netty.handler.timeout.IdleStateEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RequiredArgsConstructor
@Slf4j
public class NettyChannelHandler extends SimpleChannelInboundHandler<SendMessage> {
    private final ProcessorFactory processorFactory;
    private final ConnectManager connectManager;
    private final UserRouteService userRouteService;
    private final NettyNode nettyNode;

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, SendMessage message) {
        MessageType type = MessageType.fromCode(message.getType());
        boolean loggedIn = ctx.channel().attr(ChannelAttrKey.SESSION_ID).get() != null;
        if ((!loggedIn && type != MessageType.LOGIN) || (loggedIn && type != MessageType.HEARTBEAT)) {
            ctx.close();
            return;
        }
        AbstractMessageProcessor processor = processorFactory.createProcessor(message.getType());
        processor.process(ctx, processor.transform(message.getData()));
    }

    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object evt) throws Exception {
        if (evt instanceof IdleStateEvent event && event.state() == IdleState.READER_IDLE) {
            log.info("连接读空闲超时, userId = {}", ctx.channel().attr(ChannelAttrKey.USER_ID).get());
            ctx.close();
        } else {
            super.userEventTriggered(ctx, evt);
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.warn("WebSocket处理异常，关闭连接, channelId = {}, exceptionType = {}",
                ctx.channel().id().asLongText(), cause.getClass().getSimpleName());
        ctx.close();
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        String sessionId = ctx.channel().attr(ChannelAttrKey.SESSION_ID).get();
        if (sessionId != null) {
            Long userId = ctx.channel().attr(ChannelAttrKey.USER_ID).get();
            connectManager.removeChannel(sessionId);
            UserRoute route = UserRoute.builder()
                    .nodeId(nettyNode.getNodeId())
                    .sessionId(sessionId)
                    .build();
            try {
                userRouteService.remove(userId, route);
            } catch (RuntimeException exception) {
                log.warn("断线路由清理失败，等待TTL过期, userId = {}, sessionId = {}, exceptionType = {}",
                        userId, sessionId, exception.getClass().getSimpleName());
            }
        }
        super.channelInactive(ctx);
    }
}
