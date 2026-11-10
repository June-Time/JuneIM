package com.june.im.config;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.boot.data.redis.autoconfigure.DataRedisProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.annotation.EnableTransactionManagement;

@Configuration(proxyBeanMethods = false)
// RedisLockAspect 的 order=0，先加锁，再进入事务拦截器，事务结束后才解锁。
@EnableTransactionManagement(order = 1)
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

}
