package com.june.im.ai.tool;

import com.june.im.ai.tool.user.AiUserInfo;
import com.june.im.common.context.UserContext;
import com.june.im.common.exception.BizException;
import com.june.im.common.exception.constant.ErrorConstant;
import com.june.im.service.UserService;
import com.june.im.vo.UserVo;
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

    private final UserService userService;

    @Tool(description = "查询当前登录用户本人的用户ID、用户名和昵称。用户询问我的ID、我的用户名或我是谁时使用，不接受其他用户作为本人。")
    public AiUserInfo getCurrentUser() {
        Long currentUserId = UserContext.getUserId();
        try {
            if (currentUserId == null) {
                throw new BizException(ErrorConstant.USER_NOT_LOGIN);
            }
            AiUserInfo result = toAiUserInfo(userService.get());
            log.info("用户查询工具执行成功，tool = getCurrentUser, userId = {}", currentUserId);
            return result;
        } catch (BizException exception) {
            log.warn("用户查询工具执行失败，tool = getCurrentUser, userId = {}", currentUserId);
            throw exception;
        } catch (RuntimeException exception) {
            log.error("用户查询工具执行异常，tool = getCurrentUser, userId = {}", currentUserId);
            throw new BizException("用户查询失败，请稍后重试");
        }
    }

    @Tool(description = "根据明确的用户ID查询全站用户，返回该用户的ID、用户名和昵称。ID只代表查询目标，不改变当前登录身份，也不读取聊天记录。")
    public AiUserInfo getUserById(
            @ToolParam(description = "用户明确指定的目标用户ID，必须为正整数，不得猜测。") Long userId) {
        Long currentUserId = UserContext.getUserId();
        try {
            if (currentUserId == null) {
                throw new BizException(ErrorConstant.USER_NOT_LOGIN);
            }
            if (userId == null || userId <= 0) {
                throw new BizException("用户ID必须为正整数");
            }
            AiUserInfo result = toAiUserInfo(userService.getById(userId));
            log.info("用户查询工具执行成功，tool = getUserById, userId = {}", currentUserId);
            return result;
        } catch (BizException exception) {
            log.warn("用户查询工具执行失败，tool = getUserById, userId = {}", currentUserId);
            throw exception;
        } catch (RuntimeException exception) {
            log.error("用户查询工具执行异常，tool = getUserById, userId = {}", currentUserId);
            throw new BizException("用户查询失败，请稍后重试");
        }
    }

    @Tool(description = "根据完整用户名（登录账号）精确查询全站用户，返回ID、用户名和昵称。用户只提供昵称或部分名称时应使用searchUsers，不把昵称当成用户名。")
    public AiUserInfo getUserByUsername(
            @ToolParam(description = "完整用户名（登录账号），不是昵称，不得补全或猜测。") String username) {
        Long currentUserId = UserContext.getUserId();
        try {
            if (currentUserId == null) {
                throw new BizException(ErrorConstant.USER_NOT_LOGIN);
            }
            String normalizedUsername = username.strip();
            AiUserInfo result = toAiUserInfo(userService.getByUsername(normalizedUsername));
            log.info("用户查询工具执行成功，tool = getUserByUsername, userId = {}", currentUserId);
            return result;
        } catch (BizException exception) {
            log.warn("用户查询工具执行失败，tool = getUserByUsername, userId = {}", currentUserId);
            throw exception;
        } catch (RuntimeException exception) {
            log.error("用户查询工具执行异常，tool = getUserByUsername, userId = {}", currentUserId);
            throw new BizException("用户查询失败，请稍后重试");
        }
    }

    @Tool(description = "按用户名或昵称关键词模糊查询全站用户，按用户ID倒序返回前10名候选，仅包含ID、用户名和昵称。空列表表示未找到；多候选不得擅自选择第一名，可能还有更多匹配，可缩小关键词继续查询。")
    public List<AiUserInfo> searchUsers(
            @ToolParam(description = "用户提供的用户名或昵称关键词，不得为空，不得虚构。") String keyword) {
        Long currentUserId = UserContext.getUserId();
        try {
            if (currentUserId == null) {
                throw new BizException(ErrorConstant.USER_NOT_LOGIN);
            }
            String normalizedKeyword = keyword.strip();
            // 现有分页服务的列表元素为 UserVo，只映射已确认的三个字段。
            List<?> users = userService.getByName(normalizedKeyword, 1, SEARCH_LIMIT).getPageList();
            List<AiUserInfo> result = users.stream()
                    .map(user -> toAiUserInfo((UserVo) user))
                    .toList();
            log.info("用户查询工具执行成功，tool = searchUsers, userId = {}", currentUserId);
            return result;
        } catch (BizException exception) {
            log.warn("用户查询工具执行失败，tool = searchUsers, userId = {}", currentUserId);
            throw exception;
        } catch (RuntimeException exception) {
            log.error("用户查询工具执行异常，tool = searchUsers, userId = {}", currentUserId);
            throw new BizException("用户查询失败，请稍后重试");
        }
    }

    private AiUserInfo toAiUserInfo(UserVo user) {
        return new AiUserInfo(user.getUserId(), user.getUsername(), user.getNickname());
    }
}
