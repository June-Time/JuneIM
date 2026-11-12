package com.june.im.netty.processor;

import cn.hutool.core.lang.TypeReference;
import cn.hutool.json.JSONUtil;
import com.june.im.entity.PrivateMessage;
import com.june.im.model.message.ReceiveMessage;
import com.june.im.model.message.SendMessage;
import com.june.im.netty.route.NodeMessageRouter;
import com.june.im.netty.route.UserRoute;
import com.june.im.netty.route.UserRouteService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class PrivateMessageProcessor extends AbstractMessageProcessor<ReceiveMessage<PrivateMessage>> {
    private final NodeMessageRouter nodeMessageRouter;
    private final UserRouteService userRouteService;

    @Override
    public void process(ReceiveMessage<PrivateMessage> data, String messageId) {
        SendMessage<Object> message = SendMessage.builder()
                .type(data.getType())
                .data(data.getData())
                .build();
        Map<Long, UserRoute> currentRoutes = userRouteService.findAll(data.getReceiverIdList());
        nodeMessageRouter.forward(message, currentRoutes, 0, messageId);
    }

    @Override
    public ReceiveMessage<PrivateMessage> transform(Object data) {
        return JSONUtil.toBean(JSONUtil.toJsonStr(data),
                new TypeReference<ReceiveMessage<PrivateMessage>>() {}, false);
    }
}
