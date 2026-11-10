package com.june.im.netty.handler;

import com.june.im.common.constant.ChannelAttrKey;
import com.june.im.common.constant.RedisKey;
import com.june.im.model.message.SendMessage;
import com.june.im.netty.factory.ProcessorFactory;
import com.june.im.netty.manager.ConnectManager;
import com.june.im.netty.processor.AbstractMessageProcessor;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.timeout.IdleState;
import io.netty.handler.timeout.IdleStateEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;

@RequiredArgsConstructor
@Slf4j
public class NettyChannelHandler extends SimpleChannelInboundHandler<SendMessage> {

    private final ProcessorFactory processorFactory;

    private final ConnectManager connectManager;

    private final RedisTemplate redisTemplate;

    /**
     * 读取消息并根据消息类型处理消息
     *
     * @param ctx
     * @param sendMessage
     */
    @Override
    protected void channelRead0(ChannelHandlerContext ctx, SendMessage sendMessage) {
        // 根据消息类型调用对应的processor
        AbstractMessageProcessor processor = processorFactory.createProcessor(sendMessage.getType());
        processor.process(ctx, processor.transform(sendMessage.getData()));
    }

    /**
     * 检测心跳，如果规定时间内没有收到消息，则断开连接
     *
     * @param ctx
     * @param evt
     * @throws Exception
     */
    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object evt) throws Exception {
        if(evt instanceof IdleStateEvent){
            IdleState idleState = ((IdleStateEvent) evt).state();
            if(idleState == IdleState.READER_IDLE){
                //规定时间内没有收到消息，主动断开连接
                String channelId = ctx.channel().id().asLongText();
                Long userId = ctx.channel().attr(ChannelAttrKey.USER_ID).get();

                ctx.channel().close();

                log.info("心跳超时，关闭通道, channelId = {}, userId = {}", channelId, userId);
            }
        }else{
            super.userEventTriggered(ctx, evt);
        }
    }

    //TODO 部分功能待实现


    /**
     * 打印报错日志
     *
     * @param ctx
     * @param cause
     * @throws Exception
     */
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        log.error("WebSocket处理异常, channelId = {}, exceptionType = {}",
                ctx.channel().id().asLongText(), cause.getClass().getName());
    }

    /**
     * 关闭连接时，删除用户与通道的绑定和用户心跳信息
     *
     * @param ctx
     * @throws Exception
     */
    @Override
    public void handlerRemoved(ChannelHandlerContext ctx) throws Exception {
        String channelId = ctx.channel().id().asLongText();
        Long userId = ctx.channel().attr(ChannelAttrKey.USER_ID).get();

        // 删除用户与通道的绑定
        Long generatedChannelId = ctx.channel().attr(ChannelAttrKey.CHANNEL_ID).get();
        if (generatedChannelId != null) {
            connectManager.removeChannel(generatedChannelId);
        }

        // TODO redis销毁顺序问题
        try {
            // 删除用户心跳信息
            redisTemplate.delete(RedisKey.HEARTBEAT_KEY + userId);

            log.info("删除删除用户心跳信息成功, channelId = {}, userId = {}", channelId, userId);
        } catch (Exception e) {
            log.error("删除用户心跳信息失败, channelId = {}, userId = {}", channelId, userId);
        }
    }
}
