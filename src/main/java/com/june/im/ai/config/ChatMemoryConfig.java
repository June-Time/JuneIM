package com.june.im.ai.config;

import com.june.im.ai.config.properties.AiMemoryProperties;
import com.june.im.ai.memory.MultiSessionChatMemory;
import com.june.im.ai.memory.SummaryBufferChatMemory;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.deepseek.DeepSeekChatModel;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 共享 Advisor 按会话标识访问相互独立的摘要缓冲记忆。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "ai", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(AiMemoryProperties.class)
public class ChatMemoryConfig {

    @Bean
    public MultiSessionChatMemory chatMemory(DeepSeekChatModel chatModel, AiMemoryProperties properties) {
        return new MultiSessionChatMemory(() -> new SummaryBufferChatMemory(chatModel,
                properties.getMaxTokenLimit(), properties.getSummaryMaxTokens()));
    }

    @Bean
    public MessageChatMemoryAdvisor messageChatMemoryAdvisor(ChatMemory chatMemory) {
        return MessageChatMemoryAdvisor.builder(chatMemory).order(0).build();
    }
}
