package com.june.im.netty.task;

import cn.hutool.json.JSONUtil;
import com.june.im.common.constant.RabbitMqConstant;
import com.june.im.netty.route.NodeMessageRouter;
import com.june.im.model.message.NodeRouteMessage;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Component
@RequiredArgsConstructor
public class PullNodeMessageTask {
    private final NodeMessageRouter nodeMessageRouter;

    @RabbitListener(id = RabbitMqConstant.NETTY_NODE_LISTENER, queues = "#{@nettyNodeQueue.name}",
            containerFactory = "nodeRabbitListenerContainerFactory", autoStartup = "false")
    public void pullMessage(Message message) {
        String payload = new String(message.getBody(), StandardCharsets.UTF_8);
        NodeRouteMessage envelope = JSONUtil.toBean(payload, NodeRouteMessage.class);
        nodeMessageRouter.consume(envelope, message.getMessageProperties().getMessageId());
    }
}
