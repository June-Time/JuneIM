package com.june.im.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.june.im.annotation.RedisLock;
import com.june.im.common.constant.RabbitMqConstant;
import com.june.im.common.constant.RedisKey;
import com.june.im.common.context.UserContext;
import com.june.im.common.exception.BizException;
import com.june.im.dto.GroupMessageDto;
import com.june.im.dto.GroupMessageReadDto;
import com.june.im.dto.GroupMessageSyncDto;
import com.june.im.entity.GroupMember;
import com.june.im.entity.GroupMessage;
import com.june.im.mapper.GroupMessageMapper;
import com.june.im.model.message.MessageStatusType;
import com.june.im.model.message.MessageType;
import com.june.im.model.message.ReceiveMessage;
import com.june.im.service.GroupMemberService;
import com.june.im.service.GroupMessageService;
import com.june.im.service.MessageSequenceService;
import com.june.im.service.OutboxService;
import com.june.im.vo.GroupMessageStateVo;
import com.june.im.vo.GroupMessageVo;
import com.june.im.vo.MessageSyncVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class GroupMessageServiceImpl extends ServiceImpl<GroupMessageMapper, GroupMessage> implements GroupMessageService {

    private static final RedisScript<String> ADVANCE_READ_POSITION = RedisScript.of(
            new ClassPathResource("lua/advance_read_position.lua"), String.class);

    private final GroupMemberService groupMemberService;
    private final OutboxService outboxService;
    private final MessageSequenceService messageSequenceService;
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    @RedisLock(prefixKey = RedisKey.GROUP_MESSAGE_LOCK, key = "#dto.groupId")
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public GroupMessage send(GroupMessageDto dto) {
        Long userId = UserContext.getUserId();
        Long groupId = dto.getGroupId();
        checkMember(groupId, userId);
        GroupMessage latest = latestMessage(groupId);
        long seq = messageSequenceService.nextSeq(RedisKey.GROUP_MESSAGE_SEQUENCE + groupId,
                latest == null ? 0 : latest.getSeqNo());

        GroupMessage message = new GroupMessage();
        BeanUtils.copyProperties(dto, message);
        message.setSenderId(userId);
        message.setSeqNo(seq);
        message.setStatus(MessageStatusType.UNREAD.code());
        message.setSendTime(LocalDateTime.now());
        if (!save(message)) {
            throw new IllegalStateException("群聊消息保存失败");
        }

        // 在当前事务中读取成员，保存接收者快照，重试时不重新查成员。
        List<Long> receiverIds = groupMemberService.lambdaQuery()
                .select(GroupMember::getUserId)
                .eq(GroupMember::getGroupId, groupId)
                .ne(GroupMember::getUserId, userId)
                .list().stream().map(GroupMember::getUserId).toList();
        ReceiveMessage<GroupMessage> receiveMessage = ReceiveMessage.<GroupMessage>builder()
                .type(MessageType.GROUP_MESSAGE.code())
                .receiverIdList(receiverIds)
                .data(message)
                .build();
        outboxService.enqueue(message.getId(), receiveMessage,
                RabbitMqConstant.EXCHANGE_TOPIC_NAME, RabbitMqConstant.GROUP_MESSAGE_ROUTING_KEY);
        return message;
    }

    @Override
    public MessageSyncVo<GroupMessageVo> sync(GroupMessageSyncDto dto) {
        Long userId = UserContext.getUserId();
        Long groupId = dto.getGroupId();
        checkMember(groupId, userId);
        GroupMessage latest = latestMessage(groupId);
        long upper = dto.resolveUpperSeq(latest == null ? 0 : latest.getSeqNo());
        LocalDateTime retentionStart = LocalDateTime.now().minusDays(30);

        List<GroupMessage> messages = lambdaQuery()
                .eq(GroupMessage::getGroupId, groupId)
                .gt(GroupMessage::getSeqNo, dto.getAfterSeq())
                .le(GroupMessage::getSeqNo, upper)
                .ge(GroupMessage::getSendTime, retentionStart)
                .orderByAsc(GroupMessage::getSeqNo)
                .page(new Page<>(1, dto.getLimit() + 1, false)).getRecords();
        boolean hasMore = messages.size() > dto.getLimit();
        if (hasMore) {
            messages = messages.subList(0, dto.getLimit());
        }
        boolean truncated = lambdaQuery()
                .eq(GroupMessage::getGroupId, groupId)
                .gt(GroupMessage::getSeqNo, dto.getAfterSeq())
                .le(GroupMessage::getSeqNo, upper)
                .lt(GroupMessage::getSendTime, retentionStart)
                .exists();

        long readPosition = getReadPosition(groupId, userId);
        List<GroupMessageVo> vos = messages.stream()
                .map(message -> toVo(message, userId, readPosition)).toList();
        return MessageSyncVo.<GroupMessageVo>builder()
                .messages(vos)
                .nextSeq(hasMore ? messages.get(messages.size() - 1).getSeqNo() : upper)
                .upperSeq(upper)
                .hasMore(hasMore)
                .retentionStartTime(retentionStart)
                .historyTruncated(truncated)
                .build();
    }

    @Override
    public GroupMessageStateVo read(GroupMessageReadDto dto) {
        Long userId = UserContext.getUserId();
        checkMember(dto.getGroupId(), userId);
        boolean belongsToGroup = lambdaQuery()
                .eq(GroupMessage::getId, dto.getMessageId())
                .eq(GroupMessage::getGroupId, dto.getGroupId())
                .exists();
        if (!belongsToGroup) {
            throw new BizException("已读消息不属于当前群聊");
        }
        stringRedisTemplate.execute(ADVANCE_READ_POSITION,
                List.of(RedisKey.GROUP_MESSAGE_READ_POSITION + dto.getGroupId()),
                userId.toString(), dto.getMessageId().toString());
        log.info("群聊已读位置已更新, userId = {}, groupId = {}, messageId = {}",
                userId, dto.getGroupId(), dto.getMessageId());
        return state(dto.getGroupId());
    }

    @Override
    public GroupMessageStateVo state(Long groupId) {
        Long userId = UserContext.getUserId();
        checkMember(groupId, userId);
        GroupMessage latest = latestMessage(groupId);
        long readPosition = getReadPosition(groupId, userId);
        long unreadCount = lambdaQuery()
                .eq(GroupMessage::getGroupId, groupId)
                .ne(GroupMessage::getSenderId, userId)
                .gt(GroupMessage::getId, readPosition)
                .ge(GroupMessage::getSendTime, LocalDateTime.now().minusDays(30))
                .count();
        return GroupMessageStateVo.builder()
                .latestMessageId(latest == null ? 0L : latest.getId())
                .latestSeq(latest == null ? 0L : latest.getSeqNo())
                .myReadMessageId(readPosition)
                .unreadCount(unreadCount)
                .build();
    }

    private long getReadPosition(Long groupId, Long userId) {
        String position = stringRedisTemplate.<String, String>opsForHash()
                .get(RedisKey.GROUP_MESSAGE_READ_POSITION + groupId, userId.toString());
        return position == null ? 0 : Long.parseLong(position);
    }

    private void checkMember(Long groupId, Long userId) {
        // 授权直接查库，避免命中尚未失效的 is_member 缓存。
        boolean member = groupMemberService.lambdaQuery()
                .eq(GroupMember::getGroupId, groupId)
                .eq(GroupMember::getUserId, userId)
                .exists();
        if (!member) {
            throw new BizException("您不是该群成员，无权限操作群消息");
        }
    }

    private GroupMessage latestMessage(Long groupId) {
        return lambdaQuery()
                .select(GroupMessage::getId, GroupMessage::getSeqNo)
                .eq(GroupMessage::getGroupId, groupId)
                .orderByDesc(GroupMessage::getSeqNo)
                .last("LIMIT 1")
                .one();
    }

    private GroupMessageVo toVo(GroupMessage message, Long userId, long readPosition) {
        GroupMessageVo vo = new GroupMessageVo();
        BeanUtils.copyProperties(message, vo);
        boolean read = userId.equals(message.getSenderId()) || message.getId() <= readPosition;
        vo.setStatus(read ? MessageStatusType.READ.code() : MessageStatusType.UNREAD.code());
        return vo;
    }
}
