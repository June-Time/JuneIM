package com.june.im.ai.service.impl;

import com.june.im.ai.service.AgentService;
import com.june.im.common.context.UserContext;
import com.june.im.common.exception.BizException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * DeepSeek 与只读时间、用户、群组和聊天工具调用，工具由模型内置执行流程处理。
 * 聊天摘要由当前模型根据工具返回的记录生成，工具内部不额外调用模型。
 */
@Service
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "ai", name = "enabled", havingValue = "true")
public class DeepSeekAgentService implements AgentService {

    private final ChatClient chatClient;

    @Override
    public ChatResponse chat(Prompt prompt) {

        ChatResponse response;
        try {
            response = chatClient.prompt(prompt).call().chatResponse();
        } catch (BizException exception) {
            log.warn("AI模型或工具调用失败，userId = {}", UserContext.getUserId());
            throw exception;
        } catch (RuntimeException exception) {
            log.error("DeepSeek 模型调用失败，userId = {}", UserContext.getUserId());
            throw new BizException("AI 模型调用失败，请稍后重试");
        }

        log.info("DeepSeek 模型调用成功，userId = {}", UserContext.getUserId());

        return response;
    }
}
