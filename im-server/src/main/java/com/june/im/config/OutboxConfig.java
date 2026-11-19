package com.june.im.config;

import com.june.im.config.properties.OutboxProperties;
import com.june.im.factory.ThreadPoolFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableConfigurationProperties(OutboxProperties.class)
public class OutboxConfig {
    @Bean
    public ThreadPoolTaskExecutor outboxExecutor(OutboxProperties outboxProperties) {
        ThreadPoolTaskExecutor outboxExecutor = ThreadPoolFactory.createFixedExecutor(
                outboxProperties.getWorkerThreads(), outboxProperties.getQueueCapacity(), "im-outbox-");
        outboxExecutor.setAwaitTerminationSeconds(10);
        return outboxExecutor;
    }
}
