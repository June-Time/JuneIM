package com.june.im.ai.tool.group;

/**
 * 提供给 AI 的已加入群组资料，仅包含群 ID 和群名。
 */
public record AiGroupInfo(Long groupId, String groupName) {
}
