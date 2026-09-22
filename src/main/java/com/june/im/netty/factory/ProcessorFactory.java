package com.june.im.netty.factory;

import com.june.im.model.message.MessageType;
import com.june.im.netty.processor.AbstractMessageProcessor;
import com.june.im.netty.processor.HeartbeatProcessor;
import com.june.im.netty.processor.LoginMessageProcessor;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

@Component
public class ProcessorFactory {

    @Resource
    private LoginMessageProcessor loginMessageProcessor;

    @Resource
    private HeartbeatProcessor heartbeatProcessor;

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
