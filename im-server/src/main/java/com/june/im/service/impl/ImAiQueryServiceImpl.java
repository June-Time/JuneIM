package com.june.im.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.june.im.common.context.UserContext;
import com.june.im.common.exception.BizException;
import com.june.im.contract.AiChatMessage;
import com.june.im.contract.AiFileInfo;
import com.june.im.contract.AiGroupInfo;
import com.june.im.contract.AiUserInfo;
import com.june.im.contract.ChatSearchRequest;
import com.june.im.entity.File;
import com.june.im.entity.GroupMessage;
import com.june.im.entity.PrivateMessage;
import com.june.im.service.FileService;
import com.june.im.service.FriendService;
import com.june.im.service.GroupMemberService;
import com.june.im.service.GroupMessageService;
import com.june.im.service.GroupService;
import com.june.im.service.ImAiQueryService;
import com.june.im.service.PrivateMessageService;
import com.june.im.service.UserService;
import com.june.im.vo.GroupVo;
import com.june.im.vo.UserVo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ImAiQueryServiceImpl implements ImAiQueryService {

    private static final int TEXT_CONTENT_TYPE = 1;
    private static final int DEFAULT_LIMIT = 30;
    private static final int MAX_LIMIT = 100;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final ZoneOffset OFFSET = ZoneOffset.ofHours(8);

    private final UserService userService;
    private final GroupService groupService;
    private final GroupMemberService groupMemberService;
    private final FriendService friendService;
    private final PrivateMessageService privateMessageService;
    private final GroupMessageService groupMessageService;
    private final FileService fileService;

    @Override
    public AiUserInfo currentUser() {
        return toUser(userService.get());
    }

    @Override
    public AiUserInfo userById(Long userId) {
        return toUser(userService.getById(userId));
    }

    @Override
    public AiUserInfo userByUsername(String username) {
        return toUser(userService.getByUsername(username.strip()));
    }

    @Override
    public List<AiUserInfo> searchUsers(String keyword, int limit) {
        int size = boundedLimit(limit, 10);
        return userService.getByName(keyword.strip(), 1, size).getPageList().stream()
                .map(item -> toUser((UserVo) item)).toList();
    }

    @Override
    public AiGroupInfo groupById(Long groupId) {
        requireMember(groupId);
        return toGroup(groupService.getById(groupId));
    }

    @Override
    public List<AiGroupInfo> groupsByName(String name) {
        return groupService.getJoinedGroupsByName(name.strip()).stream().map(this::toGroup).toList();
    }

    @Override
    public List<AiGroupInfo> searchGroups(String keyword) {
        return groupService.searchJoinedGroups(keyword.strip()).stream().map(this::toGroup).toList();
    }

    @Override
    public List<AiChatMessage> searchPrivate(ChatSearchRequest request) {
        Long currentUserId = currentUserId();
        if (!friendService.isFriend(currentUserId, request.targetId())) {
            throw new BizException("对方不是你的好友，不能查询私聊记录");
        }
        TimeRange range = timeRange(request.startTime(), request.endTime());
        int limit = boundedLimit(request.limit(), MAX_LIMIT);
        String keyword = request.keyword() == null ? "" : request.keyword().strip();
        List<PrivateMessage> messages = privateMessageService.lambdaQuery()
                .eq(PrivateMessage::getContentType, TEXT_CONTENT_TYPE)
                .ge(PrivateMessage::getSendTime, range.start())
                .lt(PrivateMessage::getSendTime, range.end())
                .and(wrapper -> wrapper
                        .nested(pair -> pair.eq(PrivateMessage::getSenderId, currentUserId)
                                .eq(PrivateMessage::getReceiverId, request.targetId()))
                        .or()
                        .nested(pair -> pair.eq(PrivateMessage::getSenderId, request.targetId())
                                .eq(PrivateMessage::getReceiverId, currentUserId)))
                .like(!keyword.isBlank(), PrivateMessage::getContent, keyword)
                .orderByDesc(PrivateMessage::getSendTime, PrivateMessage::getId)
                .page(new Page<>(1, limit, false)).getRecords();
        return messages.stream().sorted(Comparator.comparing(PrivateMessage::getSendTime)
                        .thenComparing(PrivateMessage::getId))
                .map(message -> new AiChatMessage(message.getId(), message.getSenderId(),
                        message.getSendTime().format(TIME_FORMAT), message.getContent())).toList();
    }

    @Override
    public List<AiChatMessage> searchGroup(ChatSearchRequest request) {
        requireMember(request.targetId());
        TimeRange range = timeRange(request.startTime(), request.endTime());
        int limit = boundedLimit(request.limit(), MAX_LIMIT);
        String keyword = request.keyword() == null ? "" : request.keyword().strip();
        List<GroupMessage> messages = groupMessageService.lambdaQuery()
                .eq(GroupMessage::getGroupId, request.targetId())
                .eq(GroupMessage::getContentType, TEXT_CONTENT_TYPE)
                .ge(GroupMessage::getSendTime, range.start())
                .lt(GroupMessage::getSendTime, range.end())
                .like(!keyword.isBlank(), GroupMessage::getContent, keyword)
                .orderByDesc(GroupMessage::getSendTime, GroupMessage::getId)
                .page(new Page<>(1, limit, false)).getRecords();
        return messages.stream().sorted(Comparator.comparing(GroupMessage::getSendTime)
                        .thenComparing(GroupMessage::getId))
                .map(message -> new AiChatMessage(message.getId(), message.getSenderId(),
                        message.getSendTime().format(TIME_FORMAT), message.getContent())).toList();
    }

    @Override
    public List<AiFileInfo> filesByName(String fileName) {
        LocalDateTime cutoff = LocalDateTime.now(OFFSET).minusHours(1);
        return fileService.lambdaQuery().eq(File::getUserId, currentUserId())
                .gt(File::getUploadTime, cutoff)
                .eq(fileName != null, File::getFileName, fileName)
                .orderByDesc(File::getUploadTime).last("LIMIT 10").list().stream()
                .map(file -> new AiFileInfo(file.getFileName(), file.getFilePath(), file.getFileSize(),
                        file.getUploadTime().atOffset(OFFSET).format(TIME_FORMAT))).toList();
    }

    private void requireMember(Long groupId) {
        if (!groupMemberService.isMember(groupId, currentUserId())) {
            throw new BizException("你不是该群的当前成员，不能查询群组或聊天记录");
        }
    }

    private Long currentUserId() {
        Long userId = UserContext.getUserId();
        if (userId == null) throw new BizException("用户未登录");
        return userId;
    }

    private static int boundedLimit(Integer limit, int max) {
        int value = limit == null ? DEFAULT_LIMIT : limit;
        if (value < 1 || value > max) throw new BizException("查询数量超出允许范围");
        return value;
    }

    private static TimeRange timeRange(String startTime, String endTime) {
        if (startTime == null || startTime.isBlank()) {
            LocalDateTime end = LocalDateTime.now(OFFSET).truncatedTo(ChronoUnit.SECONDS);
            return new TimeRange(end.minusDays(1), end);
        }
        if (endTime == null || endTime.isBlank()) {
            throw new BizException("请同时提供开始时间和结束时间");
        }
        try {
            LocalDateTime start = LocalDateTime.parse(startTime, TIME_FORMAT);
            LocalDateTime end = LocalDateTime.parse(endTime, TIME_FORMAT);
            if (!start.isBefore(end)) throw new BizException("开始时间必须早于结束时间");
            return new TimeRange(start, end);
        } catch (DateTimeParseException exception) {
            throw new BizException("时间格式必须为yyyy-MM-dd HH:mm:ss");
        }
    }

    private AiUserInfo toUser(UserVo user) {
        return new AiUserInfo(user.getUserId(), user.getUsername(), user.getNickname());
    }

    private AiGroupInfo toGroup(GroupVo group) {
        return new AiGroupInfo(group.getId(), group.getGroupName());
    }

    private record TimeRange(LocalDateTime start, LocalDateTime end) {}
}
