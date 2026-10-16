package com.june.im.ai.service.impl;

import com.june.im.ai.service.AgentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * DeepSeek 与只读时间、用户、群组、聊天和文件工具调用，工具由模型内置执行流程处理。
 * 聊天摘要由当前模型根据工具返回的记录生成，工具内部不额外调用模型。
 * 文件工具只提供当前用户最近一小时的上传资料，不读取文件正文。
 * 可选知识库工具负责 DOCX 入库和用户范围检索；DeepSeek 根据实际返回片段生成带来源的回答。
 * 共享 MessageChatMemoryAdvisor 按请求传入的标识使用独立的进程内会话记忆。
 */
@Service
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "ai", name = "enabled", havingValue = "true")
public class DeepSeekAgentService implements AgentService {

    private final ChatClient chatClient;

    @Override
    public ChatResponse chat(Prompt prompt, String conversationId) {
        ChatResponse response = chatClient.prompt(prompt)
                .advisors(advisors -> advisors.param(ChatMemory.CONVERSATION_ID, conversationId))
                .call().chatResponse();
        log.info("DeepSeek 模型调用成功，conversationId = {}", conversationId);
        return response;
    }
}
