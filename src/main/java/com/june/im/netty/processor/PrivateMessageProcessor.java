package com.june.im.netty.processor;

import cn.hutool.json.JSONUtil;
import com.june.im.common.constant.RabbitMqConstant;
import com.june.im.entity.PrivateMessage;
import com.june.im.model.message.*;
import com.june.im.netty.manager.ConnectManager;
import io.netty.channel.Channel;
import io.netty.handler.codec.redis.RedisMessageType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Slf4j
@RequiredArgsConstructor
public class PrivateMessageProcessor extends AbstractMessageProcessor<ReceiveMessage<PrivateMessage>>{

    private final ConnectManager connectManager;

    private final RabbitTemplate rabbitTemplate;

    @Override
    @RabbitListener(queues = RabbitMqConstant.PRIVATE_MESSAGE_QUEUE)
    public void process(ReceiveMessage<PrivateMessage> data) {
        Long receiverId = data.getReceiverIdList().get(0);
        PrivateMessage privateMessage = data.getData();

        // 结果消息的状态码，默认为成功
        Integer code = ResultMessageCode.SUCCESS.code();
        try {
            Channel channel = connectManager.getChannelByUserId(receiverId);

            if (channel != null) {
                // 发送消息
                SendMessage<PrivateMessage> sendMessage = SendMessage.<PrivateMessage>builder()
                        .type(MessageType.PRIVATE_MESSAGE.code())
                        .data(privateMessage)
                        .build();

                channel.writeAndFlush(sendMessage);

                log.info("接收私聊消息成功, senderId = {}, receiverId = {}, data = {}",
                        privateMessage.getSenderId(), receiverId, privateMessage);
            }else {
                code = ResultMessageCode.NOT_ONLINE.code();

                log.warn("接收私聊消息失败,senderId = {}, receiverId = {}, data = {}",
                        privateMessage.getSenderId(), receiverId, privateMessage);
            }
        } catch (Exception e) {
            code = ResultMessageCode.ERROR.code();

            log.error("接收私聊消息失败,senderId = {}, receiverId = {}, data = {}",
                    privateMessage.getSenderId(), receiverId, privateMessage, e);
        }

        // 发送结果消息并带上对应的状态码
        sendResultMessage(data, code);

    }

    /**
     *  发送结果消息,用于确认接收方是否收到消息
     * @param receiveMessage
     * @param code
     */
    private void sendResultMessage(ReceiveMessage<PrivateMessage> receiveMessage, Integer code){
        PrivateMessage privateMessage = receiveMessage.getData();

        ResultMessage<PrivateMessage> resultMessage = ResultMessage.<PrivateMessage>builder()
                .senderId(privateMessage.getSenderId())
                .receiverIdList(receiveMessage.getReceiverIdList())
                .code(code)
                .data(privateMessage)
                .build();

        rabbitTemplate.convertAndSend(RabbitMqConstant.EXCHANGE_TOPIC_NAME,
                RabbitMqConstant.PRIVATE_MESSAGE_RESULT_ROUTING_KEY,
                resultMessage);

    }


    @Override
    public ReceiveMessage transform(Object data) {
        return JSONUtil.toBean(JSONUtil.toJsonStr(data), ReceiveMessage.class);
    }
}
