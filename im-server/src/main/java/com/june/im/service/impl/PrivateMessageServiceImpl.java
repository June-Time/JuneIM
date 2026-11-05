package com.june.im.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.june.im.common.constant.RabbitMqConstant;
import com.june.im.common.context.UserContext;
import com.june.im.common.exception.BizException;
import com.june.im.dto.PrivateMessageDto;
import com.june.im.mapper.PrivateMessageMapper;
import com.june.im.model.message.MessageStatusType;
import com.june.im.entity.PrivateMessage;
import com.june.im.model.message.MessageType;
import com.june.im.model.message.ReceiveMessage;
import com.june.im.service.FriendService;
import com.june.im.service.OutboxService;
import com.june.im.service.PrivateMessageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class PrivateMessageServiceImpl extends ServiceImpl<PrivateMessageMapper, PrivateMessage> implements PrivateMessageService {

    private final FriendService friendService;

    private final OutboxService outboxService;

    /**
     * 发送私聊消息
     *
     * @param privateMessageDto 私聊消息
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void send(PrivateMessageDto privateMessageDto) {
        Long senderId = UserContext.getUserId();
        Long receiverId = privateMessageDto.getReceiverId();

        if (!friendService.isFriend(senderId, receiverId)){
            throw new BizException("对方不是你的好友，不能发送私聊消息");
        }

        PrivateMessage privateMessage = new PrivateMessage();
        BeanUtils.copyProperties(privateMessageDto, privateMessage);
        privateMessage.setSenderId(senderId);
        privateMessage.setStatus(MessageStatusType.UNREAD.code());
        privateMessage.setSendTime(LocalDateTime.now());

        if (!this.save(privateMessage)) {
            throw new IllegalStateException("私聊消息保存失败");
        }

        List<Long> receiverIdList = new ArrayList<>();
        receiverIdList.add(receiverId);
        ReceiveMessage<PrivateMessage> receiveMessage = ReceiveMessage.<PrivateMessage>builder()
                .type(MessageType.PRIVATE_MESSAGE.code())
                .receiverIdList(receiverIdList)
                .data(privateMessage)
                .build();

        outboxService.enqueue(privateMessage.getId(), receiveMessage,
                RabbitMqConstant.EXCHANGE_TOPIC_NAME, RabbitMqConstant.PRIVATE_MESSAGE_ROUTING_KEY);

        log.info("私聊消息已保存，等待投递, senderId = {}, receiverId = {}", senderId, receiverId);
    }

    /**
     * 发送离线消息
     *
     * @param lastTime 最后消息的时间
     * @return
     */
    @Override
    public Map<Long, List<PrivateMessage>> sendOfflineMessage(LocalDateTime lastTime) {
        Long userId = UserContext.getUserId();
        // 最晚信息只能获取30天前的消息
        LocalDateTime minTime = LocalDateTime.now().minusDays(30);

        List<PrivateMessage> privateMessageList = lambdaQuery()
                .gt(PrivateMessage::getSendTime, lastTime)
                .gt(PrivateMessage::getSendTime, minTime)
                .and(wp -> wp.eq(PrivateMessage::getSenderId, userId)
                        .or().eq(PrivateMessage::getReceiverId, userId))
                .orderByDesc(PrivateMessage::getSendTime)
                .list();

        // 根据不同的好友封装消息
        Map<Long, List<PrivateMessage>> privateMessageMap = privateMessageList.stream()
                .collect(Collectors.groupingBy(privateMessage -> {
                    if (userId.equals(privateMessage.getSenderId())) {
                        return privateMessage.getReceiverId();
                    } else {
                        return privateMessage.getSenderId();
                    }
                }));

        log.info("获取离线消息成功, userId = {}, lastTime = {}", userId, lastTime);

        return privateMessageMap;
    }

    /**
     * 标记消息已读
     *
     * @param friendId 好友id
     */
    @Override
    public void read(Long friendId) {
        Long userId = UserContext.getUserId();

         lambdaUpdate().eq(PrivateMessage::getSenderId, friendId)
                 .eq(PrivateMessage::getReceiverId, userId)
                 .set(PrivateMessage::getStatus, MessageStatusType.READ.code())
                 .update();

         log.info("标记消息已读成功, userId = {}, friendId = {}", userId, friendId);
    }

}
