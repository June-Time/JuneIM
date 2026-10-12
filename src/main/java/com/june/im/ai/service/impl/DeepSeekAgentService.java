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
 * DeepSeek 基础调用实现，复用项目已有的业务异常和全局异常处理。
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
        } catch (RuntimeException exception) {
            log.error("DeepSeek 模型调用失败，userId = {}", UserContext.getUserId());
            throw new BizException("AI 模型调用失败，请稍后重试");
        }

        log.info("DeepSeek 模型调用成功，userId = {}", UserContext.getUserId());

        return response;
    }
}
