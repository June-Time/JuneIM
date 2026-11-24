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
import com.june.im.vo.PrivateMessageVo;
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
import java.util.ArrayList;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class PrivateMessageServiceImpl extends ServiceImpl<PrivateMessageMapper, PrivateMessage> implements PrivateMessageService {

    private static final RedisScript<String> ADVANCE_READ_POSITION = RedisScript.of(
            new ClassPathResource("lua/advance_read_position.lua"), String.class);

    private final FriendService friendService;
    private final OutboxService outboxService;
    private final MessageSequenceService messageSequenceService;
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    @RedisLock(prefixKey = RedisKey.PRIVATE_MESSAGE_LOCK,
            key = "T(com.june.im.service.impl.PrivateMessageServiceImpl).privateConvKey("
                    + "T(com.june.im.common.context.UserContext).getUserId(), #dto.receiverId)")
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public PrivateMessage send(PrivateMessageDto dto) {
        Long senderId = UserContext.getUserId();
        Long receiverId = dto.getReceiverId();
        if (!friendService.isFriend(senderId, receiverId)) {
            throw new BizException("对方不是你的好友，不能发送私聊消息");
        }

        String convKey = privateConvKey(senderId, receiverId);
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
    public MessageSyncVo<PrivateMessageVo> sync(PrivateMessageSyncDto dto) {
        // 会话键由登录用户和好友 ID 生成，不能由客户端指定任意会话。
        Long userId = UserContext.getUserId();
        String convKey = privateConvKey(userId, dto.getFriendId());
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

        List<PrivateMessageVo> vos = new ArrayList<>(messages.size());
        for (PrivateMessage message : messages) {
            PrivateMessageVo vo = new PrivateMessageVo();
            BeanUtils.copyProperties(message, vo);
            vos.add(vo);
        }

        return MessageSyncVo.<PrivateMessageVo>builder()
                .messages(vos)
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
        Long friendId = dto.getFriendId();
        String convKey = privateConvKey(userId, friendId);
        boolean belongsToConversation = lambdaQuery()
                .eq(PrivateMessage::getId, dto.getMessageId())
                .eq(PrivateMessage::getConvKey, convKey)
                .exists();
        if (!belongsToConversation) {
            throw new BizException("已读消息不属于当前会话");
        }

        String position = stringRedisTemplate.execute(ADVANCE_READ_POSITION,
                List.of(RedisKey.PRIVATE_MESSAGE_READ_POSITION + convKey),
                userId.toString(), dto.getMessageId().toString());
        long readPosition = Long.parseLong(position);
        // 使用 Redis 实际保留的边界，重试也能补齐此前未落库的状态。
        lambdaUpdate()
                .eq(PrivateMessage::getConvKey, convKey)
                .eq(PrivateMessage::getSenderId, friendId)
                .eq(PrivateMessage::getReceiverId, userId)
                .eq(PrivateMessage::getStatus, MessageStatusType.UNREAD.code())
                .le(PrivateMessage::getId, readPosition)
                .set(PrivateMessage::getStatus, MessageStatusType.READ.code())
                .update();
        log.info("私聊消息已读状态已处理, userId = {}, friendId = {}, readPosition = {}",
                userId, friendId, readPosition);
        return state(friendId);
    }

    @Override
    public PrivateMessageStateVo state(Long friendId) {
        Long userId = UserContext.getUserId();
        String convKey = privateConvKey(userId, friendId);
        PrivateMessage latest = latestMessage(convKey);
        List<String> readPositions = stringRedisTemplate.<String, String>opsForHash()
                .multiGet(RedisKey.PRIVATE_MESSAGE_READ_POSITION + convKey,
                        List.of(userId.toString(), friendId.toString()));
        String myPosition = readPositions.get(0);
        String peerPosition = readPositions.get(1);
        long myReadPosition = myPosition == null ? 0 : Long.parseLong(myPosition);
        long peerReadPosition = peerPosition == null ? 0 : Long.parseLong(peerPosition);
        List<PrivateMessage> readMessages = lambdaQuery()
                .select(PrivateMessage::getId, PrivateMessage::getSeqNo)
                .eq(PrivateMessage::getConvKey, convKey)
                .in(PrivateMessage::getId, List.of(myReadPosition, peerReadPosition))
                .list();
        long myReadSeq = 0;
        long peerReadSeq = 0;
        for (PrivateMessage message : readMessages) {
            if (message.getId() == myReadPosition) {
                myReadSeq = message.getSeqNo();
            }
            if (message.getId() == peerReadPosition) {
                peerReadSeq = message.getSeqNo();
            }
        }
        long unreadCount = lambdaQuery()
                .eq(PrivateMessage::getSenderId, friendId)
                .eq(PrivateMessage::getReceiverId, userId)
                .gt(PrivateMessage::getId, myReadPosition)
                .ge(PrivateMessage::getSendTime, LocalDateTime.now().minusDays(30))
                .count();
        return PrivateMessageStateVo.builder()
                .latestMessageId(latest == null ? 0L : latest.getId())
                .latestSeq(latest == null ? 0L : latest.getSeqNo())
                .myReadMessageId(myReadPosition)
                .myReadSeq(myReadSeq)
                .peerReadMessageId(peerReadPosition)
                .peerReadSeq(peerReadSeq)
                .unreadCount(unreadCount)
                .build();
    }

    /** 发送锁的 SpEL 和私聊查询共用此方法，确保双方使用同一个会话键。 */
    public static String privateConvKey(Long userId, Long friendId) {
        return Math.min(userId, friendId) + "_" + Math.max(userId, friendId);
    }

    private PrivateMessage latestMessage(String convKey) {
        return lambdaQuery()
                .select(PrivateMessage::getId, PrivateMessage::getSeqNo)
                .eq(PrivateMessage::getConvKey, convKey)
                .orderByDesc(PrivateMessage::getSeqNo)
                .last("LIMIT 1")
                .one();
    }
}
