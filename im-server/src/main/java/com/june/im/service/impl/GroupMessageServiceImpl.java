package com.june.im.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.june.im.common.constant.RabbitMqConstant;
import com.june.im.common.constant.RedisKey;
import com.june.im.common.context.UserContext;
import com.june.im.common.exception.BizException;
import com.june.im.dto.GroupMessageDto;
import com.june.im.entity.GroupMessage;
import com.june.im.mapper.GroupMessageMapper;
import com.june.im.model.message.MessageStatusType;
import com.june.im.model.message.MessageType;
import com.june.im.model.message.ReceiveMessage;
import com.june.im.service.GroupMemberService;
import com.june.im.service.GroupMessageService;
import com.june.im.service.OutboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.data.redis.core.RedisTemplate;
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
public class GroupMessageServiceImpl extends ServiceImpl<GroupMessageMapper, GroupMessage> implements GroupMessageService {

    private final GroupMemberService groupMemberService;

    private final OutboxService outboxService;

    private final RedisTemplate redisTemplate;

    /**
     * 发送群消息
     *
     * @param groupMessageDto 群消息信息
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void send(GroupMessageDto groupMessageDto) {
        Long userId = UserContext.getUserId();
        LocalDateTime now = LocalDateTime.now();

        boolean exist = groupMemberService.isMember(groupMessageDto.getGroupId(), userId);
        if (!exist) {
            throw new BizException("您不是该群成员, 无权限发送群消息");
        }

        GroupMessage groupMessage = new GroupMessage();
        BeanUtils.copyProperties(groupMessageDto, groupMessage);
        groupMessage.setSenderId(userId);
        groupMessage.setStatus(MessageStatusType.UNREAD.code());
        groupMessage.setSendTime(now);

        if (!this.save(groupMessage)) {
            throw new IllegalStateException("群聊消息保存失败");
        }

        // 获取除自己外的群成员id
        Long groupId = groupMessage.getGroupId();
        List<Long> receiverIdList = new ArrayList<>(groupMemberService.getUserIdList(groupId));
        receiverIdList.remove(userId);

        ReceiveMessage<GroupMessage> receiveMessage = ReceiveMessage.<GroupMessage>builder()
                .receiverIdList(receiverIdList)
                .type(MessageType.GROUP_MESSAGE.code())
                .data(groupMessage)
                .build();

        outboxService.enqueue(groupMessage.getId(), receiveMessage,
                RabbitMqConstant.EXCHANGE_TOPIC_NAME, RabbitMqConstant.GROUP_MESSAGE_ROUTING_KEY);

        log.info("群聊消息已保存，等待投递, userId = {}，groupId = {}", userId, groupId);
    }

    /**
     * 获取离线群消息
     *
     * @param lastTime 最后消息的时间
     * @return
     */
    @Override
    public Map<Long, List<GroupMessage>> sendOfflineMessage(LocalDateTime lastTime) {
        Long userId = UserContext.getUserId();
        // 最晚信息只能获取30天前的消息
        LocalDateTime minTime = LocalDateTime.now().minusDays(30);

        List<Long> groupIdList = groupMemberService.getGroupIdList(userId);

        List<GroupMessage> groupMessageList = lambdaQuery().gt(GroupMessage::getSendTime, lastTime)
                .gt(GroupMessage::getSendTime, minTime)
                .in(GroupMessage::getGroupId, groupIdList)
                .orderByDesc(GroupMessage::getSendTime)
                .list();

        // 根据不同群聊封装消息
        Map<Long, List<GroupMessage>> groupMessageMap = groupMessageList.stream().collect(Collectors.groupingBy(GroupMessage::getGroupId));

        // 设置不同消息的已读未读状态
        for (Map.Entry<Long, List<GroupMessage>> entry : groupMessageMap.entrySet()) {
            Long groupId = entry.getKey();
            List<GroupMessage> groupMessageListSortedByGroupId = entry.getValue();

            // 获取该用户在这个群聊的最后已读消息的时间
            String key = RedisKey.GROUP_MESSAGE_READ_TIME + groupId;
            Object value = redisTemplate.opsForHash().get(key, userId);

            // value为null，则所有群消息都未读或群里没有消息,则将30天之前的时间作为最后的已读时间
            LocalDateTime lastReadTime = value == null ? minTime : LocalDateTime.parse(value.toString());

            // 根据最后的已读时间封装群聊消息已读未读
            List<GroupMessage> list = groupMessageListSortedByGroupId.stream()
                    .map(groupMessage -> {
                        if (groupMessage.getSendTime().isAfter(lastReadTime)) {
                            groupMessage.setStatus(MessageStatusType.UNREAD.code());
                        }

                        return groupMessage;
                    })
                    .toList();

            entry.setValue(list);
        }

        log.info("获取离线群聊消息成功, userId = {}, lastTime = {}", userId, lastTime);

        return groupMessageMap;
    }

    /**
     * 标记群消息已读
     *
     * @param groupId
     * @param lastReadTime 最后已读消息的时间
     */
    @Override
    public void read(Long groupId, LocalDateTime lastReadTime) {
        Long userId = UserContext.getUserId();

        boolean exist = groupMemberService.isMember(groupId, userId);
        if (!exist) {
            throw new BizException("您不是该群成员, 无权限标记群消息已读");
        }

        // 保存最后已读消息时间
        String key = RedisKey.GROUP_MESSAGE_READ_TIME + groupId;
        redisTemplate.opsForHash().put(key, userId, lastReadTime.toString());

        log.info("标记群聊消息已读成功, userId = {}, groupId = {}, lastReadTime = {}", userId, groupId, lastReadTime);
    }
}
