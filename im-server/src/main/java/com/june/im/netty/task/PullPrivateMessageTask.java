package com.june.im.netty.task;

import com.june.im.common.constant.RabbitMqConstant;
import com.june.im.entity.PrivateMessage;
import com.june.im.model.message.ReceiveMessage;
import com.june.im.netty.factory.ProcessorFactory;
import com.june.im.netty.processor.AbstractMessageProcessor;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PullPrivateMessageTask extends AbstractPullMessageTask<ReceiveMessage<PrivateMessage>>{

    private final ProcessorFactory processorFactory;

    @Override
    @RabbitListener(queues = RabbitMqConstant.PRIVATE_MESSAGE_QUEUE)
    public void pullMessage(ReceiveMessage<PrivateMessage> data) {
        AbstractMessageProcessor processor = processorFactory.createProcessor(data.getType());
        processor.process(data);
    }
}
