package com.june.im.netty.server;

import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class NettyServerGroup implements CommandLineRunner {

    private final List<NettyServer> nettyServers;

    @Override
    public void run(String... args) throws Exception {
        // 启动不同类型的NettyServer
        for (NettyServer nettyServer : nettyServers) {
            nettyServer.start();
        }
    }

    @PreDestroy
    public void destroy() {
        // 销毁不同类型的NettyServer
        for (NettyServer nettyServer : nettyServers) {
            nettyServer.stop();
        }
    }
}
