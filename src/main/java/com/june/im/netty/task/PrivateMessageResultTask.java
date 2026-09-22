package com.june.im.netty.task;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.june.im.common.constant.RabbitMqConstant;
import com.june.im.entity.PrivateMessage;
import com.june.im.model.message.MessageStatusType;
import com.june.im.model.message.ReceiveMessage;
import com.june.im.model.message.ResultMessage;
import com.june.im.model.message.ResultMessageCode;
import com.june.im.service.PrivateMessageService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class PrivateMessageResultTask {

    @RabbitListener(queues = RabbitMqConstant.PRIVATE_MESSAGE_RESULT_QUEUE)
    public void process(ResultMessage<PrivateMessage> resultMessage) {
        Long receiverId  = resultMessage.getReceiverIdList().get(0);

        if (resultMessage.getCode().equals(ResultMessageCode.SUCCESS.code())){
            log.info("私聊消息送达确认, senderId = {}, receiverId = {}, data = {}",
                    resultMessage.getSenderId(), receiverId, resultMessage.getData());
        }
    }
}
