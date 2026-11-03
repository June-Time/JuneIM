package com.june.im.netty.server;

import com.june.im.netty.decoderAndEncoder.MessageDecoder;
import com.june.im.netty.decoderAndEncoder.MessageEncoder;
import com.june.im.netty.factory.ProcessorFactory;
import com.june.im.netty.handler.NettyChannelHandler;
import com.june.im.netty.manager.ConnectManager;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.handler.stream.ChunkedWriteHandler;
import io.netty.handler.timeout.IdleStateHandler;
import io.netty.util.concurrent.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
@Slf4j
@RequiredArgsConstructor
public class WebSocketServer implements NettyServer{

    //TODO port 暂时规定为8090
    private int port = 8090;

    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private EventExecutorGroup businessGroup;

    private final ProcessorFactory processorFactory;

    private final ConnectManager connectManager;

    private final RedisTemplate redisTemplate;

    @Override
    public void start(){
        ServerBootstrap serverBootstrap = new ServerBootstrap();
        bossGroup = new NioEventLoopGroup();
        workerGroup = new NioEventLoopGroup();
        // 参数(业务线程数量, 线程工厂, 每个业务线程允许排队的最大任务数, 拒绝策略)
        businessGroup = new DefaultEventExecutorGroup(16,
                new DefaultThreadFactory("", false),
                1000,
                RejectedExecutionHandlers.reject());

        // 绑定线程组
        serverBootstrap.group(bossGroup, workerGroup)
                // 设置NIO类型通道
                .channel(NioServerSocketChannel.class)
                .childHandler(new ChannelInitializer<>() {
                    @Override
                    protected void initChannel(Channel channel) throws Exception {
                        channel.pipeline()
                                // 设置职责链的处理器
                                // 心跳超时时间，测试时为600秒，上线时为120秒
                                .addLast(new IdleStateHandler(600, 0, 0, TimeUnit.SECONDS))
                                .addLast(new HttpServerCodec())
                                .addLast(new HttpObjectAggregator(65536))
                                .addLast(new ChunkedWriteHandler())
                                .addLast(new WebSocketServerProtocolHandler("/im"))
                                .addLast(new MessageEncoder())
                                .addLast(new MessageDecoder())
                                .addLast(businessGroup,
                                        new NettyChannelHandler(processorFactory, connectManager, redisTemplate)
                                );
                    }
                });

        try {
            // 绑定端口，启动线程
            serverBootstrap.bind(port).sync().channel();
            log.info("WebSocketServer启动成功");
        } catch (InterruptedException e) {
            log.error("WebSocketServer启动失败,{}", e.getMessage());
        }
    }

    @Override
    public void stop(){

        if (bossGroup != null){
            bossGroup.shutdownGracefully();
        }

        if (workerGroup != null){
            workerGroup.shutdownGracefully();
        }

        if (businessGroup != null){
            businessGroup.shutdownGracefully();
        }

        log.info("WebSocketServer已停止");
    }
}
