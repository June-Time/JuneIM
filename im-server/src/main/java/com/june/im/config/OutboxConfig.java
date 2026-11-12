package com.june.im.config;

import com.june.im.config.properties.OutboxProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableConfigurationProperties(OutboxProperties.class)
public class OutboxConfig {
    @Bean
    public ThreadPoolTaskExecutor outboxExecutor(OutboxProperties outboxProperties) {
        ThreadPoolTaskExecutor outboxExecutor = new ThreadPoolTaskExecutor();
        outboxExecutor.setCorePoolSize(outboxProperties.getWorkerThreads());
        outboxExecutor.setMaxPoolSize(outboxProperties.getWorkerThreads());
        outboxExecutor.setQueueCapacity(outboxProperties.getQueueCapacity());
        outboxExecutor.setThreadNamePrefix("im-outbox-");
        outboxExecutor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        outboxExecutor.setAwaitTerminationSeconds(10);
        return outboxExecutor;
    }
}
