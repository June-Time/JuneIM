package com.june.im.contract;

public record AiChatMessage(Long messageId, Long senderId, String sendTime, String content) {
}
