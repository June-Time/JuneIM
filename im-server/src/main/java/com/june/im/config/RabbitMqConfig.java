package com.june.im.config;

import com.june.im.common.constant.RabbitMqConstant;
import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMqConfig {


    @Bean
    public DirectExchange directExchange(){
        return new DirectExchange(RabbitMqConstant.EXCHANGE_DIRECT_NAME, true, false);
    }

    @Bean
    public TopicExchange topicExchange(){
        return new TopicExchange(RabbitMqConstant.EXCHANGE_TOPIC_NAME, true, false);
    }

    @Bean
    public Queue privateMessageQueue(){
       return new Queue(RabbitMqConstant.PRIVATE_MESSAGE_QUEUE, true);
   }

    @Bean
    public Binding privateMessageBinding(){
        return BindingBuilder.bind(privateMessageQueue()).to(topicExchange()).with(RabbitMqConstant.PRIVATE_MESSAGE_ROUTING_KEY);
    }

    @Bean
    public Queue groupMessageQueue(){
        return new Queue(RabbitMqConstant.GROUP_MESSAGE_QUEUE, true);
    }

    @Bean
    public Binding groupMessageBinding(){
        return BindingBuilder.bind(groupMessageQueue()).to(topicExchange()).with(RabbitMqConstant.GROUP_MESSAGE_ROUTING_KEY);
    }

    @Bean
    public Queue privateMessageResultQueue(){
        return new Queue(RabbitMqConstant.PRIVATE_MESSAGE_RESULT_QUEUE, true);
    }

    @Bean
    public Binding privateMessageResultBinding(){
        return BindingBuilder.bind(privateMessageResultQueue()).to(topicExchange()).with(RabbitMqConstant.PRIVATE_MESSAGE_RESULT_ROUTING_KEY);
    }

    @Bean
    public Queue groupMessageResultQueue(){
        return new Queue(RabbitMqConstant.GROUP_MESSAGE_RESULT_QUEUE, true);
    }

    @Bean
    public Binding groupMessageResultBinding(){
        return BindingBuilder.bind(groupMessageResultQueue()).to(topicExchange()).with(RabbitMqConstant.GROUP_MESSAGE_RESULT_ROUTING_KEY);
    }

    @Bean
    public MessageConverter messageConverter() {
        return new JacksonJsonMessageConverter();
    }
}
