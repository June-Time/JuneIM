package com.june.im.config;

import com.june.im.config.properties.NettyProperties;
import com.june.im.netty.route.NettyNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.support.ListenerExecutionFailedException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.amqp.autoconfigure.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(NettyProperties.class)
@Slf4j
public class NettyRoutingConfig {
    @Bean
    public Queue nettyNodeQueue(NettyNode nettyNode) {
        return new Queue(nettyNode.queueName(), false, true, true);
    }

    @Bean
    public Binding nettyNodeBinding(@Qualifier("nettyNodeQueue") Queue queue,
                                   DirectExchange directExchange, NettyNode nettyNode) {
        return BindingBuilder.bind(queue).to(directExchange).with(nettyNode.getNodeId());
    }

    @Bean
    public ThreadPoolTaskExecutor nettyControlExecutor(NettyProperties nettyProperties) {
        ThreadPoolTaskExecutor nettyControlExecutor = new ThreadPoolTaskExecutor();
        nettyControlExecutor.setCorePoolSize(nettyProperties.getRouting().getControlThreads());
        nettyControlExecutor.setMaxPoolSize(nettyProperties.getRouting().getControlThreads());
        nettyControlExecutor.setQueueCapacity(nettyProperties.getRouting().getControlQueueCapacity());
        nettyControlExecutor.setThreadNamePrefix("netty-control-");
        nettyControlExecutor.setPhase(0);
        return nettyControlExecutor;
    }

    @Bean
    public SimpleRabbitListenerContainerFactory routingRabbitListenerContainerFactory(
            SimpleRabbitListenerContainerFactoryConfigurer configurer, ConnectionFactory connectionFactory,
            NettyProperties nettyProperties) {
        return createListenerContainerFactory(configurer, connectionFactory, nettyProperties);
    }

    @Bean
    public SimpleRabbitListenerContainerFactory nodeRabbitListenerContainerFactory(
            SimpleRabbitListenerContainerFactoryConfigurer configurer, ConnectionFactory connectionFactory,
            NettyProperties nettyProperties) {
        SimpleRabbitListenerContainerFactory listenerContainerFactory =
                createListenerContainerFactory(configurer, connectionFactory, nettyProperties);
        listenerContainerFactory.setConcurrentConsumers(1);
        listenerContainerFactory.setMaxConcurrentConsumers(1);
        listenerContainerFactory.setPrefetchCount(50);
        return listenerContainerFactory;
    }

    private SimpleRabbitListenerContainerFactory createListenerContainerFactory(
            SimpleRabbitListenerContainerFactoryConfigurer configurer, ConnectionFactory connectionFactory,
            NettyProperties nettyProperties) {
        SimpleRabbitListenerContainerFactory listenerContainerFactory = new SimpleRabbitListenerContainerFactory();
        configurer.configure(listenerContainerFactory, connectionFactory);
        listenerContainerFactory.setAutoStartup(false);
        // 由 NettyServerGroup 在 phase=100 统一启动和关闭；注册表在它之后停止。
        listenerContainerFactory.setPhase(0);
        listenerContainerFactory.setDefaultRequeueRejected(false);
        listenerContainerFactory.setForceStop(true);
        int attempts = nettyProperties.getRouting().getMaxAttempts();
        listenerContainerFactory.setAdviceChain(RetryInterceptorBuilder.stateless()
                .maxRetries(attempts - 1)
                .backOffOptions(1000, 2, 2000)
                .recoverer((message, cause) -> {
                    log.warn("节点路由消费重试耗尽，等待游标同步, messageId = {}, attempts = {}, exceptionType = {}",
                            message.getMessageProperties().getMessageId(), attempts,
                            NestedExceptionUtils.getMostSpecificCause(cause).getClass().getSimpleName());
                    // 默认恢复器会输出 AMQP 正文，这里只抛出不带正文和原始异常的拒绝信号。
                    throw new AmqpRejectAndDontRequeueException("节点路由消费重试次数已耗尽");
                })
                .build());
        listenerContainerFactory.setErrorHandler(error -> {
            if (error instanceof AmqpRejectAndDontRequeueException) {
                return;
            }
            String messageId = null;
            if (error instanceof ListenerExecutionFailedException failure && failure.getFailedMessage() != null) {
                messageId = failure.getFailedMessage().getMessageProperties().getMessageId();
            }
            log.warn("节点路由消费失败，不重新入队, messageId = {}, exceptionType = {}",
                    messageId, error.getClass().getSimpleName());
            // 容器随后仍会抛出原异常；defaultRequeueRejected=false 保证拒绝而非无限重入队。
        });
        return listenerContainerFactory;
    }
}
