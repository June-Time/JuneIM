package com.june.im.netty.route;

import cn.hutool.core.lang.TypeReference;
import cn.hutool.json.JSONUtil;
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
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;

@Service
@Slf4j
public class NodeMessageRouter {
    private final UserRouteService userRouteService;
    private final NettyNode nettyNode;
    private final ConnectManager connectManager;
    private final NodeMessagePublisher nodeMessagePublisher;
    private final NettyProperties nettyProperties;
    private final Executor nettyControlExecutor;

    public NodeMessageRouter(UserRouteService userRouteService, NettyNode nettyNode, ConnectManager connectManager,
                             NodeMessagePublisher nodeMessagePublisher, NettyProperties nettyProperties,
                             @Qualifier("nettyControlExecutor") Executor nettyControlExecutor) {
        this.userRouteService = userRouteService;
        this.nettyNode = nettyNode;
        this.connectManager = connectManager;
        this.nodeMessagePublisher = nodeMessagePublisher;
        this.nettyProperties = nettyProperties;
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
        List<Long> userIds = new ArrayList<>();
        for (NodeRouteMessage.Target target : envelope.getTargets()) {
            userIds.add(target.getUserId());
        }
        Map<Long, UserRoute> currentRoutes = userRouteService.findAll(userIds);
        Map<Long, UserRoute> movedRoutes = new LinkedHashMap<>();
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
            write(channel, message, messageId, target.getUserId());
        }
        if (!movedRoutes.isEmpty()) {
            if (envelope.getRerouteCount() < nettyProperties.getRouting().getMaxReroutes()) {
                forward(envelope.getMessage(), movedRoutes, envelope.getRerouteCount() + 1, messageId);
            } else {
                log.warn("节点重路由次数耗尽，等待游标同步, messageId = {}, receiverCount = {}",
                        messageId, movedRoutes.size());
            }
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

    private void write(Channel channel, SendMessage<?> message, String messageId, Long userId) {
        try {
            channel.writeAndFlush(message).addListener(future -> {
                // Future 只表示本地写出，不表示客户端送达或已读。
                if (future.isSuccess()) {
                    log.debug("节点消息本地写出完成, messageId = {}, userId = {}", messageId, userId);
                } else {
                    log.warn("节点消息本地写出失败，等待游标同步, messageId = {}, userId = {}", messageId, userId);
                }
            });
        } catch (RuntimeException exception) {
            log.warn("节点消息本地写出异常，等待游标同步, messageId = {}, userId = {}, exceptionType = {}",
                    messageId, userId, exception.getClass().getSimpleName());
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
