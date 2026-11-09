package com.june.im.config;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.boot.data.redis.autoconfigure.DataRedisProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration(proxyBeanMethods = false)
public class MessageConfig {

    @Bean(destroyMethod = "shutdown")
    public RedissonClient redissonClient(DataRedisProperties properties) {
        Config config = new Config();
        String scheme = properties.getSsl().isEnabled() ? "rediss://" : "redis://";
        config.useSingleServer()
                .setAddress(scheme + properties.getHost() + ":" + properties.getPort())
                .setDatabase(properties.getDatabase())
                .setUsername(properties.getUsername())
                .setPassword(properties.getPassword());
        return Redisson.create(config);
    }

    @Bean
    public TransactionTemplate messageTransactionTemplate(PlatformTransactionManager transactionManager) {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        // send 的事务必须在释放会话锁之前完成，即使调用方已经存在事务。
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template;
    }
}
