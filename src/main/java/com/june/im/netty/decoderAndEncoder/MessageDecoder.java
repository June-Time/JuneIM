package com.june.im.netty.decoderAndEncoder;

import cn.hutool.json.JSONUtil;
import com.june.im.model.message.SendMessage;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToMessageDecoder;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;


import java.util.List;

public class MessageDecoder extends MessageToMessageDecoder<TextWebSocketFrame> {

    @Override
    protected void decode(ChannelHandlerContext channelHandlerContext, TextWebSocketFrame textWebSocketFrame, List<Object> list) throws Exception {
        SendMessage nettyMessage = JSONUtil.toBean(textWebSocketFrame.text(), SendMessage.class);
        list.add(nettyMessage);
    }
}
