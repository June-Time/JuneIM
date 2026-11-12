package com.june.im.netty.processor;

import io.netty.channel.ChannelHandlerContext;

public abstract class AbstractMessageProcessor<T> {

    public void process(ChannelHandlerContext ctx, T data){}

    public void process(T data, String messageId){}

    public abstract T transform(Object data);

}
