package com.june.im.ai.tool;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.june.im.ai.tool.chat.AiChatMessage;
import com.june.im.common.context.UserContext;
import com.june.im.common.exception.BizException;
import com.june.im.common.exception.constant.ErrorConstant;
import com.june.im.entity.GroupMember;
import com.june.im.entity.GroupMessage;
import com.june.im.entity.PrivateMessage;
import com.june.im.service.FriendService;
import com.june.im.service.GroupMemberService;
import com.june.im.service.GroupMessageService;
import com.june.im.service.PrivateMessageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 只读 IM 聊天搜索与摘要资料读取，摘要由当前对话模型根据真实记录生成。
 */
@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(prefix = "ai", name = "enabled", havingValue = "true")
public class ChatTool {

    private static final int TEXT_CONTENT_TYPE = 1;
    private static final int DEFAULT_LIMIT = 30;
    private static final int MAX_LIMIT = 100;
    private static final ZoneOffset OFFSET = ZoneOffset.ofHours(8);
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter
            .ofPattern("uuuu-MM-dd HH:mm:ss").withResolverStyle(ResolverStyle.STRICT);
    private static final Pattern TIME_PATTERN = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}");

    private final PrivateMessageService privateMessageService;
    private final GroupMessageService groupMessageService;
    private final FriendService friendService;
    private final GroupMemberService groupMemberService;

    @Tool(description = "搜索当前用户与指定当前好友之间的双向文本私聊。可按关键词过滤；取范围内最近若干条并按时间升序返回。时间必须为东八区 yyyy-MM-dd HH:mm:ss，两端省略默认最近24小时，开始包含、结束不包含。不修改已读状态。")
    public List<AiChatMessage> searchPrivateMessages(
            @ToolParam(description = "明确的目标好友用户ID，必须为正整数，不代表操作者身份。") Long friendId,
            @ToolParam(description = "可选的文本搜索关键词；省略或空白时读取范围内全部文本类型。", required = false) String keyword,
            @ToolParam(description = "可选开始时间，东八区 yyyy-MM-dd HH:mm:ss，例如2026-10-14 00:00:00；须与结束时间一起提供或一起省略。", required = false) String startTime,
            @ToolParam(description = "可选排他结束时间，东八区 yyyy-MM-dd HH:mm:ss，例如2026-10-15 00:00:00；不接受自然语言、时间戳或时区。", required = false) String endTime,
            @ToolParam(description = "最多读取的最近消息数量，默认30，允许1至100，不提供分页。", required = false) Integer limit) {
        Long currentUserId = UserContext.getUserId();
        try {
            if (currentUserId == null) {
                throw new BizException(ErrorConstant.USER_NOT_LOGIN);
            }
            if (friendId == null || friendId <= 0) {
                throw new BizException("聊天目标ID必须为正整数");
            }
            if (!friendService.isFriend(currentUserId, friendId)) {
                throw new BizException("对方不是你的好友，不能查询私聊记录");
            }
            TimeRange range = getTimeRange(startTime, endTime);
            int size = getLimit(limit);
            String normalizedKeyword = keyword == null ? null : keyword.strip();

            List<PrivateMessage> messages = privateMessageService.lambdaQuery()
                    .eq(PrivateMessage::getContentType, TEXT_CONTENT_TYPE)
                    .ge(PrivateMessage::getSendTime, range.start())
                    .lt(PrivateMessage::getSendTime, range.end())
                    .and(wrapper -> wrapper
                            .nested(pair -> pair.eq(PrivateMessage::getSenderId, currentUserId)
                                    .eq(PrivateMessage::getReceiverId, friendId))
                            .or()
                            .nested(pair -> pair.eq(PrivateMessage::getSenderId, friendId)
                                    .eq(PrivateMessage::getReceiverId, currentUserId)))
                    .like(StringUtils.hasText(normalizedKeyword), PrivateMessage::getContent, normalizedKeyword)
                    .orderByDesc(PrivateMessage::getSendTime, PrivateMessage::getId)
                    .page(new Page<>(1, size, false))
                    .getRecords();

            List<AiChatMessage> result = messages.stream()
                    .sorted(Comparator.comparing(PrivateMessage::getSendTime).thenComparing(PrivateMessage::getId))
                    .map(message -> new AiChatMessage(message.getId(), message.getSenderId(),
                            message.getSendTime().format(TIME_FORMAT), message.getContent()))
                    .toList();
            log.info("聊天工具查询成功，tool = searchPrivateMessages, userId = {}, targetId = {}", currentUserId, friendId);
            return result;
        } catch (BizException exception) {
            log.warn("聊天工具查询失败，tool = searchPrivateMessages, userId = {}, targetId = {}", currentUserId, friendId);
            throw exception;
        } catch (RuntimeException exception) {
            log.error("聊天工具查询异常，tool = searchPrivateMessages, userId = {}, targetId = {}", currentUserId, friendId);
            throw new BizException("聊天记录查询失败，请稍后重试");
        }
    }

    @Tool(description = "搜索指定群的文本聊天记录。仅当前群成员可用，允许读取入群前历史。可按关键词过滤，取范围内最近若干条并按时间升序返回。时间为东八区 yyyy-MM-dd HH:mm:ss，两端省略默认最近24小时，开始包含、结束不包含。不修改已读状态。")
    public List<AiChatMessage> searchGroupMessages(
            @ToolParam(description = "明确的目标群ID，必须为正整数；没有群ID时先询问，不猜测。") Long groupId,
            @ToolParam(description = "可选的文本搜索关键词；省略或空白时读取范围内全部文本类型。", required = false) String keyword,
            @ToolParam(description = "可选开始时间，东八区 yyyy-MM-dd HH:mm:ss，例如2026-10-14 00:00:00；须与结束时间一起提供或一起省略。", required = false) String startTime,
            @ToolParam(description = "可选排他结束时间，东八区 yyyy-MM-dd HH:mm:ss，例如2026-10-15 00:00:00；不接受自然语言、时间戳或时区。", required = false) String endTime,
            @ToolParam(description = "最多读取的最近消息数量，默认30，允许1至100，不提供分页。", required = false) Integer limit) {
        Long currentUserId = UserContext.getUserId();
        try {
            if (currentUserId == null) {
                throw new BizException(ErrorConstant.USER_NOT_LOGIN);
            }
            if (groupId == null || groupId <= 0) {
                throw new BizException("聊天目标ID必须为正整数");
            }
            boolean isMember = groupMemberService.lambdaQuery()
                    .eq(GroupMember::getGroupId, groupId)
                    .eq(GroupMember::getUserId, currentUserId)
                    .exists();
            if (!isMember) {
                throw new BizException("你不是该群的当前成员，不能查询群聊记录");
            }
            TimeRange range = getTimeRange(startTime, endTime);
            int size = getLimit(limit);
            String normalizedKeyword = keyword == null ? null : keyword.strip();

            List<GroupMessage> messages = groupMessageService.lambdaQuery()
                    .eq(GroupMessage::getGroupId, groupId)
                    .eq(GroupMessage::getContentType, TEXT_CONTENT_TYPE)
                    .ge(GroupMessage::getSendTime, range.start())
                    .lt(GroupMessage::getSendTime, range.end())
                    .like(StringUtils.hasText(normalizedKeyword), GroupMessage::getContent, normalizedKeyword)
                    .orderByDesc(GroupMessage::getSendTime, GroupMessage::getId)
                    .page(new Page<>(1, size, false))
                    .getRecords();

            List<AiChatMessage> result = messages.stream()
                    .sorted(Comparator.comparing(GroupMessage::getSendTime).thenComparing(GroupMessage::getId))
                    .map(message -> new AiChatMessage(message.getId(), message.getSenderId(),
                            message.getSendTime().format(TIME_FORMAT), message.getContent()))
                    .toList();
            log.info("聊天工具查询成功，tool = searchGroupMessages, userId = {}, targetId = {}", currentUserId, groupId);
            return result;
        } catch (BizException exception) {
            log.warn("聊天工具查询失败，tool = searchGroupMessages, userId = {}, targetId = {}", currentUserId, groupId);
            throw exception;
        } catch (RuntimeException exception) {
            log.error("聊天工具查询异常，tool = searchGroupMessages, userId = {}, targetId = {}", currentUserId, groupId);
            throw new BizException("聊天记录查询失败，请稍后重试");
        }
    }

    @Tool(description = "为整理当前用户与指定好友的私聊摘要获取真实文本记录。返回原始消息列表，由你根据这些记录生成摘要，不返回已生成的摘要。默认最近24小时的最近30条，最多100条；只有当前好友可查询，不创建待办或保存记忆。")
    public List<AiChatMessage> summarizePrivateMessages(
            @ToolParam(description = "明确的目标好友用户ID，必须为正整数。") Long friendId,
            @ToolParam(description = "可选开始时间，东八区 yyyy-MM-dd HH:mm:ss；须与结束时间一起提供或一起省略，省略时默认最近24小时。", required = false) String startTime,
            @ToolParam(description = "可选排他结束时间，东八区 yyyy-MM-dd HH:mm:ss；必须晚于开始时间，不接受自然语言、时间戳或时区。", required = false) String endTime,
            @ToolParam(description = "最多读取的最近文本消息数量，默认30，允许1至100。摘要只覆盖实际返回的记录。", required = false) Integer limit) {
        return searchPrivateMessages(friendId, null, startTime, endTime, limit);
    }

    @Tool(description = "为整理指定群的聊天摘要获取真实文本记录。返回原始消息列表，由你根据这些记录生成摘要，不返回已生成的摘要。仅当前群成员可用，允许读取入群前历史。默认最近24小时的最近30条，最多100条，不创建待办或保存记忆。")
    public List<AiChatMessage> summarizeGroupMessages(
            @ToolParam(description = "明确的目标群ID，必须为正整数；没有群ID时先询问。") Long groupId,
            @ToolParam(description = "可选开始时间，东八区 yyyy-MM-dd HH:mm:ss；须与结束时间一起提供或一起省略，省略时默认最近24小时。", required = false) String startTime,
            @ToolParam(description = "可选排他结束时间，东八区 yyyy-MM-dd HH:mm:ss；必须晚于开始时间，不接受自然语言、时间戳或时区。", required = false) String endTime,
            @ToolParam(description = "最多读取的最近文本消息数量，默认30，允许1至100。摘要只覆盖实际返回的记录。", required = false) Integer limit) {
        return searchGroupMessages(groupId, null, startTime, endTime, limit);
    }

    private TimeRange getTimeRange(String startTime, String endTime) {
        boolean hasStart = StringUtils.hasText(startTime);
        boolean hasEnd = StringUtils.hasText(endTime);
        if (!hasStart && !hasEnd) {
            LocalDateTime end = LocalDateTime.now(OFFSET).truncatedTo(ChronoUnit.SECONDS);
            return new TimeRange(end.minusDays(1), end);
        }
        if (!hasStart || !hasEnd) {
            throw new BizException("请同时提供开始时间和结束时间，格式为yyyy-MM-dd HH:mm:ss");
        }
        LocalDateTime start = parseTime(startTime);
        LocalDateTime end = parseTime(endTime);
        if (!start.isBefore(end)) {
            throw new BizException("开始时间必须早于结束时间");
        }
        return new TimeRange(start, end);
    }

    private LocalDateTime parseTime(String time) {
        if (!TIME_PATTERN.matcher(time).matches()) {
            throw new BizException("时间格式必须为yyyy-MM-dd HH:mm:ss，例如2026-10-14 09:00:00");
        }
        try {
            return LocalDateTime.parse(time, TIME_FORMAT);
        } catch (DateTimeParseException exception) {
            throw new BizException("日期或时间不合法，请检查后重试");
        }
    }

    private int getLimit(Integer limit) {
        int size = limit == null ? DEFAULT_LIMIT : limit;
        if (size < 1 || size > MAX_LIMIT) {
            throw new BizException("聊天记录查询数量必须在1至100之间");
        }
        return size;
    }

    private record TimeRange(LocalDateTime start, LocalDateTime end) {
    }
}
