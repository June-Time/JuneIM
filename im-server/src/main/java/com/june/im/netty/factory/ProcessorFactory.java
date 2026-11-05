package com.june.im.netty.factory;

import com.june.im.model.message.MessageType;
import com.june.im.netty.processor.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ProcessorFactory {

    private final LoginMessageProcessor loginMessageProcessor;

    private final HeartbeatProcessor heartbeatProcessor;

    private final PrivateMessageProcessor privateMessageProcessor;

    private final GroupMessageProcessor groupMessageProcessor;

    public AbstractMessageProcessor createProcessor(Integer type){
        MessageType messageType = MessageType.fromCode(type);

        return switch (messageType){
            case LOGIN -> loginMessageProcessor;
            case HEARTBEAT -> heartbeatProcessor;
            case PRIVATE_MESSAGE -> privateMessageProcessor;
            case GROUP_MESSAGE -> groupMessageProcessor;
            default -> null;
        };
    }
}
