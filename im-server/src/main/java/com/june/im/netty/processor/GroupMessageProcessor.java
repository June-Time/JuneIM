package com.june.im.netty.processor;

import cn.hutool.json.JSONUtil;
import com.june.im.common.constant.RabbitMqConstant;
import com.june.im.entity.GroupMessage;
import com.june.im.model.message.MessageType;
import com.june.im.model.message.ReceiveMessage;
import com.june.im.model.message.ResultMessage;
import com.june.im.model.message.ResultMessageCode;
import com.june.im.model.message.SendMessage;
import com.june.im.netty.manager.ConnectManager;
import io.netty.channel.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Component
@Slf4j
@RequiredArgsConstructor
public class GroupMessageProcessor extends AbstractMessageProcessor<ReceiveMessage<GroupMessage>>{

    private final ConnectManager connectManager;

    private final RabbitTemplate rabbitTemplate;

    @Override
    @RabbitListener(queues = RabbitMqConstant.GROUP_MESSAGE_QUEUE)
    public void process(ReceiveMessage<GroupMessage> data) {
        List<Long> receiverIdList = data.getReceiverIdList();
        GroupMessage groupMessage = data.getData();

        // 根据不同状态码要发送的接收者id列表
        List<Long> successReceiverIdList = new ArrayList<>();
        List<Long> notOnlineReceiverIdList = new ArrayList<>();
        List<Long> errorReceiverIdList = new ArrayList<>();

        for (Long receiverId : receiverIdList) {
            try {
                Channel channel = connectManager.getChannelByUserId(receiverId);

                // 发送消息
                if (channel != null) {
                    SendMessage<GroupMessage> sendMessage = SendMessage.<GroupMessage>builder()
                            .type(MessageType.GROUP_MESSAGE.code())
                            .data(groupMessage)
                            .build();

                    channel.writeAndFlush(sendMessage);

                    // 添加接收者id到对应列表
                    successReceiverIdList.add(receiverId);

                    log.info("接收群聊消息成功 senderId = {}, receiverId = {}, groupId = {}, data = {}",
                            groupMessage.getSenderId(), receiverId, groupMessage.getGroupId(), groupMessage);
                } else {
                    notOnlineReceiverIdList.add(receiverId);

                    log.warn("接收群聊消息失败, 用户不在线 senderId = {}, receiverId = {}, groupId = {}, data = {}",
                            groupMessage.getSenderId(), receiverId, groupMessage.getGroupId(), groupMessage);
                }
            } catch (Exception e) {
                errorReceiverIdList.add(receiverId);

                log.error("接收群聊消息异常 senderId = {}, receiverId = {}, groupId = {}, data = {}",
                        groupMessage.getSenderId(), receiverId, groupMessage.getGroupId(), groupMessage, e);
            }
        }

        // 根据不同状态码要发送结果消息
        sendResultMessage(data, successReceiverIdList, ResultMessageCode.SUCCESS.code());
        sendResultMessage(data, notOnlineReceiverIdList, ResultMessageCode.NOT_ONLINE.code());
        sendResultMessage(data, errorReceiverIdList, ResultMessageCode.ERROR.code());

    }

    private void sendResultMessage(ReceiveMessage<GroupMessage> receiveMessage, List<Long> receiverIdList, Integer code) {
        GroupMessage groupMessage = receiveMessage.getData();

        ResultMessage<GroupMessage> resultMessage = ResultMessage.<GroupMessage>builder()
                .senderId(groupMessage.getSenderId())
                .receiverIdList(receiverIdList)
                .code(code)
                .data(groupMessage)
                .build();

        rabbitTemplate.convertAndSend(RabbitMqConstant.EXCHANGE_TOPIC_NAME,
                RabbitMqConstant.GROUP_MESSAGE_RESULT_ROUTING_KEY,
                resultMessage);
    }

    @Override
    public ReceiveMessage<GroupMessage> transform(Object data) {
        return JSONUtil.toBean(JSONUtil.toJsonStr(data), ReceiveMessage.class);
    }
}
