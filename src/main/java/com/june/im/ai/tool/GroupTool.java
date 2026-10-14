package com.june.im.ai.tool;

import com.june.im.ai.tool.group.AiGroupInfo;
import com.june.im.common.context.UserContext;
import com.june.im.common.exception.BizException;
import com.june.im.common.exception.constant.ErrorConstant;
import com.june.im.entity.GroupMember;
import com.june.im.service.GroupMemberService;
import com.june.im.service.GroupService;
import com.june.im.vo.GroupVo;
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

    private final GroupService groupService;
    private final GroupMemberService groupMemberService;

    @Tool(description = "根据明确群ID查询当前登录用户已加入的群组，仅返回群ID和群名。不能查询未加入的群组，群ID只代表查询目标，不改变操作者身份，也不读取聊天记录。")
    public AiGroupInfo getGroupById(
            @ToolParam(description = "用户明确指定的群ID，必须为正整数，不得猜测。") Long groupId) {
        Long currentUserId = UserContext.getUserId();
        try {
            if (currentUserId == null) {
                throw new BizException(ErrorConstant.USER_NOT_LOGIN);
            }
            if (groupId == null || groupId <= 0) {
                throw new BizException("群组ID必须为正整数");
            }
            boolean isMember = groupMemberService.lambdaQuery()
                    .eq(GroupMember::getUserId, currentUserId)
                    .eq(GroupMember::getGroupId, groupId)
                    .exists();
            if (!isMember) {
                throw new BizException("你尚未加入该群组，无法查询");
            }
            AiGroupInfo result = toAiGroupInfo(groupService.getById(groupId));
            log.info("群组查询工具执行成功，tool = getGroupById, userId = {}", currentUserId);
            return result;
        } catch (BizException exception) {
            log.warn("群组查询工具执行失败，tool = getGroupById, userId = {}", currentUserId);
            throw exception;
        } catch (RuntimeException exception) {
            log.error("群组查询工具执行异常，tool = getGroupById, userId = {}", currentUserId);
            throw new BizException("群组查询失败，请稍后重试");
        }
    }

    @Tool(description = "根据完整群名精确查询当前登录用户已加入的群组，按群ID倒序最多返回10个候选，仅包含群ID和群名。同名群可能有多个，必须展示候选供用户明确选择，不能擅自选取第一条；空列表表示已加入群组中没有匹配。")
    public List<AiGroupInfo> getGroupByName(
            @ToolParam(description = "用户提供的完整群名，不能为空，不自行补全；部分群名使用searchGroups。") String groupName) {
        Long currentUserId = UserContext.getUserId();
        try {
            if (currentUserId == null) {
                throw new BizException(ErrorConstant.USER_NOT_LOGIN);
            }
            if (!StringUtils.hasText(groupName)) {
                throw new BizException("群组名称不能为空");
            }
            List<AiGroupInfo> result = groupService.getJoinedGroupsByName(groupName.strip()).stream()
                    .map(this::toAiGroupInfo)
                    .toList();
            log.info("群组查询工具执行成功，tool = getGroupByName, userId = {}", currentUserId);
            return result;
        } catch (BizException exception) {
            log.warn("群组查询工具执行失败，tool = getGroupByName, userId = {}", currentUserId);
            throw exception;
        } catch (RuntimeException exception) {
            log.error("群组查询工具执行异常，tool = getGroupByName, userId = {}", currentUserId);
            throw new BizException("群组查询失败，请稍后重试");
        }
    }

    @Tool(description = "按群名关键词模糊查询当前登录用户已加入的群组，按群ID倒序最多返回10个候选，仅包含群ID和群名。可能还有更多匹配，可缩小关键词；多个候选不得擅自选取第一条。空列表不代表全站不存在该群。")
    public List<AiGroupInfo> searchGroups(
            @ToolParam(description = "用户提供的群名关键词，不能为空，不得虚构。") String keyword) {
        Long currentUserId = UserContext.getUserId();
        try {
            if (currentUserId == null) {
                throw new BizException(ErrorConstant.USER_NOT_LOGIN);
            }
            if (!StringUtils.hasText(keyword)) {
                throw new BizException("群组查询关键词不能为空");
            }
            List<AiGroupInfo> result = groupService.searchJoinedGroups(keyword.strip()).stream()
                    .map(this::toAiGroupInfo)
                    .toList();
            log.info("群组查询工具执行成功，tool = searchGroups, userId = {}", currentUserId);
            return result;
        } catch (BizException exception) {
            log.warn("群组查询工具执行失败，tool = searchGroups, userId = {}", currentUserId);
            throw exception;
        } catch (RuntimeException exception) {
            log.error("群组查询工具执行异常，tool = searchGroups, userId = {}", currentUserId);
            throw new BizException("群组查询失败，请稍后重试");
        }
    }

    private AiGroupInfo toAiGroupInfo(GroupVo group) {
        return new AiGroupInfo(group.getId(), group.getGroupName());
    }
}
