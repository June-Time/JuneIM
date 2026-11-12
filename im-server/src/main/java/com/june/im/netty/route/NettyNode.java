package com.june.im.netty.route;

import com.june.im.common.constant.RabbitMqConstant;
import lombok.Getter;
import lombok.Setter;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** 每次进程启动使用新的身份，避免重启后接收上个进程的在途命令。 */
@Component
@Getter
public class NettyNode {
    private final String nodeId = UUID.randomUUID().toString();
    @Setter
    private volatile boolean acceptingConnections;

    public String queueName() {
        return RabbitMqConstant.NETTY_NODE_QUEUE_PREFIX + nodeId;
    }
}
