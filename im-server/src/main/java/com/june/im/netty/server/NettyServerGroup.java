package com.june.im.netty.server;

import com.june.im.common.constant.ChannelAttrKey;
import com.june.im.common.constant.RabbitMqConstant;
import com.june.im.netty.manager.ConnectManager;
import com.june.im.netty.route.NettyNode;
import com.june.im.netty.route.UserRoute;
import com.june.im.netty.route.UserRouteService;
import io.netty.channel.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

/** 将队列、连接和监听器作为一个整体管理，防止先暴露不可消费的用户路由。 */
@Component
@RequiredArgsConstructor
@Slf4j
public class NettyServerGroup implements SmartLifecycle {
    private final List<NettyServer> nettyServers;
    private final RabbitListenerEndpointRegistry rabbitListenerEndpointRegistry;
    private final AmqpAdmin amqpAdmin;
    private final NettyNode nettyNode;
    private final ConnectManager connectManager;
    private final UserRouteService userRouteService;
    private volatile boolean running;

    @Override
    public void start() {
        try {
            // 创建连接时 RabbitAdmin 会先声明本节点 Queue/Binding 等 Bean。
            if (amqpAdmin.getQueueProperties(nettyNode.queueName()) == null) {
                throw new IllegalStateException("Netty节点队列尚未声明");
            }
            rabbitListenerEndpointRegistry.getListenerContainer(RabbitMqConstant.NETTY_NODE_LISTENER).start();
            awaitNodeConsumer();
            nettyNode.setAcceptingConnections(true);
            for (NettyServer nettyServer : nettyServers) {
                nettyServer.start();
            }
            rabbitListenerEndpointRegistry.getListenerContainer(RabbitMqConstant.PRIVATE_ROUTER_LISTENER).start();
            rabbitListenerEndpointRegistry.getListenerContainer(RabbitMqConstant.GROUP_ROUTER_LISTENER).start();
            running = true;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            stop();
            throw new IllegalStateException("Netty节点启动被中断");
        } catch (RuntimeException exception) {
            stop();
            throw exception;
        }
    }

    private void awaitNodeConsumer() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < deadline) {
            Properties queue = amqpAdmin.getQueueProperties(nettyNode.queueName());
            if (queue != null && ((Number) queue.get(RabbitAdmin.QUEUE_CONSUMER_COUNT)).intValue() > 0) {
                return;
            }
            Thread.sleep(100);
        }
        throw new IllegalStateException("Netty节点消费者启动超时");
    }

    @Override
    public void stop() {
        running = false;
        nettyNode.setAcceptingConnections(false);
        for (NettyServer nettyServer : nettyServers) {
            nettyServer.stopAccepting();
        }
        rabbitListenerEndpointRegistry.getListenerContainer(RabbitMqConstant.PRIVATE_ROUTER_LISTENER).stop();
        rabbitListenerEndpointRegistry.getListenerContainer(RabbitMqConstant.GROUP_ROUTER_LISTENER).stop();
        for (Map.Entry<String, Channel> entry : connectManager.getChannels().entrySet()) {
            String sessionId = entry.getKey();
            Channel channel = entry.getValue();
            Long userId = channel.attr(ChannelAttrKey.USER_ID).get();
            connectManager.removeChannel(sessionId);
            UserRoute route = UserRoute.builder()
                    .nodeId(nettyNode.getNodeId())
                    .sessionId(sessionId)
                    .build();
            try {
                userRouteService.remove(userId, route);
            } catch (RuntimeException exception) {
                log.warn("停机路由清理失败，等待TTL过期, userId = {}, exceptionType = {}",
                        userId, exception.getClass().getSimpleName());
            }
            channel.close().syncUninterruptibly();
        }
        rabbitListenerEndpointRegistry.getListenerContainer(RabbitMqConstant.NETTY_NODE_LISTENER).stop();
        for (NettyServer nettyServer : nettyServers) {
            nettyServer.stop();
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public int getPhase() {
        return 100;
    }
}
