package com.june.im.netty.route;

import cn.hutool.core.lang.TypeReference;
import cn.hutool.json.JSONUtil;
import com.june.im.annotation.RedisLock;
import com.june.im.common.constant.RedisKey;
import com.june.im.config.properties.NettyProperties;
import com.june.im.entity.GroupMessage;
import com.june.im.entity.PrivateMessage;
import com.june.im.model.NettyNode;
import com.june.im.model.UserRoute;
import com.june.im.model.message.MessageType;
import com.june.im.model.message.NodeRouteMessage;
import com.june.im.model.message.SendMessage;
import com.june.im.netty.manager.ConnectManager;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.aop.framework.AopContext;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j
public class NodeMessageRouter {
    private final UserRouteService userRouteService;
    private final NettyNode nettyNode;
    private final ConnectManager connectManager;
    private final NodeMessagePublisher nodeMessagePublisher;
    private final NettyProperties nettyProperties;
    private final StringRedisTemplate stringRedisTemplate;
    private final Executor nettyControlExecutor;

    public NodeMessageRouter(UserRouteService userRouteService, NettyNode nettyNode, ConnectManager connectManager,
                             NodeMessagePublisher nodeMessagePublisher, NettyProperties nettyProperties,
                             StringRedisTemplate stringRedisTemplate,
                             @Qualifier("nettyControlExecutor") Executor nettyControlExecutor) {
        this.userRouteService = userRouteService;
        this.nettyNode = nettyNode;
        this.connectManager = connectManager;
        this.nodeMessagePublisher = nodeMessagePublisher;
        this.nettyProperties = nettyProperties;
        this.stringRedisTemplate = stringRedisTemplate;
        this.nettyControlExecutor = nettyControlExecutor;
    }

    /** 按节点分组发布，首次转发和路由变化后的再次转发共用此逻辑。 */
    public void forward(SendMessage<Object> message, Map<Long, UserRoute> currentRoutes,
                        int rerouteCount, String messageId) {
        Map<String, List<NodeRouteMessage.Target>> nodeTargets = new LinkedHashMap<>();
        for (Map.Entry<Long, UserRoute> entry : currentRoutes.entrySet()) {
            UserRoute route = entry.getValue();
            List<NodeRouteMessage.Target> targets = nodeTargets.computeIfAbsent(route.nodeId(), k -> new ArrayList<>());

            NodeRouteMessage.Target target = NodeRouteMessage.Target.builder()
                    .userId(entry.getKey())
                    .sessionId(route.sessionId())
                    .build();
            targets.add(target);
        }

        for (Map.Entry<String, List<NodeRouteMessage.Target>> entry : nodeTargets.entrySet()) {
            NodeRouteMessage envelope = NodeRouteMessage.builder()
                    .command(NodeRouteMessage.Command.DELIVER)
                    .message(message)
                    .targets(entry.getValue())
                    .rerouteCount(rerouteCount)
                    .build();
            nodeMessagePublisher.publish(entry.getKey(), envelope, messageId);
        }
    }

