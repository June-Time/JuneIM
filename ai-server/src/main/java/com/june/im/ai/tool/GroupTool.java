package com.june.im.ai.tool;

import com.june.im.ai.tool.model.AiGroupInfo;
import com.june.im.ai.im.ImQueryClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 只读群组查询，三个工具均仅查询当前登录用户已加入的群组。
 */
@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(prefix = "ai", name = "enabled", havingValue = "true")
public class GroupTool {

    private final ImQueryClient imQueryClient;

    @Tool(description = "根据明确群ID查询当前登录用户已加入的群组，仅返回群ID和群名。不能查询未加入的群组，群ID只代表查询目标，不改变操作者身份，也不读取聊天记录。")
    public AiGroupInfo getGroupById(
            @ToolParam(description = "用户明确指定的群ID，必须为正整数，不得猜测。") Long groupId) {
        if (groupId == null || groupId <= 0) {
            throw new IllegalArgumentException("群组ID必须为正整数");
        }
        return toAiGroupInfo(imQueryClient.groupById(groupId));
    }

    @Tool(description = "根据完整群名精确查询当前登录用户已加入的群组，按群ID倒序最多返回10个候选，仅包含群ID和群名。同名群可能有多个，必须展示候选供用户明确选择，不能擅自选取第一条；空列表表示已加入群组中没有匹配。")
    public List<AiGroupInfo> getGroupByName(
            @ToolParam(description = "用户提供的完整群名，不能为空，不自行补全；部分群名使用searchGroups。") String groupName) {
        if (!StringUtils.hasText(groupName)) {
            throw new IllegalArgumentException("群组名称不能为空");
        }
        return imQueryClient.groupsByName(groupName.strip()).stream().map(this::toAiGroupInfo).toList();
    }

    @Tool(description = "按群名关键词模糊查询当前登录用户已加入的群组，按群ID倒序最多返回10个候选，仅包含群ID和群名。可能还有更多匹配，可缩小关键词；多个候选不得擅自选取第一条。空列表不代表全站不存在该群。")
    public List<AiGroupInfo> searchGroups(
            @ToolParam(description = "用户提供的群名关键词，不能为空，不得虚构。") String keyword) {
        if (!StringUtils.hasText(keyword)) {
            throw new IllegalArgumentException("群组查询关键词不能为空");
        }
        return imQueryClient.searchGroups(keyword.strip()).stream().map(this::toAiGroupInfo).toList();
    }

    private AiGroupInfo toAiGroupInfo(com.june.im.contract.AiGroupInfo group) {
        return new AiGroupInfo(group.groupId(), group.groupName());
    }
}
