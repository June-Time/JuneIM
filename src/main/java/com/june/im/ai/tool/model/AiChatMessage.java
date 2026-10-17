package com.june.im.ai.tool.model;

/**
 * 提供给 AI 的文本聊天记录，消息 ID 用于定位搜索和摘要的来源。
 */
public record AiChatMessage(
        Long messageId,
        Long senderId,
        String sendTime,
        String content
) {
}
