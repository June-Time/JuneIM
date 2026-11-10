package com.june.im.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.june.im.annotation.RedisLock;
import com.june.im.common.constant.RabbitMqConstant;
import com.june.im.common.constant.RedisKey;
import com.june.im.common.context.UserContext;
import com.june.im.common.exception.BizException;
import com.june.im.dto.PrivateMessageDto;
import com.june.im.dto.PrivateMessageReadDto;
import com.june.im.dto.PrivateMessageSyncDto;
import com.june.im.entity.PrivateMessage;
import com.june.im.mapper.PrivateMessageMapper;
import com.june.im.model.message.MessageStatusType;
import com.june.im.model.message.MessageType;
import com.june.im.model.message.ReceiveMessage;
import com.june.im.service.FriendService;
import com.june.im.service.MessageSequenceService;
import com.june.im.service.OutboxService;
import com.june.im.service.PrivateMessageService;
import com.june.im.vo.MessageSyncVo;
import com.june.im.vo.PrivateMessageStateVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class PrivateMessageServiceImpl extends ServiceImpl<PrivateMessageMapper, PrivateMessage> implements PrivateMessageService {

    private final FriendService friendService;
    private final OutboxService outboxService;
    private final MessageSequenceService messageSequenceService;

    @Override
    @RedisLock(prefixKey = RedisKey.PRIVATE_MESSAGE_LOCK,
            key = "T(com.june.im.service.MessageSequenceService).privateConvKey("
                    + "T(com.june.im.common.context.UserContext).getUserId(), #dto.receiverId)")
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public PrivateMessage send(PrivateMessageDto dto) {
        Long senderId = UserContext.getUserId();
        Long receiverId = dto.getReceiverId();
        if (!friendService.isFriend(senderId, receiverId)) {
            throw new BizException("对方不是你的好友，不能发送私聊消息");
        }

        String convKey = MessageSequenceService.privateConvKey(senderId, receiverId);
        PrivateMessage latest = latestMessage(convKey);
        long seq = messageSequenceService.nextSeq(RedisKey.PRIVATE_MESSAGE_SEQUENCE + convKey,
                latest == null ? 0 : latest.getSeqNo());

        PrivateMessage message = new PrivateMessage();
        BeanUtils.copyProperties(dto, message);
        message.setSenderId(senderId);
        message.setConvKey(convKey);
        message.setSeqNo(seq);
        message.setStatus(MessageStatusType.UNREAD.code());
        message.setSendTime(LocalDateTime.now());
        if (!save(message)) {
            throw new IllegalStateException("私聊消息保存失败");
        }

        ReceiveMessage<PrivateMessage> receiveMessage = ReceiveMessage.<PrivateMessage>builder()
                .type(MessageType.PRIVATE_MESSAGE.code())
                .receiverIdList(List.of(receiverId))
                .data(message)
                .build();
        outboxService.enqueue(message.getId(), receiveMessage,
                RabbitMqConstant.EXCHANGE_TOPIC_NAME, RabbitMqConstant.PRIVATE_MESSAGE_ROUTING_KEY);
        return message;
    }

    @Override
    public MessageSyncVo<PrivateMessage> sync(PrivateMessageSyncDto dto) {
        // 会话键由登录用户和好友 ID 生成，不能由客户端指定任意会话。
        String convKey = MessageSequenceService.privateConvKey(UserContext.getUserId(), dto.getFriendId());
        PrivateMessage latest = latestMessage(convKey);
        long upper = dto.resolveUpperSeq(latest == null ? 0 : latest.getSeqNo());
        LocalDateTime retentionStart = LocalDateTime.now().minusDays(30);

        List<PrivateMessage> messages = lambdaQuery()
                .eq(PrivateMessage::getConvKey, convKey)
                .gt(PrivateMessage::getSeqNo, dto.getAfterSeq())
                .le(PrivateMessage::getSeqNo, upper)
                .ge(PrivateMessage::getSendTime, retentionStart)
                .orderByAsc(PrivateMessage::getSeqNo)
                .page(new Page<>(1, dto.getLimit() + 1, false)).getRecords();
        boolean hasMore = messages.size() > dto.getLimit();
        if (hasMore) {
            messages = messages.subList(0, dto.getLimit());
        }
        boolean truncated = lambdaQuery()
                .eq(PrivateMessage::getConvKey, convKey)
                .gt(PrivateMessage::getSeqNo, dto.getAfterSeq())
                .le(PrivateMessage::getSeqNo, upper)
                .lt(PrivateMessage::getSendTime, retentionStart)
                .exists();

        return MessageSyncVo.<PrivateMessage>builder()
                .messages(messages)
                .nextSeq(hasMore ? messages.get(messages.size() - 1).getSeqNo() : upper)
                .upperSeq(upper)
                .hasMore(hasMore)
                .retentionStartTime(retentionStart)
                .historyTruncated(truncated)
                .build();
    }

    @Override
    public PrivateMessageStateVo read(PrivateMessageReadDto dto) {
        Long userId = UserContext.getUserId();
        String convKey = MessageSequenceService.privateConvKey(userId, dto.getFriendId());
        PrivateMessage boundary = lambdaQuery()
                .eq(PrivateMessage::getId, dto.getMessageId())
                .eq(PrivateMessage::getConvKey, convKey)
                .one();
        if (boundary == null) {
            throw new BizException("已读消息不属于当前会话");
        }

        lambdaUpdate()
                .eq(PrivateMessage::getSenderId, dto.getFriendId())
                .eq(PrivateMessage::getReceiverId, userId)
                .eq(PrivateMessage::getStatus, MessageStatusType.UNREAD.code())
                .le(PrivateMessage::getSeqNo, boundary.getSeqNo())
                .set(PrivateMessage::getStatus, MessageStatusType.READ.code())
                .update();
        log.info("私聊已读位置已更新, userId = {}, friendId = {}, messageId = {}",
                userId, dto.getFriendId(), boundary.getId());
        return state(dto.getFriendId());
    }

    @Override
    public PrivateMessageStateVo state(Long friendId) {
        Long userId = UserContext.getUserId();
        PrivateMessage latest = latestMessage(MessageSequenceService.privateConvKey(userId, friendId));
        PrivateMessage myRead = latestReadMessage(friendId, userId);
        PrivateMessage peerRead = latestReadMessage(userId, friendId);
        long unreadCount = lambdaQuery()
                .eq(PrivateMessage::getSenderId, friendId)
                .eq(PrivateMessage::getReceiverId, userId)
                .eq(PrivateMessage::getStatus, MessageStatusType.UNREAD.code())
                .ge(PrivateMessage::getSendTime, LocalDateTime.now().minusDays(30))
                .count();
        return PrivateMessageStateVo.builder()
                .latestMessageId(latest == null ? 0L : latest.getId())
                .latestSeq(latest == null ? 0L : latest.getSeqNo())
                .myReadMessageId(myRead == null ? 0L : myRead.getId())
                .myReadSeq(myRead == null ? 0L : myRead.getSeqNo())
                .peerReadMessageId(peerRead == null ? 0L : peerRead.getId())
                .peerReadSeq(peerRead == null ? 0L : peerRead.getSeqNo())
                .unreadCount(unreadCount)
                .build();
    }

    private PrivateMessage latestMessage(String convKey) {
        return lambdaQuery()
                .select(PrivateMessage::getId, PrivateMessage::getSeqNo)
                .eq(PrivateMessage::getConvKey, convKey)
                .orderByDesc(PrivateMessage::getSeqNo)
                .last("LIMIT 1")
                .one();
    }

    private PrivateMessage latestReadMessage(Long senderId, Long receiverId) {
        return lambdaQuery()
                .select(PrivateMessage::getId, PrivateMessage::getSeqNo)
                .eq(PrivateMessage::getSenderId, senderId)
                .eq(PrivateMessage::getReceiverId, receiverId)
                .eq(PrivateMessage::getStatus, MessageStatusType.READ.code())
                .orderByDesc(PrivateMessage::getSeqNo)
                .last("LIMIT 1")
                .one();
    }
}