    public void consume(NodeRouteMessage envelope, String messageId) {
        if (envelope.getCommand() == NodeRouteMessage.Command.CLOSE) {
            for (NodeRouteMessage.Target target : envelope.getTargets()) {
                connectManager.close(target.getUserId(), target.getSessionId());
            }
            return;
        }
        if (envelope.getCommand() != NodeRouteMessage.Command.DELIVER || envelope.getRerouteCount() < 0) {
            throw new IllegalArgumentException("节点命令或重路由次数不合法");
        }
        SendMessage<?> message = restoreMessage(envelope.getMessage());
        Long chatMessageId;
        Object data = message.getData();
        if (data instanceof PrivateMessage privateMessage) {
            chatMessageId = privateMessage.getId();
        } else if (data instanceof GroupMessage groupMessage) {
            chatMessageId = groupMessage.getId();
        } else {
            throw new IllegalArgumentException("不支持的聊天消息类型");
        }
        if (chatMessageId == null || chatMessageId <= 0) {
            throw new IllegalArgumentException("聊天消息ID不合法");
        }
        List<Long> userIds = new ArrayList<>();
        for (NodeRouteMessage.Target target : envelope.getTargets()) {
            userIds.add(target.getUserId());
        }
        Map<Long, UserRoute> currentRoutes = userRouteService.findAll(userIds);
        Map<Long, UserRoute> movedRoutes = new LinkedHashMap<>();
        boolean writeFailed = false;
        for (NodeRouteMessage.Target target : envelope.getTargets()) {
            UserRoute route = currentRoutes.get(target.getUserId());
            if (route == null) {
                continue;
            }
            if (!nettyNode.getNodeId().equals(route.nodeId()) || !target.getSessionId().equals(route.sessionId())) {
                movedRoutes.put(target.getUserId(), route);
                continue;
            }
            Channel channel = connectManager.getChannel(target.getUserId(), target.getSessionId());
            if (channel == null || !channel.isActive()) {
                log.debug("节点连接已离线，等待游标同步, messageId = {}, userId = {}", messageId, target.getUserId());
                continue;
            }
            try {
                // 通过当前代理调用，使同类方法上的 RedisLock 注解生效。
                NodeMessageRouter nodeMessageRouter = (NodeMessageRouter) AopContext.currentProxy();
                nodeMessageRouter.write(channel, message, chatMessageId, messageId,
                        target.getUserId(), target.getSessionId());
            } catch (RuntimeException exception) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new AmqpException("节点消息消费被中断");
                }
                // 一个接收者失败不阻止其他接收者；整批重试时，成功者由完成标记去重。
                writeFailed = true;
                log.warn("节点消息写出或去重失败，准备重试, outboxId = {}, chatMessageId = {}, userId = {}, sessionId = {}, exceptionType = {}",
                        messageId, chatMessageId, target.getUserId(), target.getSessionId(),
                        exception.getClass().getSimpleName());
            }
        }
        if (!movedRoutes.isEmpty()) {
            if (envelope.getRerouteCount() < nettyProperties.getRouting().getMaxReroutes()) {
                forward(envelope.getMessage(), movedRoutes, envelope.getRerouteCount() + 1, messageId);
            } else {
                log.warn("节点重路由次数耗尽，等待游标同步, messageId = {}, receiverCount = {}",
                        messageId, movedRoutes.size());
            }
        }
        if (writeFailed) {
            throw new AmqpException("部分接收者消息本地写出或去重失败");
        }
    }

    private SendMessage<?> restoreMessage(SendMessage<Object> message) {
        MessageType type = MessageType.fromCode(message.getType());
        if (type == MessageType.PRIVATE_MESSAGE) {
            return JSONUtil.toBean(JSONUtil.toJsonStr(message), new TypeReference<SendMessage<PrivateMessage>>() {}, false);
        }
        if (type == MessageType.GROUP_MESSAGE) {
            return JSONUtil.toBean(JSONUtil.toJsonStr(message), new TypeReference<SendMessage<GroupMessage>>() {}, false);
        }
        throw new IllegalArgumentException("不支持的节点消息类型");
    }

    /** 在 Rabbit 消费线程等待本地写出，成功后再记录完成；不表示客户端已接收或已读。 */
    @RedisLock(prefixKey = RedisKey.MESSAGE_WRITE_LOCK,
            key = "#message.type + ':' + #chatMessageId + ':' + #userId + ':' + #sessionId", waitTime = 0)
    public void write(Channel channel, SendMessage<?> message, Long chatMessageId, String outboxId,
                      Long userId, String sessionId) {
        String identity = message.getType() + ":" + chatMessageId + ":" + userId + ":" + sessionId;
        String doneKey = RedisKey.MESSAGE_WRITE_DONE + identity;
        try {
            if (Boolean.TRUE.equals(stringRedisTemplate.hasKey(doneKey))) {
                log.debug("跳过重复消息推送, chatMessageId = {}, userId = {}, sessionId = {}",
                        chatMessageId, userId, sessionId);
                return;
            }
            if (!channel.isActive()) {
                return;
            }

            ChannelFuture future = channel.writeAndFlush(message);
            if (!future.await(nettyProperties.getRouting().getWriteTimeoutMs(), TimeUnit.MILLISECONDS)) {
                // 等待超时不会取消底层写出，关闭结果未知的连接，后续通过同步恢复。
                throw new AmqpException("消息本地写出超时");
            }
            if (!future.isSuccess()) {
                throw new AmqpException("消息本地写出失败");
            }
            stringRedisTemplate.opsForValue().set(doneKey, "1",
                    Duration.ofSeconds(nettyProperties.getRouting().getDedupTtlSeconds()));
            log.debug("消息本地写出完成, outboxId = {}, chatMessageId = {}, userId = {}",
                    outboxId, chatMessageId, userId);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            // 消费线程中断不代表连接失效，保留连接并立即结束本次消费。
            throw new AmqpException("消息本地写出等待被中断");
        }
    }

    /** 命令只携带旧会话，延迟到达也不能关闭该用户之后的新会话。 */
    public void closeConnection(Long userId, UserRoute route) {
        if (nettyNode.getNodeId().equals(route.nodeId())) {
            connectManager.close(userId, route.sessionId());
            return;
        }
        NodeRouteMessage.Target target = NodeRouteMessage.Target.builder()
                .userId(userId)
                .sessionId(route.sessionId())
                .build();
        NodeRouteMessage envelope = NodeRouteMessage.builder()
                .command(NodeRouteMessage.Command.CLOSE)
                .targets(List.of(target))
                .build();
        try {
            nettyControlExecutor.execute(() -> {
                try {
                    nodeMessagePublisher.publish(route.nodeId(), envelope, "close:" + UUID.randomUUID());
                } catch (RuntimeException exception) {
                    log.warn("远程关闭连接失败，等待心跳校验, userId = {}, nodeId = {}, exceptionType = {}",
                            userId, route.nodeId(), exception.getClass().getSimpleName());
                }
            });
        } catch (RuntimeException exception) {
            log.warn("远程关闭任务提交失败，等待心跳校验, userId = {}, nodeId = {}, exceptionType = {}",
                    userId, route.nodeId(), exception.getClass().getSimpleName());
        }
    }
}
