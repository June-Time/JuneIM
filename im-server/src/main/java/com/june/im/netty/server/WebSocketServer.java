package com.june.im.netty.server;

import com.june.im.config.properties.NettyProperties;
import com.june.im.factory.ThreadPoolFactory;
import com.june.im.netty.decoderAndEncoder.MessageDecoder;
import com.june.im.netty.decoderAndEncoder.MessageEncoder;
import com.june.im.netty.factory.ProcessorFactory;
import com.june.im.netty.handler.NettyChannelHandler;
import com.june.im.netty.manager.ConnectManager;
import com.june.im.model.NettyNode;
import com.june.im.netty.route.UserRouteService;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.handler.stream.ChunkedWriteHandler;
import io.netty.handler.timeout.IdleStateHandler;
import io.netty.util.concurrent.DefaultEventExecutorGroup;
import io.netty.util.concurrent.DefaultThreadFactory;
import io.netty.util.concurrent.EventExecutorGroup;
import io.netty.util.concurrent.RejectedExecutionHandlers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
@Slf4j
@RequiredArgsConstructor
public class WebSocketServer implements NettyServer {
    private final ProcessorFactory processorFactory;
    private final ConnectManager connectManager;
    private final UserRouteService userRouteService;
    private final NettyNode nettyNode;
    private final NettyProperties nettyProperties;

    private Channel serverChannel;
    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private EventExecutorGroup businessGroup;

    @Override
    public void start() {
        bossGroup = new NioEventLoopGroup(1);
        workerGroup = new NioEventLoopGroup();
        businessGroup = new DefaultEventExecutorGroup(
                16, new DefaultThreadFactory("netty-business", false), 1000, RejectedExecutionHandlers.reject());
        try {
            ServerBootstrap serverBootstrap = new ServerBootstrap();
            serverBootstrap.group(bossGroup, workerGroup)
                    .channel(NioServerSocketChannel.class)
                    .childHandler(new ChannelInitializer<>() {
                        @Override
                        protected void initChannel(Channel channel) {
                            channel.pipeline()
                                    .addLast(new IdleStateHandler(
                                            nettyProperties.getReaderIdleSeconds(), 0, 0, TimeUnit.SECONDS))
                                    .addLast(new HttpServerCodec())
                                    .addLast(new HttpObjectAggregator(65536))
                                    .addLast(new ChunkedWriteHandler())
                                    .addLast(new WebSocketServerProtocolHandler(nettyProperties.getPath()))
                                    .addLast(new MessageEncoder())
                                    .addLast(new MessageDecoder())
                                    .addLast(businessGroup, new NettyChannelHandler(
                                            processorFactory, connectManager, userRouteService, nettyNode));
                        }
                    });
            ChannelFuture binding = serverBootstrap.bind(nettyProperties.getPort());
            binding.await();
            if (!binding.isSuccess()) {
                throw new IllegalStateException("WebSocket端口绑定失败", binding.cause());
            }
            serverChannel = binding.channel();
            log.info("WebSocket启动成功, port = {}, nodeId = {}", nettyProperties.getPort(), nettyNode.getNodeId());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            stop();
            throw new IllegalStateException("WebSocket启动被中断");
        } catch (RuntimeException exception) {
            stop();
            throw exception;
        }
    }

    @Override
    public void stopAccepting() {
        if (serverChannel != null) {
            serverChannel.close().syncUninterruptibly();
        }
    }

    @Override
    public void stop() {
        stopAccepting();
        if (workerGroup != null) {
            workerGroup.shutdownGracefully(0, 5, TimeUnit.SECONDS).syncUninterruptibly();
        }
        if (businessGroup != null) {
            businessGroup.shutdownGracefully(0, 5, TimeUnit.SECONDS).syncUninterruptibly();
        }
        if (bossGroup != null) {
            bossGroup.shutdownGracefully(0, 5, TimeUnit.SECONDS).syncUninterruptibly();
        }
        log.info("WebSocket已停止, nodeId = {}", nettyNode.getNodeId());
    }
}
