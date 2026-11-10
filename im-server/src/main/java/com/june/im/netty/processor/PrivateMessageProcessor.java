package com.june.im.netty.processor;

import cn.hutool.core.lang.TypeReference;
import cn.hutool.json.JSONUtil;
import com.june.im.entity.PrivateMessage;
import com.june.im.model.message.MessageType;
import com.june.im.model.message.ReceiveMessage;
import com.june.im.model.message.SendMessage;
import com.june.im.netty.manager.ConnectManager;
import io.netty.channel.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class PrivateMessageProcessor extends AbstractMessageProcessor<ReceiveMessage<PrivateMessage>> {

    private final ConnectManager connectManager;

    @Override
    public void process(ReceiveMessage<PrivateMessage> data) {
        PrivateMessage message = data.getData();
        SendMessage<PrivateMessage> sendMessage = SendMessage.<PrivateMessage>builder()
                .type(MessageType.PRIVATE_MESSAGE.code())
                .data(message)
                .build();
        for (Long receiverId : data.getReceiverIdList()) {
            Channel channel = connectManager.getChannelByUserId(receiverId);
            if (channel == null || !channel.isActive()) {
                log.debug("私聊接收方未连接，等待游标同步, messageId = {}, receiverId = {}",
                        message.getId(), receiverId);
                continue;
            }
            try {
                // Future 只能说明本地写出结果，不能作为客户端送达或已读凭据。
                channel.writeAndFlush(sendMessage).addListener(future -> {
                    if (future.isSuccess()) {
                        log.debug("私聊消息本地写出完成, messageId = {}, receiverId = {}",
                                message.getId(), receiverId);
                    } else {
                        log.warn("私聊消息本地写出失败，等待游标同步, messageId = {}, receiverId = {}",
                                message.getId(), receiverId);
                    }
                });
            } catch (RuntimeException e) {
                log.warn("私聊消息本地写出异常, messageId = {}, receiverId = {}, exceptionType = {}",
                        message.getId(), receiverId, e.getClass().getName());
            }
        }
    }

    @Override
    public ReceiveMessage<PrivateMessage> transform(Object data) {
        return JSONUtil.toBean(JSONUtil.toJsonStr(data),
                new TypeReference<ReceiveMessage<PrivateMessage>>() {}, false);
    }
}
