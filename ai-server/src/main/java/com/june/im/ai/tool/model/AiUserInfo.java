package com.june.im.ai.tool.model;

/**
 * 提供给 AI 工具的用户资料，仅包含识别用户所需的字段。
 */
public record AiUserInfo(Long userId, String username, String nickname) {
}
