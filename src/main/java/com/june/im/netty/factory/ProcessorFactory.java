package com.june.im.netty.factory;

import com.june.im.model.message.MessageType;
import com.june.im.netty.processor.AbstractMessageProcessor;
import com.june.im.netty.processor.HeartbeatProcessor;
import com.june.im.netty.processor.LoginMessageProcessor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ProcessorFactory {

    private final LoginMessageProcessor loginMessageProcessor;

    private final HeartbeatProcessor heartbeatProcessor;

    public AbstractMessageProcessor createProcessor(Integer type){
        MessageType messageType = MessageType.fromCode(type);

        return switch (messageType){
            //TODO 创建对应的Processor
            case LOGIN -> loginMessageProcessor;
            case HEARTBEAT -> heartbeatProcessor;
            default -> null;
        };
    }
}
