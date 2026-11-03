package com.june.im.ai.memory;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.Message;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 按服务端生成的用户、会话标识分配独立记忆，不提供公共默认会话。
 */
@Slf4j
@RequiredArgsConstructor
public class MultiSessionChatMemory implements ChatMemory {

    private final ConcurrentHashMap<String, ChatMemory> memories = new ConcurrentHashMap<>();
    private final Supplier<ChatMemory> memoryFactory;

    @Override
    public void add(String conversationId, List<Message> messages) {
        memories.computeIfAbsent(conversationId, key -> memoryFactory.get()).add(conversationId, messages);
    }

    @Override
    public List<Message> get(String conversationId) {
        return memories.computeIfAbsent(conversationId, key -> memoryFactory.get()).get(conversationId);
    }

    @Override
    public void clear(String conversationId) {
        ChatMemory memory = memories.remove(conversationId);
        if (memory != null) {
            memory.clear(conversationId);
            log.info("AI会话记忆已清空，conversationId = {}", conversationId);
        }
    }

    /**
     * 新会话事务提交后迁移实例；子记忆只保存单个会话，不依赖原来的键。
     */
    public void move(String fromConversationId, String toConversationId) {
        ChatMemory memory = memories.remove(fromConversationId);
        if (memory != null) {
            memories.put(toConversationId, memory);
        }
    }
}
