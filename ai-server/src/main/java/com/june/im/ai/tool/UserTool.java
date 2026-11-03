package com.june.im.ai.tool;

import com.june.im.ai.tool.model.AiUserInfo;
import com.june.im.ai.im.ImQueryClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 只读用户查询，操作身份来自当前登录用户，查询结果不包含完整用户资料。
 */
@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(prefix = "ai", name = "enabled", havingValue = "true")
public class UserTool {

    private static final int SEARCH_LIMIT = 10;

    private final ImQueryClient imQueryClient;

    @Tool(description = "查询当前登录用户本人的用户ID、用户名和昵称。用户询问我的ID、我的用户名或我是谁时使用，不接受其他用户作为本人。")
    public AiUserInfo getCurrentUser() {
        com.june.im.contract.AiUserInfo result = imQueryClient.currentUser();
        log.info("用户查询工具执行成功，tool = getCurrentUser, userId = {}", result.userId());
        return toAiUserInfo(result);
    }

    @Tool(description = "根据明确的用户ID查询全站用户，返回该用户的ID、用户名和昵称。ID只代表查询目标，不改变当前登录身份，也不读取聊天记录。")
    public AiUserInfo getUserById(
            @ToolParam(description = "用户明确指定的目标用户ID，必须为正整数，不得猜测。") Long userId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("用户ID必须为正整数");
        }
        return toAiUserInfo(imQueryClient.userById(userId));
    }

    @Tool(description = "根据完整用户名（登录账号）精确查询全站用户，返回ID、用户名和昵称。用户只提供昵称或部分名称时应使用searchUsers，不把昵称当成用户名。")
    public AiUserInfo getUserByUsername(
            @ToolParam(description = "完整用户名（登录账号），不是昵称，不得补全或猜测。") String username) {
        String normalizedUsername = username.strip();
        return toAiUserInfo(imQueryClient.userByUsername(normalizedUsername));
    }

    @Tool(description = "按用户名或昵称关键词模糊查询全站用户，按用户ID倒序返回前10名候选，仅包含ID、用户名和昵称。空列表表示未找到；多候选不得擅自选择第一名，可能还有更多匹配，可缩小关键词继续查询。")
    public List<AiUserInfo> searchUsers(
            @ToolParam(description = "用户提供的用户名或昵称关键词，不得为空，不得虚构。") String keyword) {
        String normalizedKeyword = keyword.strip();
        return imQueryClient.searchUsers(normalizedKeyword).stream()
                .map(this::toAiUserInfo)
                .toList();
    }

    private AiUserInfo toAiUserInfo(com.june.im.contract.AiUserInfo user) {
        return new AiUserInfo(user.userId(), user.username(), user.nickname());
    }
}
