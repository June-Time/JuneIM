package com.june.im.netty.decoderAndEncoder;

import cn.hutool.json.JSONUtil;
import com.june.im.model.message.SendMessage;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToMessageEncoder;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;


import java.util.List;

public class MessageEncoder extends MessageToMessageEncoder<SendMessage> {

    @Override
    protected void encode(ChannelHandlerContext channelHandlerContext, SendMessage nettyMessage, List<Object> list) throws Exception {
        String json = JSONUtil.toJsonStr(nettyMessage);
        TextWebSocketFrame textWebSocketFrame = new TextWebSocketFrame(json);
        list.add(textWebSocketFrame);
    }
}
